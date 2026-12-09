/* Scorp audio engine - C ABI.
 *
 * The engine is a thin, thread-safe wrapper around miniaudio. It owns the
 * output device and a registry of decoded/streamed tracks. All strings are
 * UTF-8. Every call is safe from any thread.
 */
#ifndef SCORP_ENGINE_H
#define SCORP_ENGINE_H

#include <stdbool.h>
#include <stdint.h>

#ifdef __cplusplus
extern "C" {
#endif

#define SCORP_OK 0
#define SCORP_ERR_ARGUMENT (-1)
#define SCORP_ERR_DEVICE (-2)
#define SCORP_ERR_DECODE (-3)
#define SCORP_ERR_NOT_FOUND (-4)
#define SCORP_ERR_UNKNOWN (-5)

typedef struct scorp_engine scorp_engine;

/* Lifetime ------------------------------------------------------------- */

/* Creates the engine and opens the default output device.
 * Returns NULL on failure; see scorp_last_error(). */
scorp_engine* scorp_engine_create(void);
void scorp_engine_destroy(scorp_engine* engine);

const char* scorp_version(void);

/* Last error for the calling thread. Never NULL, may be empty. */
const char* scorp_last_error(void);

/* Output device -------------------------------------------------------- */

/* Master volume, clamped to [0, 1]. */
int scorp_engine_set_volume(scorp_engine* engine, float volume);
float scorp_engine_get_volume(scorp_engine* engine);

/* Name of the opened output device, copied into the calling thread's
 * buffer. Returns "" when the device is not open. */
const char* scorp_engine_device_name(scorp_engine* engine);

/* Tracks --------------------------------------------------------------- */

/* Opens a media file. Returns a positive track id, or a negative
 * SCORP_ERR_* code. */
int64_t scorp_track_load(scorp_engine* engine, const char* utf8_path);
int scorp_track_unload(scorp_engine* engine, int64_t track);

int scorp_track_play(scorp_engine* engine, int64_t track);
int scorp_track_pause(scorp_engine* engine, int64_t track);
int scorp_track_stop(scorp_engine* engine, int64_t track);
int scorp_track_seek(scorp_engine* engine, int64_t track, int64_t position_ms);

int scorp_track_set_volume(scorp_engine* engine, int64_t track, float volume);
int scorp_track_set_looping(scorp_engine* engine, int64_t track, bool looping);
int scorp_track_fade_in(scorp_engine* engine, int64_t track, int32_t milliseconds);

/* Ramp the track down to silence over the given window without stopping
 * it. Used for crossfade-free graceful stops. */
int scorp_track_fade_out(scorp_engine* engine, int64_t track, int32_t milliseconds);

int64_t scorp_track_position_ms(scorp_engine* engine, int64_t track);
int64_t scorp_track_duration_ms(scorp_engine* engine, int64_t track);
bool scorp_track_is_playing(scorp_engine* engine, int64_t track);
bool scorp_track_at_end(scorp_engine* engine, int64_t track);

int scorp_track_count(scorp_engine* engine);

#ifdef __cplusplus
}
#endif

#endif /* SCORP_ENGINE_H */
