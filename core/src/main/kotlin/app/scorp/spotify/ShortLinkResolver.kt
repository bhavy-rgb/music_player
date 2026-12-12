package app.scorp.spotify

import app.scorp.security.InputValidation
import app.scorp.security.SpotifyLinkParser
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.time.Duration

/**
 * Follows a share link to the playlist it points at.
 *
 * The Spotify app on a phone shares https://spotify.link/... which carries no
 * id. The redirect is followed here, and the destination is checked before it
 * is trusted: only an https open.spotify.com playlist URL is accepted, so an
 * open redirect cannot be used to point the app somewhere else.
 */
class ShortLinkResolver(
    private val http: HttpClient = HttpClient.newBuilder()
        .connectTimeout(Duration.ofSeconds(15))
        .followRedirects(HttpClient.Redirect.NORMAL)
        .build(),
) {

    suspend fun resolve(raw: String): String? {
        val short = SpotifyLinkParser.shortLink(raw) ?: return null

        val request = HttpRequest.newBuilder(URI.create(short))
            .timeout(Duration.ofSeconds(20))
            .header("User-Agent", "Scorp/1.0")
            .GET()
            .build()

        val response = runCatching { http.send(request, HttpResponse.BodyHandlers.discarding()) }
            .getOrNull() ?: return null

        val finalUrl = InputValidation.httpsUrl(response.uri().toString()) ?: return null
        val uri = runCatching { URI(finalUrl) }.getOrNull() ?: return null
        if (!uri.host.equals("open.spotify.com", ignoreCase = true)) return null

        val id = SpotifyLinkParser.playlistId(finalUrl) ?: return null
        return "https://open.spotify.com/playlist/$id"
    }
}
