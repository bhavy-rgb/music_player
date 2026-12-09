# Architecture

Scorp is three layers with one rule: the UI never touches a file, a socket or
the audio device directly.

```
        Compose UI (app)
              │  intents and flows
        ScorpViewModel (app/state)
              │
   ┌──────────┼─────────────┬──────────────┐
   │          │             │              │
 AudioPlayer  Library    SpotifyAuth    TrackStore
   │        (core)        (core)        (core)
   │ JNI
 scorp_engine (C++)
   │
 miniaudio → OS audio device
```

## Modules

| Module | Responsibility | Depends on |
| --- | --- | --- |
| `engine` | device, decode, transport, volume, fades | miniaudio |
| `core` | audio bridge, library, queue, lyrics, spotify, security, settings | JDK, jaudiotagger, kotlinx |
| `app` | Compose UI, view model, screens | core, Compose Desktop |

`core` has no Compose dependency, which is why the whole behavioural surface is
unit-testable without a display.

## Audio path

1. `AudioPlayer.load(track)` calls `NativeEngine.load`, which opens the file in
   stream mode and returns a track id.
2. Playback runs on miniaudio's own thread. The JVM thread that called `play`
   returns immediately.
3. A poller on `Dispatchers.Default` reads position four times a second and
   publishes `PlaybackState`. End-of-track is detected there, so queue logic
   stays in Kotlin and stays testable.
4. Seeking converts milliseconds to frames using the sound's own sample rate,
   read back from the decoder rather than assumed.

Why C++ for this layer: decode and seek must not be interrupted by a garbage
collection pause, and a streamed decoder needs to own its buffers. The JNI
boundary is deliberately narrow: primitives and strings, no objects.

## State

`ScorpViewModel` is the only mutable state holder. Screens collect
`StateFlow`s and call intents. Every side effect runs in a coroutine the view
model owns, and every failure becomes a value (`PlaybackState.error`,
`SpotifyState.status`, `notice`) instead of an exception reaching the UI.

## Persistence

| File | Contents | Written |
| --- | --- | --- |
| `settings.json` | theme, volume, library roots, client id | on change |
| `library.json` | indexed tracks and roots | after a scan |
| `playlists.json` | imported playlists | on save/delete |
| `vault.bin` | provider tokens, AES-256-GCM | on connect |
| `vault.key` | 32-byte key, owner-only permissions | first connect |
| `lyrics/*.lrc` | user-supplied lyrics cache | on save |

All writes go to a sibling temp file and are moved into place, so a crash never
leaves a half-written library.

## Queue

`PlaybackQueue` holds the playback order only. Shuffle permutes the tail, so
the current track is never interrupted, and keeps the original order to restore
when shuffle is turned off. Repeat-one only replays on automatic advance; a
manual next always moves on.

## Failure behaviour

- Missing engine → the app starts, playback controls disable, Settings says why.
- Unreadable file → the row stays in the library, the error surfaces in the
  notice bar, playback stops.
- Expired Spotify token → one silent refresh, then a clear "connect again".
- Provider 429 → honours `Retry-After` twice, then reports.
- Corrupt store → falls back to defaults rather than refusing to start.
