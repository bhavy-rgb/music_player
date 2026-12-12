package app.scorp.security

import java.net.URI

/**
 * Every string that crosses a trust boundary passes through here: provider
 * JSON, clipboard pastes, file names and settings loaded from disk.
 *
 * Rules: strip control characters, cap length, and reject anything whose
 * shape is wrong instead of trying to repair it.
 */
object InputValidation {

    const val MAX_TITLE = 300
    const val MAX_NAME = 200
    const val MAX_URL = 2048
    const val MAX_IMPORT_BYTES = 4L * 1024L * 1024L
    const val MAX_IMPORT_LINES = 20_000

    private val CONTROL = Regex("""[\u0000-\u0008\u000B\u000C\u000E-\u001F\u007F]""")
    private val WHITESPACE = Regex("""\s+""")
    private val SPOTIFY_ID = Regex("""^[A-Za-z0-9]{16,40}$""")
    private val CLIENT_ID = Regex("""^[A-Za-z0-9]{16,64}$""")

    fun text(raw: String?, max: Int = MAX_TITLE): String {
        if (raw.isNullOrEmpty()) return ""
        val cleaned = CONTROL.replace(raw, "")
        val collapsed = WHITESPACE.replace(cleaned, " ").trim()
        return if (collapsed.length <= max) collapsed else collapsed.take(max).trimEnd()
    }

    /** Absolute https URL with no credentials embedded, or null. */
    fun httpsUrl(raw: String?): String? {
        if (raw.isNullOrBlank() || raw.length > MAX_URL) return null
        val trimmed = raw.trim()
        val uri = runCatching { URI(trimmed) }.getOrNull() ?: return null
        if (!uri.scheme.equals("https", ignoreCase = true)) return null
        if (uri.userInfo != null) return null
        val host = uri.host ?: return null
        if (host.isBlank() || host.contains(' ')) return null
        return uri.toString()
    }

    /** A Spotify playlist URL, normalised to https://open.spotify.com/... */
    fun spotifyPlaylistUrl(raw: String?): String? {
        val id = SpotifyLinkParser.playlistId(raw) ?: return null
        return "https://open.spotify.com/playlist/$id"
    }

    fun isValidSpotifyId(id: String?): Boolean =
        id != null && SPOTIFY_ID.matches(id)

    fun isValidClientId(id: String?): Boolean =
        id != null && CLIENT_ID.matches(id)

    /** Rejects path separators and dot segments in a user-supplied file name. */
    fun safeFileName(raw: String?): String? {
        val name = text(raw, MAX_NAME)
        if (name.isEmpty()) return null
        if (name.contains('/') || name.contains('\\') || name.contains("..")) return null
        if (name.any { it.code < 32 }) return null
        return name
    }
}

object SpotifyLinkParser {

    private val URL_ID = Regex("""open\.spotify\.com/(?:intl-[a-z-]+/)?playlist/([A-Za-z0-9]+)""")
    private val URI_ID = Regex("""^spotify:playlist:([A-Za-z0-9]+)$""")
    private val BARE_ID = Regex("""^[A-Za-z0-9]{22}$""")

    /** Hosts the mobile Share sheet hands out. They redirect to open.spotify.com. */
    private val SHORT_HOSTS = setOf("spotify.link", "spoti.fi")

    fun playlistId(raw: String?): String? {
        if (raw.isNullOrBlank()) return null
        val value = raw.trim()
        if (value.length > 2048) return null

        URI_ID.matchEntire(value)?.let { return it.groupValues[1] }
        if (BARE_ID.matches(value)) return value

        val normalised = if (value.startsWith("http")) value else "https://$value"
        val uri = runCatching { URI(normalised) }.getOrNull() ?: return null
        if (!uri.host.equals("open.spotify.com", ignoreCase = true)) return null
        return URL_ID.find(normalised)?.groupValues?.get(1)
    }

    /**
     * True for the short links the Spotify app shares on phones. They carry no
     * playlist id, so they have to be followed before they can be parsed.
     */
    fun shortLink(raw: String?): String? {
        if (raw.isNullOrBlank() || raw.length > 2048) return null
        val normalised = if (raw.startsWith("http")) raw.trim() else "https://${raw.trim()}"
        val uri = runCatching { URI(normalised) }.getOrNull() ?: return null
        if (!uri.scheme.equals("https", ignoreCase = true)) return null
        val host = uri.host?.lowercase() ?: return null
        return if (host in SHORT_HOSTS) uri.toString() else null
    }
}
