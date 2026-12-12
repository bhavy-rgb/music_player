package app.scorp.settings

import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption

@Serializable
enum class ThemeMode { DARK, LIGHT, SYSTEM }

@Serializable
data class Settings(
    val theme: ThemeMode = ThemeMode.DARK,
    val reducedMotion: Boolean = false,
    val volume: Float = 0.8f,
    val libraryRoots: List<String> = emptyList(),
    val spotifyClientId: String = "",
    val rememberSpotifySession: Boolean = true,
    val lyricsVisible: Boolean = false,
    val mail: app.scorp.mail.MailConfig = app.scorp.mail.MailConfig(),
)

class SettingsStore(private val path: Path) {

    private val json = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    fun load(): Settings {
        if (!Files.exists(path)) return Settings()
        return runCatching { json.decodeFromString<Settings>(Files.readString(path)) }
            .getOrDefault(Settings())
    }

    fun save(settings: Settings) {
        runCatching {
            Files.createDirectories(path.parent)
            val temp = path.resolveSibling("${path.fileName}.tmp")
            Files.writeString(temp, json.encodeToString(settings))
            runCatching {
                Files.move(temp, path, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
            }.onFailure {
                Files.move(temp, path, StandardCopyOption.REPLACE_EXISTING)
            }
        }
    }
}
