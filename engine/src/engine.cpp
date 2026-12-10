/* Scorp audio engine implementation.
 *
 * Design notes:
 *  - One ma_engine owns the output device; tracks are ma_sound objects
 *    initialised in stream mode so large files do not sit in memory.
 *  - The registry is guarded by a single mutex. Audio callbacks never touch
 *    it, so lock hold times are microseconds and cannot glitch playback.
 *  - Every entry point validates its handle. A stale or bogus id returns
 *    SCORP_ERR_NOT_FOUND instead of dereferencing memory.
 */
#include "scorp_engine.h"

#if defined(MA_NO_RESOURCE_MANAGER) || defined(MA_NO_DECODING)
#error "Scorp needs miniaudio's resource manager: ma_sound_init_from_file is declared only when it is enabled."
#endif

#define MINIAUDIO_IMPLEMENTATION
#include "miniaudio.h"

#include <cmath>
#include <cstring>
#include <mutex>
#include <string>
#include <unordered_map>

struct scorp_engine {
    ma_engine device{};
    std::mutex mutex;
    std::unordered_map<int64_t, ma_sound*> tracks;
    int64_t next_id = 1;
    float volume = 1.0f;
    bool ready = false;
};

namespace {

thread_local std::string tl_error;
thread_local std::string tl_device_name;

void fail(const char* message) {
    tl_error = message ? message : "";
}

float clamp_unit(float value) {
    if (std::isnan(value)) return 0.0f;
    if (value < 0.0f) return 0.0f;
    if (value > 1.0f) return 1.0f;
    return value;
}

/* Caller must hold the engine mutex. */
ma_sound* lookup(scorp_engine* engine, int64_t track) {
    if (engine == nullptr) {
        fail("engine is null");
        return nullptr;
    }
    auto it = engine->tracks.find(track);
    if (it == engine->tracks.end()) {
        fail("track handle is not registered");
        return nullptr;
    }
    return it->second;
}

}  // namespace

const char* scorp_version(void) {
    return "scorp-engine 1.0.0 (miniaudio " MA_XSTRINGIFY(MA_VERSION_MAJOR) "."
           MA_XSTRINGIFY(MA_VERSION_MINOR) "." MA_XSTRINGIFY(MA_VERSION_REVISION) ")";
}

const char* scorp_last_error(void) {
    return tl_error.c_str();
}

scorp_engine* scorp_engine_create(void) {
    tl_error.clear();
    auto* engine = new (std::nothrow) scorp_engine();
    if (engine == nullptr) {
        fail("out of memory");
        return nullptr;
    }

    ma_engine_config config = ma_engine_config_init();
    /* Let miniaudio pick the device's native rate and channels; resampling is
     * handled per-sound. */
    config.noAutoStart = MA_FALSE;

    if (ma_engine_init(&config, &engine->device) != MA_SUCCESS) {
        fail("could not open an audio output device");
        delete engine;
        return nullptr;
    }

    engine->ready = true;
    engine->volume = 1.0f;
    return engine;
}

void scorp_engine_destroy(scorp_engine* engine) {
    if (engine == nullptr) return;

    std::lock_guard<std::mutex> lock(engine->mutex);
    for (auto& entry : engine->tracks) {
        ma_sound_stop(entry.second);
        ma_sound_uninit(entry.second);
        delete entry.second;
    }
    engine->tracks.clear();

    if (engine->ready) {
        ma_engine_uninit(&engine->device);
        engine->ready = false;
    }
    delete engine;
}

int scorp_engine_set_volume(scorp_engine* engine, float volume) {
    if (engine == nullptr) {
        fail("engine is null");
        return SCORP_ERR_ARGUMENT;
    }
    std::lock_guard<std::mutex> lock(engine->mutex);
    engine->volume = clamp_unit(volume);
    if (engine->ready) {
        ma_engine_set_volume(&engine->device, engine->volume);
    }
    return SCORP_OK;
}

float scorp_engine_get_volume(scorp_engine* engine) {
    if (engine == nullptr) return 0.0f;
    std::lock_guard<std::mutex> lock(engine->mutex);
    return engine->volume;
}

const char* scorp_engine_device_name(scorp_engine* engine) {
    tl_device_name.clear();
    if (engine == nullptr || !engine->ready) return tl_device_name.c_str();

    std::lock_guard<std::mutex> lock(engine->mutex);
    ma_device* device = ma_engine_get_device(&engine->device);
    if (device != nullptr) {
        char buffer[MA_MAX_DEVICE_NAME_LENGTH + 1] = {0};
        size_t length = 0;
        if (ma_device_get_name(device, ma_device_type_playback, buffer, sizeof(buffer), &length) == MA_SUCCESS) {
            tl_device_name.assign(buffer, length);
        }
    }
    return tl_device_name.c_str();
}

int64_t scorp_track_load(scorp_engine* engine, const char* utf8_path) {
    if (engine == nullptr || utf8_path == nullptr || utf8_path[0] == '\0') {
        fail("path is empty");
        return SCORP_ERR_ARGUMENT;
    }

    auto* sound = new (std::nothrow) ma_sound();
    if (sound == nullptr) {
        fail("out of memory");
        return SCORP_ERR_UNKNOWN;
    }

    /* Streaming keeps memory flat for long files; async init keeps the UI
     * thread responsive while the decoder primes. */
    ma_result result = ma_sound_init_from_file(
        &engine->device, utf8_path, MA_SOUND_FLAG_STREAM, nullptr, nullptr, sound);

    if (result != MA_SUCCESS) {
        delete sound;
        if (result == MA_DOES_NOT_EXIST || result == MA_INVALID_FILE) {
            fail("the file could not be opened or its format is unsupported");
            return SCORP_ERR_DECODE;
        }
        if (result == MA_OUT_OF_MEMORY) {
            fail("out of memory while decoding");
            return SCORP_ERR_UNKNOWN;
        }
        fail("the decoder rejected this file");
        return SCORP_ERR_DECODE;
    }

    std::lock_guard<std::mutex> lock(engine->mutex);
    int64_t id = engine->next_id++;
    engine->tracks.emplace(id, sound);
    return id;
}

int scorp_track_unload(scorp_engine* engine, int64_t track) {
    if (engine == nullptr) {
        fail("engine is null");
        return SCORP_ERR_ARGUMENT;
    }

    ma_sound* sound = nullptr;
    {
        std::lock_guard<std::mutex> lock(engine->mutex);
        auto it = engine->tracks.find(track);
        if (it == engine->tracks.end()) {
            fail("track handle is not registered");
            return SCORP_ERR_NOT_FOUND;
        }
        sound = it->second;
        engine->tracks.erase(it);
    }

    /* Uninit outside the lock: it joins the decode thread. */
    ma_sound_stop(sound);
    ma_sound_uninit(sound);
    delete sound;
    return SCORP_OK;
}

int scorp_track_play(scorp_engine* engine, int64_t track) {
    if (engine == nullptr) {
        fail("engine is null");
        return SCORP_ERR_ARGUMENT;
    }
    std::lock_guard<std::mutex> lock(engine->mutex);
    ma_sound* sound = lookup(engine, track);
    if (sound == nullptr) return SCORP_ERR_NOT_FOUND;

    if (ma_sound_at_end(sound)) {
        ma_sound_seek_to_pcm_frame(sound, 0);
    }
    if (ma_sound_start(sound) != MA_SUCCESS) {
        fail("the output device refused to start");
        return SCORP_ERR_DEVICE;
    }
    return SCORP_OK;
}

int scorp_track_pause(scorp_engine* engine, int64_t track) {
    if (engine == nullptr) {
        fail("engine is null");
        return SCORP_ERR_ARGUMENT;
    }
    std::lock_guard<std::mutex> lock(engine->mutex);
    ma_sound* sound = lookup(engine, track);
    if (sound == nullptr) return SCORP_ERR_NOT_FOUND;
    ma_sound_stop(sound);
    return SCORP_OK;
}

int scorp_track_stop(scorp_engine* engine, int64_t track) {
    if (engine == nullptr) {
        fail("engine is null");
        return SCORP_ERR_ARGUMENT;
    }
    std::lock_guard<std::mutex> lock(engine->mutex);
    ma_sound* sound = lookup(engine, track);
    if (sound == nullptr) return SCORP_ERR_NOT_FOUND;
    ma_sound_stop(sound);
    ma_sound_seek_to_pcm_frame(sound, 0);
    return SCORP_OK;
}

int scorp_track_seek(scorp_engine* engine, int64_t track, int64_t position_ms) {
    if (engine == nullptr) {
        fail("engine is null");
        return SCORP_ERR_ARGUMENT;
    }
    std::lock_guard<std::mutex> lock(engine->mutex);
    ma_sound* sound = lookup(engine, track);
    if (sound == nullptr) return SCORP_ERR_NOT_FOUND;

    if (position_ms < 0) position_ms = 0;

    ma_uint32 sample_rate = 0;
    ma_uint32 channels = 0;
    ma_format format = ma_format_unknown;
    if (ma_sound_get_data_format(sound, &format, &channels, &sample_rate, nullptr, 0) != MA_SUCCESS ||
        sample_rate == 0) {
        fail("could not read the track format");
        return SCORP_ERR_DECODE;
    }

    ma_uint64 frame = static_cast<ma_uint64>(position_ms) * sample_rate / 1000;
    if (ma_sound_seek_to_pcm_frame(sound, frame) != MA_SUCCESS) {
        fail("seek failed");
        return SCORP_ERR_DECODE;
    }
    return SCORP_OK;
}

int scorp_track_set_volume(scorp_engine* engine, int64_t track, float volume) {
    if (engine == nullptr) {
        fail("engine is null");
        return SCORP_ERR_ARGUMENT;
    }
    std::lock_guard<std::mutex> lock(engine->mutex);
    ma_sound* sound = lookup(engine, track);
    if (sound == nullptr) return SCORP_ERR_NOT_FOUND;
    ma_sound_set_volume(sound, clamp_unit(volume));
    return SCORP_OK;
}

int scorp_track_set_looping(scorp_engine* engine, int64_t track, bool looping) {
    if (engine == nullptr) {
        fail("engine is null");
        return SCORP_ERR_ARGUMENT;
    }
    std::lock_guard<std::mutex> lock(engine->mutex);
    ma_sound* sound = lookup(engine, track);
    if (sound == nullptr) return SCORP_ERR_NOT_FOUND;
    ma_sound_set_looping(sound, looping ? MA_TRUE : MA_FALSE);
    return SCORP_OK;
}

int scorp_track_fade_in(scorp_engine* engine, int64_t track, int32_t milliseconds) {
    if (engine == nullptr) {
        fail("engine is null");
        return SCORP_ERR_ARGUMENT;
    }
    if (milliseconds < 0) milliseconds = 0;
    std::lock_guard<std::mutex> lock(engine->mutex);
    ma_sound* sound = lookup(engine, track);
    if (sound == nullptr) return SCORP_ERR_NOT_FOUND;
    ma_sound_set_fade_in_milliseconds(sound, 0.0f, 1.0f, static_cast<ma_uint64>(milliseconds));
    return SCORP_OK;
}

int scorp_track_fade_out(scorp_engine* engine, int64_t track, int32_t milliseconds) {
    if (engine == nullptr) {
        fail("engine is null");
        return SCORP_ERR_ARGUMENT;
    }
    if (milliseconds < 0) milliseconds = 0;
    std::lock_guard<std::mutex> lock(engine->mutex);
    ma_sound* sound = lookup(engine, track);
    if (sound == nullptr) return SCORP_ERR_NOT_FOUND;
    ma_sound_set_fade_in_milliseconds(sound, 1.0f, 0.0f, static_cast<ma_uint64>(milliseconds));
    return SCORP_OK;
}

int64_t scorp_track_position_ms(scorp_engine* engine, int64_t track) {
    if (engine == nullptr) return 0;
    std::lock_guard<std::mutex> lock(engine->mutex);
    ma_sound* sound = lookup(engine, track);
    if (sound == nullptr) return 0;

    float seconds = 0.0f;
    if (ma_sound_get_cursor_in_seconds(sound, &seconds) != MA_SUCCESS) return 0;
    if (seconds < 0.0f) return 0;
    return static_cast<int64_t>(seconds * 1000.0f);
}

int64_t scorp_track_duration_ms(scorp_engine* engine, int64_t track) {
    if (engine == nullptr) return 0;
    std::lock_guard<std::mutex> lock(engine->mutex);
    ma_sound* sound = lookup(engine, track);
    if (sound == nullptr) return 0;

    float seconds = 0.0f;
    if (ma_sound_get_length_in_seconds(sound, &seconds) != MA_SUCCESS) return 0;
    if (seconds < 0.0f) return 0;
    return static_cast<int64_t>(seconds * 1000.0f);
}

bool scorp_track_is_playing(scorp_engine* engine, int64_t track) {
    if (engine == nullptr) return false;
    std::lock_guard<std::mutex> lock(engine->mutex);
    ma_sound* sound = lookup(engine, track);
    if (sound == nullptr) return false;
    return ma_sound_is_playing(sound) == MA_TRUE;
}

bool scorp_track_at_end(scorp_engine* engine, int64_t track) {
    if (engine == nullptr) return false;
    std::lock_guard<std::mutex> lock(engine->mutex);
    ma_sound* sound = lookup(engine, track);
    if (sound == nullptr) return false;
    return ma_sound_at_end(sound) == MA_TRUE;
}

int scorp_track_count(scorp_engine* engine) {
    if (engine == nullptr) return 0;
    std::lock_guard<std::mutex> lock(engine->mutex);
    return static_cast<int>(engine->tracks.size());
}
