package app.scorp.spotify

import app.scorp.library.TrackMatcher
import app.scorp.model.MatchStatus
import app.scorp.model.Playlist
import app.scorp.model.PlaylistItem
import app.scorp.model.SourceKind
import app.scorp.model.Track
import app.scorp.security.InputValidation
import app.scorp.security.SpotifyLinkParser
import java.util.UUID

/**
 * Turns a Spotify playlist into a Scorp playlist.
 *
 * Nothing is downloaded. Each provider row either matches a file the user
 * already has, or is kept as a reference with its provider link, so the app
 * never becomes a way to obtain audio it has no rights to.
 */
class SpotifyImporter(
    private val api: SpotifyApi = SpotifyApi(),
    private val shortLinks: ShortLinkResolver = ShortLinkResolver(),
) {

    suspend fun import(
        rawUrl: String,
        tokens: SpotifyTokens,
        library: List<Track>,
        onProgress: (done: Int, total: Int) -> Unit = { _, _ -> },
    ): Playlist {
        val directId = SpotifyLinkParser.playlistId(rawUrl)
        val playlistId = directId
            ?: SpotifyLinkParser.shortLink(rawUrl)?.let { short ->
                val resolved = shortLinks.resolve(short)
                    ?: throw SpotifyAuthException("That share link could not be opened. Copy the link again from Spotify.")
                SpotifyLinkParser.playlistId(resolved)
            }
            ?: throw SpotifyAuthException(
                "Paste a Spotify playlist link, for example https://open.spotify.com/playlist/...",
            )

        val provider = api.playlist(tokens, playlistId)
        val items = mutableListOf<PlaylistItem>()

        provider.tracks.forEachIndexed { index, track ->
            val match = TrackMatcher.best(track, library)
            items += PlaylistItem(
                title = InputValidation.text(track.title),
                artist = InputValidation.text(track.artist),
                album = track.album,
                durationMs = track.durationMs,
                status = if (match != null) MatchStatus.MATCHED else MatchStatus.REFERENCE,
                trackId = match?.id,
                sourceUrl = track.sourceUrl ?: provider.url,
                sourceTrackId = track.sourceTrackId,
            )
            if (index % 25 == 0) onProgress(index, provider.tracks.size)
        }
        onProgress(provider.tracks.size, provider.tracks.size)

        return Playlist(
            id = UUID.randomUUID().toString(),
            name = provider.name,
            source = SourceKind.SPOTIFY,
            sourceUrl = provider.url,
            ownerName = provider.ownerName,
            items = items,
            createdAt = System.currentTimeMillis(),
            syncedAt = System.currentTimeMillis(),
        )
    }
}
