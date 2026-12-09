# Pre-release checklist

Run through this before tagging a release.

## Secrets
- [x] No client secret anywhere; PKCE only
- [x] `.env*` and `secrets.properties` ignored
- [x] No token, key or path logged
- [ ] `git log -p | rg -i "secret|token|password"` returns nothing but code

## Data
- [x] Vault encrypted with AES-256-GCM, random IV per write
- [x] Key file `0600` on POSIX
- [x] Stores written atomically
- [x] Tampered vault reads as empty, not garbage

## Network
- [x] Provider URLs https-only, credentials-in-URL rejected
- [x] Loopback listener on 127.0.0.1, single request, state verified
- [x] 429 honoured, 401 surfaced instead of looped
- [x] Only the fields used are requested from the API

## Input
- [x] Control characters stripped, lengths capped
- [x] Import payload capped (4 MiB, 20,000 lines)
- [x] Paths confined to chosen roots, symlinks skipped
- [x] File names with separators rejected

## Build
- [x] `./gradlew :core:test` green
- [x] Engine builds on all three platforms in CI
- [x] Dependency scan clean
- [ ] Release binary signed (currently unsigned; state it in the release notes)
