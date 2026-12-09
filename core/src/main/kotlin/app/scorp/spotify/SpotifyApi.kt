package app.scorp.spotify

import app.scorp.model.ProviderPlaylist
import app.scorp.model.ProviderTrack
import app.scorp.security.InputValidation
import kotlinx.coroutines.delay
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.time.Duration

@Serializable
private data class PlaylistResponse(
    val name: String = "",
    val owner: Owner? = null,
)

@Serializable
private data class Owner(val display_name: String? = null)

@Serializable
private data class TracksPage(
    val items: List<Item> = emptyList(),
    val next: String? = null,
)

@Serializable
private data class Item(val track: TrackDto? = null)

@Serializable
private data class TrackDto(
    val id: String? = null,
    val name: String = "",
    val duration_ms: Long = 0,
    val artists: List<Artist> = emptyList(),
    val album: Album? = null,
    val external_urls: ExternalUrls? = null,
)

@Serializable
private data class Artist(val name: String = "")

@Serializable
private data class Album(val name: String? = null)

@Serializable
private data class ExternalUrls(val spotify: String? = null)

/**
 * Read-only Web API client for playlist import.
 *
 * Only the fields Scorp uses are requested, so responses stay small and the
 * app never holds more personal data than it needs.
 */
class SpotifyApi(
    private val http: HttpClient = HttpClient.newBuilder()
        .connectTimeout(Duration.ofSeconds(15))
        .build(),
    private val json: Json = Json { ignoreUnknownKeys = true },
) {

    suspend fun playlist(tokens: SpotifyTokens, playlistId: String): ProviderPlaylist {
        if (!InputValidation.isValidSpotifyId(playlistId)) {
            throw SpotifyAuthException("That does not look like a Spotify playlist link.")
        }

        val meta = get(tokens, "https://api.spotify.com/v1/playlists/$playlistId?fields=name,owner(display_name)")
        val playlistMeta = runCatching { json.decodeFromString<PlaylistResponse>(meta) }
            .getOrElse { throw SpotifyAuthException("Spotify returned an unreadable playlist.") }

        val tracks = mutableListOf<ProviderTrack>()
        var url: String? = "https://api.spotify.com/v1/playlists/$playlistId/tracks" +
            "?limit=100&fields=next,items(track(id,name,duration_ms,artists(name),album(name),external_urls(spotify)))"

        var guard = 0
        while (url != null && guard < 40) {
            val body = get(tokens, url)
            val page = runCatching { json.decodeFromString<TracksPage>(body) }
                .getOrElse { throw SpotifyAuthException("Spotify returned an unreadable track page.") }

            page.items.mapNotNull { it.track }.forEach { dto ->
                if (dto.name.isBlank()) return@forEach
                tracks += ProviderTrack(
                    title = InputValidation.text(dto.name),
                    artist = InputValidation.text(dto.artists.joinToString(", ") { it.name }),
                    album = dto.album?.name?.let { InputValidation.text(it) },
                    durationMs = dto.duration_ms.coerceAtLeast(0),
                    sourceUrl = InputValidation.httpsUrl(dto.external_urls?.spotify),
                    sourceTrackId = dto.id,
                )
            }
            url = page.next
            guard += 1
        }

        return ProviderPlaylist(
            name = InputValidation.text(playlistMeta.name).ifBlank { "Spotify playlist" },
            ownerName = playlistMeta.owner?.display_name?.let { InputValidation.text(it) },
            url = "https://open.spotify.com/playlist/$playlistId",
            tracks = tracks,
        )
    }

    private suspend fun get(tokens: SpotifyTokens, url: String, attempt: Int = 0): String {
        val safeUrl = InputValidation.httpsUrl(url)
            ?: throw SpotifyAuthException("Refusing a non-https provider URL.")

        val request = HttpRequest.newBuilder(URI.create(safeUrl))
            .timeout(Duration.ofSeconds(30))
            .header("Authorization", "Bearer ${tokens.accessToken}")
            .header("Accept", "application/json")
            .GET()
            .build()

        val response = http.send(request, HttpResponse.BodyHandlers.ofString())

        return when {
            response.statusCode() in 200..299 -> response.body()
            response.statusCode() == 401 -> throw SpotifyAuthException("The Spotify session expired. Connect again.")
            response.statusCode() == 403 -> throw SpotifyAuthException("This account cannot read that playlist.")
            response.statusCode() == 404 -> throw SpotifyAuthException("That playlist was not found.")
            response.statusCode() == 429 && attempt < 2 -> {
                val wait = response.headers().firstValue("Retry-After").orElse("2").toLongOrNull() ?: 2
                delay(wait.coerceIn(1, 30) * 1000)
                get(tokens, url, attempt + 1)
            }
            else -> throw SpotifyAuthException("Spotify request failed (${response.statusCode()}).")
        }
    }
}
