# Scorp

A desktop music player for the files you already own. Kotlin and Compose
Desktop for the interface, a C++ audio engine behind JNI, no web layer and no
account of its own.

![status](https://img.shields.io/badge/build-gradle%208.10-blue)
![kotlin](https://img.shields.io/badge/kotlin-2.0.21-blueviolet)
![license](https://img.shields.io/badge/license-MIT-green)

## What it does

- **Plays local audio.** MP3, FLAC, WAV, OGG and whatever else the platform
  decoders expose. Streamed, so a long lossless file does not sit in memory.
- **Keeps a queue.** Shuffle, repeat one, repeat all, play next, jump, reorder,
  remove. Shuffle reshuffles only what comes after the current track.
- **Shows lyrics.** Reads `.lrc` sidecar files, highlights the active line and
  follows playback. Plain-text lyrics still display, just without timing.
- **Imports Spotify playlists.** Signs in with your own account through PKCE,
  reads the playlist, and matches each row to a file you own. Rows without a
  local file stay as references that open in your browser.
- **Stays local.** No telemetry, no backend, no bundled credentials.

Scorp never downloads audio. An import produces a playlist of references and
matches; the audio always comes from files already on the machine.

## Sign-in and encryption

Scorp keeps a local account: an email address, a password, and a six-digit code
mailed to that address every time the app is unlocked. There is no Scorp server.

- The password is stored only as a PBKDF2-HMAC-SHA256 hash (210,000 iterations,
  random salt). It is never written anywhere.
- The library index, saved playlists and provider tokens are encrypted with
  AES-256-GCM under a master key, and that key is stored wrapped under a key
  derived from your password.
- Codes are sent through your own SMTP account, so the mail password belongs to
  you and no shared secret ships in the app.
- Forgot the password? A reset code re-keys the account. Because the index was
  encrypted under the old key, a reset clears it; your audio files are untouched.

Codes last five minutes, allow five attempts, and are rate limited to five per
hour.

## Landing backdrop

The lock screen and the library open on a slow camera move: 184 WebP frames cut
from a 12-second clip, played once as the app settles, then held.

```
video.mp4  ──ffmpeg──▶  184 × WebP (640×360, q48, 15fps)  ──pack──▶  backdrop.bin (3.5 MB)
```

Regenerate it from any clip:

```bash
./scripts/make-backdrop.sh hero.mp4
```

The frames live compressed in memory and are decoded into a 48-frame LRU cache,
with the animation prefetching ahead of the playhead. Decoding all 184 up front
would cost about 170 MB and compete with the audio engine, so the cache keeps a
window around the current frame instead. The first frame is decoded eagerly, so
the first paint is never empty.

`Landing.frameFor` maps progress through four phases (hold in the fog, lift,
plan across, dive) rather than one linear sweep, because a linear map reads as a
slideshow and a phased one reads as a camera.

## Requirements

| | |
| --- | --- |
| JDK | 21 (build and run) |
| CMake | 3.20+ and a C++17 compiler (engine only) |
| OS | Windows 10+, macOS 12+, Linux with X11 or Wayland |
| Gradle | bundled wrapper, 8.10.2 |

## Build and run

```bash
git clone https://github.com/bhavy-rgb/music_player.git
cd music_player

# 1. compile the C++ engine and stage it into app resources
./scripts/build-native.sh Release        # Windows: scripts\build-native.ps1

# 2. build and start the app
./gradlew run
```

`./gradlew buildNative run` does both in one step when CMake is on `PATH`.
If the engine is missing, Scorp still starts and tells you what to run; only
playback is disabled.

Package a distributable:

```bash
./gradlew packageMsi        # Windows
./gradlew packageDmg        # macOS
./gradlew packageDeb        # Linux
```

Output lands in `app/build/compose/binaries`.

## First run

1. **Library → Add folder.** Pick a folder; the scan indexes tags and falls back
   to file names when tags are missing.
2. Click a row to play. The bottom bar has transport, seek, volume and the
   shuffle/repeat controls.
3. **Queue** and **Lyrics** open from the bottom-right icons.

## Spotify import

Scorp is a public client, so it uses Authorization Code with PKCE and never
holds a client secret.

1. Create an app at <https://developer.spotify.com/dashboard>.
2. Add exactly `http://127.0.0.1:43821/callback` as a redirect URI.
3. Copy the client id into **Settings → Spotify** (or the Import screen).
4. Press **Connect**, approve in the browser, then paste a playlist link.

Your account must be allowed by the app's current developer-access rules.
See [docs/SPOTIFY-SETUP.md](docs/SPOTIFY-SETUP.md) for the failure modes.

## Layout

```
app/     Compose Desktop UI, state, screens
core/    audio bridge, library, queue, lyrics, spotify, security (unit tested)
engine/  C++ audio engine, JNI bridge, CMake build, CLI harness
docs/    architecture, design system, security notes
scripts/ native build helpers
```

## Tests

```bash
./gradlew :core:test
```

Covers the lyric parser, queue semantics, match scoring, input validation, PKCE
vectors, the token vault and path boundaries. The UI and the engine are verified
by building them; the engine also has a CLI harness:

```bash
./engine/build/scorp_cli path/to/track.flac 5
```

## Security

Read [docs/SECURITY.md](docs/SECURITY.md). Short version: tokens are encrypted
at rest with AES-256-GCM, the OAuth callback binds to 127.0.0.1 only, provider
URLs must be https, imports are size-capped, and symlinks are never followed.

## Limitations

- Windows uses the system decoders through miniaudio; some M4A/AAC files may be
  refused depending on the codec set installed.
- Lyrics come from sidecar `.lrc` files. There is no lyrics provider.
- Playlist import is read-only: Scorp does not write back to Spotify.
- The engine targets one output device at a time, the system default.

## License

MIT. See [LICENSE](LICENSE).
