package app.scorp.library

import app.scorp.model.Track
import java.io.IOException
import java.nio.file.FileVisitResult
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.SimpleFileVisitor
import java.nio.file.attribute.BasicFileAttributes

data class ScanResult(
    val tracks: List<Track>,
    val skipped: Int,
    val roots: List<String>,
    val errors: List<String> = emptyList(),
)

/**
 * Walks the configured folders and indexes audio files.
 *
 * Symbolic links are never followed: a link can point anywhere on disk, and
 * following it would let an import escape the folders the user chose.
 */
class LibraryScanner(
    private val reader: MetadataReader = MetadataReader(),
    private val maxDepth: Int = 12,
) {

    fun scan(roots: List<Path>, onProgress: (Int, String) -> Unit = { _, _ -> }): ScanResult {
        val tracks = mutableListOf<Track>()
        val errors = mutableListOf<String>()
        var skipped = 0

        for (root in roots) {
            if (!Files.isDirectory(root)) {
                errors += "Folder is missing: ${root}"
                continue
            }
            val visitor = object : SimpleFileVisitor<Path>() {
                override fun preVisitDirectory(dir: Path, attrs: BasicFileAttributes): FileVisitResult {
                    if (Files.isSymbolicLink(dir)) return FileVisitResult.SKIP_SUBTREE
                    if (dir != root && dir.fileName.toString().startsWith(".")) {
                        return FileVisitResult.SKIP_SUBTREE
                    }
                    val depth = root.relativize(dir).nameCount
                    return if (depth > maxDepth) FileVisitResult.SKIP_SUBTREE else FileVisitResult.CONTINUE
                }

                override fun visitFile(file: Path, attrs: BasicFileAttributes): FileVisitResult {
                    if (!attrs.isRegularFile) return FileVisitResult.CONTINUE
                    if (Files.isSymbolicLink(file)) return FileVisitResult.CONTINUE

                    val ext = file.fileName.toString().substringAfterLast('.', "").lowercase()
                    if (ext !in AUDIO_EXTENSIONS) return FileVisitResult.CONTINUE
                    if (attrs.size() == 0L) {
                        skipped += 1
                        return FileVisitResult.CONTINUE
                    }

                    try {
                        tracks += reader.read(file)
                        onProgress(tracks.size, file.fileName.toString())
                    } catch (_: Exception) {
                        skipped += 1
                    }
                    return FileVisitResult.CONTINUE
                }

                override fun visitFileFailed(file: Path, exc: IOException): FileVisitResult {
                    skipped += 1
                    return FileVisitResult.CONTINUE
                }
            }
            try {
                Files.walkFileTree(root, visitor)
            } catch (e: Exception) {
                errors += "Could not read ${root.fileName}: ${e.message}"
            }
        }

        val deduped = tracks.distinctBy { it.path }.sortedWith(
            compareBy({ it.artist.lowercase() }, { it.album.lowercase() }, { it.trackNumber ?: Int.MAX_VALUE }, { it.title.lowercase() }),
        )
        return ScanResult(deduped, skipped, roots.map { it.toString() }, errors)
    }

    companion object {
        val AUDIO_EXTENSIONS = setOf("mp3", "flac", "wav", "m4a", "aac", "ogg", "oga", "opus", "wma", "aif", "aiff")
    }
}
