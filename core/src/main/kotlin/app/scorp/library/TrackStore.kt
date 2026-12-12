package app.scorp.library

import app.scorp.model.Playlist
import app.scorp.model.Track
import app.scorp.security.EncryptedFile
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.nio.file.attribute.PosixFilePermission

@Serializable
data class LibraryFile(
    val version: Int = 1,
    val roots: List<String> = emptyList(),
    val tracks: List<Track> = emptyList(),
)

@Serializable
data class PlaylistFile(
    val version: Int = 1,
    val playlists: List<Playlist> = emptyList(),
)

/**
 * JSON persistence with atomic replace.
 *
 * A half-written library file would lose the user's index, so every save goes
 * to a sibling temp file and is moved into place with ATOMIC_MOVE.
 */
class TrackStore(
    private val libraryPath: Path,
    private val playlistsPath: Path,
    private val key: javax.crypto.SecretKey? = null,
) {

    private val json = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    fun loadLibrary(): LibraryFile = read(libraryPath, LibraryFile())

    fun saveLibrary(file: LibraryFile) = write(libraryPath, json.encodeToString(file))

    fun loadPlaylists(): PlaylistFile = read(playlistsPath, PlaylistFile())

    fun savePlaylists(file: PlaylistFile) = write(playlistsPath, json.encodeToString(file))

    private inline fun <reified T> read(path: Path, fallback: T): T {
        if (!Files.exists(path)) return fallback
        return try {
            val text = if (key != null && EncryptedFile.isEncrypted(path)) {
                EncryptedFile.read(path, key)?.toString(Charsets.UTF_8)
            } else {
                Files.readString(path)
            }
            if (text == null) fallback else json.decodeFromString<T>(text)
        } catch (_: Exception) {
            fallback
        }
    }

    private fun write(path: Path, content: String) {
        if (key != null) {
            // Everything the library knows is encrypted under the account key,
            // so the index is as private as the password that opens it.
            EncryptedFile.write(path, content.toByteArray(Charsets.UTF_8), key)
            return
        }
        Files.createDirectories(path.parent)
        val temp = path.resolveSibling("${path.fileName}.tmp")
        Files.writeString(temp, content)
        restrictToOwner(temp)
        try {
            Files.move(temp, path, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
        } catch (_: Exception) {
            Files.move(temp, path, StandardCopyOption.REPLACE_EXISTING)
        }
    }

    private fun restrictToOwner(path: Path) {
        try {
            Files.setPosixFilePermissions(
                path,
                setOf(PosixFilePermission.OWNER_READ, PosixFilePermission.OWNER_WRITE),
            )
        } catch (_: UnsupportedOperationException) {
            // Windows inherits the user profile ACL.
        }
    }
}
