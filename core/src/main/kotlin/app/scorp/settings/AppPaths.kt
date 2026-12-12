package app.scorp.settings

import java.nio.file.Files
import java.nio.file.Path

/**
 * Per-user locations. Nothing is written outside these directories, and no
 * path is ever derived from user-supplied text.
 */
object AppPaths {
    private val os: String = System.getProperty("os.name").orEmpty().lowercase()

    fun isWindows(): Boolean = os.contains("win")
    fun isMac(): Boolean = os.contains("mac")

    fun dataDir(): Path {
        val home = Path.of(System.getProperty("user.home"))
        val dir = when {
            isWindows() -> Path.of(System.getenv("APPDATA") ?: home.toString()).resolve("Scorp")
            isMac() -> home.resolve("Library").resolve("Application Support").resolve("Scorp")
            else -> Path.of(System.getenv("XDG_DATA_HOME") ?: home.resolve(".local").resolve("share").toString())
                .resolve("scorp")
        }
        return Files.createDirectories(dir)
    }

    fun cacheDir(): Path {
        val home = Path.of(System.getProperty("user.home"))
        val dir = when {
            isWindows() -> Path.of(System.getenv("LOCALAPPDATA") ?: dataDir().toString()).resolve("Scorp").resolve("cache")
            isMac() -> home.resolve("Library").resolve("Caches").resolve("Scorp")
            else -> Path.of(System.getenv("XDG_CACHE_HOME") ?: home.resolve(".cache").resolve("scorp").toString())
        }
        return Files.createDirectories(dir)
    }

    fun settingsFile(): Path = dataDir().resolve("settings.json")
    fun accountFile(): Path = dataDir().resolve("account.json")
    fun otpFile(): Path = dataDir().resolve("otp.json")
    fun libraryFile(): Path = dataDir().resolve("library.json")
    fun playlistsFile(): Path = dataDir().resolve("playlists.json")
    fun lyricsDir(): Path = Files.createDirectories(dataDir().resolve("lyrics"))
    fun vaultDataFile(): Path = dataDir().resolve("vault.bin")
    fun mailKeyFile(): Path = dataDir().resolve("mail.key")
    fun mailSecretFile(): Path = dataDir().resolve("mail.bin")
    fun logFile(): Path = dataDir().resolve("scorp.log")

    fun osTag(): String = when {
        isWindows() -> "windows"
        isMac() -> "macos"
        else -> "linux"
    }

    fun archTag(): String {
        val arch = System.getProperty("os.arch").orEmpty().lowercase()
        return when {
            arch.contains("aarch64") || arch.contains("arm64") -> "arm64"
            arch.contains("64") -> "x64"
            else -> arch
        }
    }

    fun nativeLibName(): String = when {
        isWindows() -> "scorp_engine.dll"
        isMac() -> "libscorp_engine.dylib"
        else -> "libscorp_engine.so"
    }
}
