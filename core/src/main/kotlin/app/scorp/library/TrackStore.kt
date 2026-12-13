package app.scorp.library

import app.scorp.model.Playlist
import app.scorp.model.Track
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
            json.decodeFromString<T>(Files.readString(path))
        } catch (_: Exception) {
            fallback
        }
    }

    private fun write(path: Path, content: String) {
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
