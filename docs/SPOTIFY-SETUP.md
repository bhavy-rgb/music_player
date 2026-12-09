# Spotify setup

Scorp imports playlist metadata. It cannot play Spotify audio, and it will not
download it.

## Create the app

1. Open <https://developer.spotify.com/dashboard> and create an app.
2. Add this redirect URI exactly, including the port and the trailing path:

   ```
   http://127.0.0.1:43821/callback
   ```

3. Select the Web API. Scorp asks only for `playlist-read-private` and
   `playlist-read-collaborative`.
4. Copy the **client id**. Ignore the client secret; Scorp never uses one.

## Connect

Paste the client id into **Settings → Spotify** and press Connect. Your browser
opens Spotify's consent page; approving it returns to the loopback listener and
the app stores the tokens (encrypted) if "Remember this session" is on.

## When it fails

| Symptom | Cause | Fix |
| --- | --- | --- |
| `INVALID_CLIENT: Invalid redirect URI` | redirect URI mismatch | it must match character for character, including `http` and the port |
| "Port 43821 is busy" | another process holds the port | close it, or change `redirectPort` in `SpotifyConfig` |
| "This account cannot read that playlist" | private playlist, wrong account, or developer access not granted | use the owner account, or request access in the dashboard |
| "The Spotify session expired" | refresh token revoked | Connect again |
| 429 | rate limited | Scorp waits and retries twice, then reports |
| Nothing happens after Connect | browser blocked the loopback | allow localhost connections, or paste the callback URL manually |

## Scope

Developer-mode Spotify apps have user limits and access rules set by Spotify.
Scorp cannot work around them, and does not try.
