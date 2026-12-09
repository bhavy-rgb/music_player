package app.scorp.security

import java.nio.file.Files
import java.nio.file.LinkOption
import java.nio.file.Path

/**
 * Filesystem boundaries.
 *
 * Imports can name paths, so every path is resolved against an allowed root
 * and checked for symlinks before it is opened. A path that escapes its root
 * is rejected rather than sanitised.
 */
object SafePaths {

    fun within(root: Path, candidate: Path): Boolean {
        val normalRoot = root.toAbsolutePath().normalize()
        val normalCandidate = candidate.toAbsolutePath().normalize()
        return normalCandidate.startsWith(normalRoot)
    }

    fun isPlainFile(path: Path): Boolean =
        Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS) && !Files.isSymbolicLink(path)

    fun readTextCapped(path: Path, maxBytes: Long): String {
        require(maxBytes > 0) { "maxBytes must be positive" }
        val size = Files.size(path)
        if (size > maxBytes) {
            throw IllegalArgumentException("file is larger than the $maxBytes byte limit")
        }
        return Files.readString(path)
    }

    /** Rejects a file that grew past the cap between the check and the read. */
    fun readTextCappedStreaming(path: Path, maxBytes: Long): String {
        Files.newInputStream(path).use { input ->
            val buffer = ByteArray(8 * 1024)
            val out = java.io.ByteArrayOutputStream()
            var total = 0L
            while (true) {
                val read = input.read(buffer)
                if (read <= 0) break
                total += read
                if (total > maxBytes) throw IllegalArgumentException("input exceeds the size limit")
                out.write(buffer, 0, read)
            }
            return out.toString(Charsets.UTF_8)
        }
    }
}
