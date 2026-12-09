/* Minimal harness: open the engine, load a file, play it for N seconds.
 * Used to smoke-test the native layer without the Kotlin app.
 *
 *   scorp_cli <file> [seconds]
 */
#include <chrono>
#include <cstdio>
#include <cstdlib>
#include <thread>

#include "scorp_engine.h"

int main(int argc, char** argv) {
    if (argc < 2) {
        std::fprintf(stderr, "usage: scorp_cli <audio-file> [seconds]\n");
        return 2;
    }

    int seconds = argc > 2 ? std::atoi(argv[2]) : 3;
    if (seconds <= 0) seconds = 3;

    std::printf("%s\n", scorp_version());

    scorp_engine* engine = scorp_engine_create();
    if (engine == nullptr) {
        std::fprintf(stderr, "engine: %s\n", scorp_last_error());
        return 1;
    }
    std::printf("device: %s\n", scorp_engine_device_name(engine));

    int64_t track = scorp_track_load(engine, argv[1]);
    if (track <= 0) {
        std::fprintf(stderr, "load failed (%lld): %s\n", static_cast<long long>(track), scorp_last_error());
        scorp_engine_destroy(engine);
        return 1;
    }

    std::printf("duration: %lld ms\n", static_cast<long long>(scorp_track_duration_ms(engine, track)));
    scorp_track_fade_in(engine, track, 400);
    scorp_track_play(engine, track);

    for (int i = 0; i < seconds * 4; ++i) {
        std::this_thread::sleep_for(std::chrono::milliseconds(250));
        std::printf("pos %6lld ms  playing=%d\n",
                    static_cast<long long>(scorp_track_position_ms(engine, track)),
                    scorp_track_is_playing(engine, track) ? 1 : 0);
    }

    scorp_track_stop(engine, track);
    scorp_track_unload(engine, track);
    scorp_engine_destroy(engine);
    return 0;
}
