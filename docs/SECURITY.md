# Security

Scorp runs on your machine, stores your library index and holds one third-party
token. That is the whole surface. This document says what is protected, how, and
what is not protected at all.

## Threat model

| Asset | Risk | Control |
| --- | --- | --- |
| Spotify access and refresh tokens | read by another local account, or lifted with a copied data folder | AES-256-GCM at rest, key file owner-only, never logged |
| Library paths | leaked to a third party | nothing leaves the machine; no telemetry |
| Imported playlist data | hostile text, oversized payloads | validation and caps at the boundary |
| OAuth callback | hijacked code or injected state | loopback-only listener, single request, state check, PKCE |
| Files opened by the app | traversal outside chosen folders | root containment plus symlink rejection |

## The checklist, point by point

1. **API keys are not in the repo.** Scorp has no secret to hide: PKCE means no
   client secret exists. The client id is public by design and lives in settings.
2. **No secrets in git history.** `.gitignore` covers `.env*` and
   `secrets.properties`; nothing is generated into the tree at build time.
3. **No shared database key.** There is no backend and no shared database.
4. **No server-side auth.** Nothing to authorise; the app acts only for the user.
5. **Sensitive data is encrypted.** The library index, playlists and provider
   tokens are AES-256-GCM under a key derived from the account password, with a
   random 96-bit IV per write and a 128-bit tag.
5a. **Passwords are hashed, never stored.** PBKDF2-HMAC-SHA256, 210,000
   iterations, per-account salt, constant-time comparison.
5b. **Codes are short-lived and attempt-limited.** Five minutes, five tries,
   five sends per hour, stored only as a keyed hash.
6. **Auth is enforced where it matters.** Every Spotify call carries a bearer
   token that the app refreshes or discards; a 401 is never retried blindly.
7. **Records are locked to their owner.** Data files are written `0600` on
   POSIX and inherit the user profile ACL on Windows.
8. **Tampering is rejected, not repaired.** A modified vault fails the GCM tag
   and reads as empty instead of returning garbage.
9. **No cookies.** No embedded browser, no cookie jar.
10. **No passwords.** OAuth only; Scorp never sees credentials.
11. **Auth attempts are rate limited.** A token bucket allows five attempts per
    minute and reports the wait time.
12. **No bot surface.** No server, no forms reachable from the network.
13. **No SQL.** The library is JSON, so there is no query to parameterise.
14. **All input is validated.** `InputValidation` strips control characters,
    collapses whitespace, caps length, and rejects malformed URLs and file names.
15. **No markup injection.** Compose renders text as text; there is no HTML
    sink in the app. The OAuth callback page is a fixed template with no
    interpolated user data.
16. **Uploads are restricted.** Import payloads are capped at 4 MiB and 20,000
    lines; audio paths must resolve inside a chosen folder; symlinks are skipped.
17. **Provider responses are trimmed.** Only the fields Scorp uses are requested
    and parsed.
18. **The loopback server sends safe headers.** `Cache-Control: no-store`,
    `X-Content-Type-Options: nosniff`, `Referrer-Policy: no-referrer`, one
    request, then it shuts down.
19. **HTTPS is enforced.** Every provider URL is parsed and rejected unless the
    scheme is https with no embedded credentials. The only http listener is
    bound to 127.0.0.1.
20. **Dependencies are scanned.** `NuGetAudit`-style checks are not applicable;
    Gradle's dependency verification and Dependabot are enabled for this repo.

## What is not protected

Be clear about the boundary:

- **The mail password sits under its own key file.** A reset has to send a code
  before the account can be unlocked, so the SMTP password cannot be encrypted
  under the account password. It is protected at the user level instead.
- **Malware running as you can read an unlocked session.** The master key is in
  memory while the app is open, and the mail key file is readable by your user.
- **The lock is not a sandbox.** Someone who can replace the app's files can
  swap in a build that skips the check. The encryption is what protects the
  data; the lock screen is the polite way in.
- **Reference links open in your browser.** Scorp validates the URL scheme but
  cannot vouch for the destination.
- **Nothing is signed.** Release builds are unsigned; verify what you run.

## Reporting

Open a private security advisory on the repository rather than a public issue.
