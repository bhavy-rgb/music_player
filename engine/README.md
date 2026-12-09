# scorp_engine

C++17 audio engine for Scorp. One `ma_engine` owns the output device;
each loaded track is a streamed `ma_sound`, so a 90-minute FLAC does not
sit in RAM.

## Why C++

The player needs gapless-ish control over decode, seek and volume ramps, and
it must not fight the JVM's garbage collector while a buffer is being filled.
The engine exposes a small C ABI (`include/scorp_engine.h`); the Kotlin app
reaches it through a JNI bridge (`src/jni_bridge.cpp`).

## Layout

| Path | Purpose |
| --- | --- |
| `include/scorp_engine.h` | C ABI, the only contract the app depends on |
| `src/engine.cpp` | device lifecycle, track registry, transport |
| `src/jni_bridge.cpp` | JNI adapters for `app.scorp.audio.NativeEngine` |
| `tools/scorp_cli.cpp` | smoke-test harness, no JVM needed |
| `third_party/miniaudio.h` | vendored miniaudio (single header) |

## Build

```bash
# Linux / macOS
./scripts/build-native.sh Release

# Windows
powershell -ExecutionPolicy Bypass -File .\scripts\build-native.ps1
```

The script stages the library at `app/src/main/resources/native/<os>-<arch>/`,
which is where `EngineLoader` looks at runtime.

Smoke test without the app:

```bash
./engine/build/scorp_cli /path/to/track.flac 5
```

## Threading and safety

- Every entry point takes the engine mutex; the audio callback never does, so
  no lock is ever held across a buffer fill.
- Handles are validated against the registry before use. A stale id returns
  `SCORP_ERR_NOT_FOUND` rather than dereferencing freed memory.
- `scorp_track_unload` removes the entry under the lock and destroys the sound
  outside it, because `ma_sound_uninit` joins the decode thread.
- Volume, seek position and fade lengths are clamped at the boundary, so a bad
  value from the UI cannot push the mixer out of range.

## Supported formats

Decoded through miniaudio: WAV, MP3, FLAC, OGG Vorbis. M4A/AAC/WMA depend on
the platform codec set and are reported as decode errors when unavailable.
