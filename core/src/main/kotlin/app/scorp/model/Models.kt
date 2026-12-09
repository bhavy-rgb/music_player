package app.scorp.model

import kotlinx.serialization.Serializable

/** A playable file that exists on this machine. */
@Serializable
data class Track(
    val id: String,
    val path: String,
    val title: String,
    val artist: String,
    val album: String,
    val durationMs: Long,
    val trackNumber: Int? = null,
    val year: Int? = null,
    val sizeBytes: Long = 0,
    val modifiedAt: Long = 0,
    val addedAt: Long = 0,
) {
    val displayArtist: String get() = artist.ifBlank { "Unknown artist" }
    val displayAlbum: String get() = album.ifBlank { "Unknown album" }
}

/** How an imported entry relates to the local library. */
@Serializable
enum class MatchStatus {
    /** A local file was matched and can be played. */
    MATCHED,

    /** No local file. The entry stays a reference to the provider page. */
    REFERENCE,
}

@Serializable
enum class SourceKind { SPOTIFY, MANUAL, FILE }

/** One row inside an imported playlist. */
@Serializable
data class PlaylistItem(
    val title: String,
    val artist: String,
    val album: String? = null,
    val durationMs: Long = 0,
    val status: MatchStatus = MatchStatus.REFERENCE,
    val trackId: String? = null,
    val sourceUrl: String? = null,
    val sourceTrackId: String? = null,
)

@Serializable
data class Playlist(
    val id: String,
    val name: String,
    val source: SourceKind,
    val sourceUrl: String? = null,
    val ownerName: String? = null,
    val items: List<PlaylistItem> = emptyList(),
    val createdAt: Long = 0,
    val syncedAt: Long? = null,
) {
    val matchedCount: Int get() = items.count { it.status == MatchStatus.MATCHED }
    val referenceCount: Int get() = items.size - matchedCount
}

/** A track as it arrives from a provider, before matching. */
data class ProviderTrack(
    val title: String,
    val artist: String,
    val album: String? = null,
    val durationMs: Long = 0,
    val sourceUrl: String? = null,
    val sourceTrackId: String? = null,
)

data class ProviderPlaylist(
    val name: String,
    val ownerName: String? = null,
    val url: String,
    val tracks: List<ProviderTrack> = emptyList(),
)
