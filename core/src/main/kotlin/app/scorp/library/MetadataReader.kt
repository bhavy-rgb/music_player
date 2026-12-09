package app.scorp.library

import app.scorp.model.Track
import org.jaudiotagger.audio.AudioFileIO
import org.jaudiotagger.tag.FieldKey
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.attribute.BasicFileAttributes
import java.security.MessageDigest

/**
 * Reads tags, falling back to the file name.
 *
 * Tag parsing is best-effort: a corrupt or unusual file must still appear in
 * the library, because a library that silently drops files is worse than one
 * with a filename-derived title.
 */
class MetadataReader {

    fun read(path: Path): Track {
        val attrs = readAttributes(path)
        val fileName = path.fileName.toString().substringBeforeLast('.')

        var title = fileName
        var artist = ""
        var album = ""
        var trackNumber: Int? = null
        var year: Int? = null
        var durationMs = 0L

        try {
            val audio = AudioFileIO.read(path.toFile())
            val tag = audio.tag
            durationMs = audio.audioHeader.trackLength.toLong() * 1000
            if (tag != null) {
                title = tag.getFirst(FieldKey.TITLE).ifBlank { title }
                artist = tag.getFirst(FieldKey.ARTIST)
                album = tag.getFirst(FieldKey.ALBUM)
                trackNumber = tag.getFirst(FieldKey.TRACK).takeWhile { it.isDigit() }.toIntOrNull()
                year = tag.getFirst(FieldKey.YEAR).take(4).toIntOrNull()
            }
        } catch (_: Exception) {
            // Keep the filename-derived values.
        }

        if (artist.isBlank() || album.isBlank()) {
            val guessed = guessFromFileName(fileName)
            if (artist.isBlank()) artist = guessed.first
            if (album.isBlank()) album = guessed.second
        }

        return Track(
            id = stableId(path),
            path = path.toAbsolutePath().toString(),
            title = title.trim(),
            artist = artist.trim(),
            album = album.trim(),
            durationMs = durationMs,
            trackNumber = trackNumber,
            year = year,
            sizeBytes = attrs.size(),
            modifiedAt = attrs.lastModifiedTime().toMillis(),
            addedAt = System.currentTimeMillis(),
        )
    }

    private fun readAttributes(path: Path): BasicFileAttributes =
        Files.readAttributes(path, BasicFileAttributes::class.java)

    /** "Artist - Title" from the filename, when the tags are empty. */
    private fun guessFromFileName(name: String): Pair<String, String> {
        val cleaned = name.replace('_', ' ').trim()
        val split = cleaned.split(" - ", limit = 2)
        return if (split.size == 2) split[0].trim() to "" else "" to ""
    }

    /** Id is derived from the absolute path so rescans update instead of duplicate. */
    private fun stableId(path: Path): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val bytes = digest.digest(path.toAbsolutePath().toString().toByteArray())
        return bytes.take(12).joinToString("") { "%02x".format(it) }
    }
}
