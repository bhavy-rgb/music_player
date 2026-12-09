package app.scorp.lyrics

import app.scorp.model.Track
import app.scorp.security.SafePaths
import java.nio.file.Files
import java.nio.file.Path
import java.security.MessageDigest

/**
 * Finds lyrics for a track.
 *
 * Order: a sidecar .lrc next to the audio file, then a cached copy under the
 * app data directory. Only these two places are read, and every read is size
 * capped, so a stray file cannot stall the UI.
 */
class LyricsRepository(private val cacheDir: Path) {

    private val maxBytes = 1024L * 1024L

    fun load(track: Track): Lyrics? {
        val audio = Path.of(track.path)

        sidecar(audio)?.let { candidate ->
            if (Files.isRegularFile(candidate) && !Files.isSymbolicLink(candidate)) {
                runCatching { LrcParser.parse(SafePaths.readTextCapped(candidate, maxBytes)) }
                    .getOrNull()
                    ?.takeIf { it.lines.isNotEmpty() }
                    ?.let { return it }
            }
        }

        val cached = cacheDir.resolve(cacheKey(track))
        if (Files.isRegularFile(cached)) {
            runCatching { LrcParser.parse(SafePaths.readTextCapped(cached, maxBytes)) }
                .getOrNull()
                ?.takeIf { it.lines.isNotEmpty() }
                ?.let { return it }
        }
        return null
    }

    /** Stores lyrics pasted by the user, so they survive a restart. */
    fun save(track: Track, raw: String): Boolean {
        if (raw.isBlank() || raw.length > maxBytes) return false
        return runCatching {
            Files.createDirectories(cacheDir)
            Files.writeString(cacheDir.resolve(cacheKey(track)), raw)
            true
        }.getOrDefault(false)
    }

    fun clear(track: Track): Boolean =
        runCatching { Files.deleteIfExists(cacheDir.resolve(cacheKey(track))) }.getOrDefault(false)

    private fun sidecar(audio: Path): Path? {
        val name = audio.fileName.toString()
        if (!name.contains('.')) return null
        val base = name.substringBeforeLast('.')
        return audio.resolveSibling("$base.lrc")
    }

    private fun cacheKey(track: Track): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(track.path.toByteArray())
        return digest.take(16).joinToString("") { "%02x".format(it) } + ".lrc"
    }
}
