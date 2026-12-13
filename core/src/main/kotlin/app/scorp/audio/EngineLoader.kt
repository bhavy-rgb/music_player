package app.scorp.audio

import app.scorp.settings.AppPaths
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.nio.file.attribute.PosixFilePermission
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Loads libscorp_engine from the packaged resources.
 *
 * The library is extracted to a private temp directory rather than loaded in
 * place: a resource stream inside a jar cannot be passed to System.load, and
 * the copy lets us restrict permissions before the file is mapped.
 */
object EngineLoader {

    private val loaded = AtomicBoolean(false)

    @Volatile
    private var failure: String? = null

    fun ensureLoaded() {
        if (loaded.get()) return
        failure?.let { throw AudioEngineException(it) }
        synchronized(this) {
            if (loaded.get()) return
            try {
                load()
                loaded.set(true)
            } catch (e: Throwable) {
                failure = "The audio engine is not built for this machine.\n\n" +
                    "Run this once, then start Scorp again:\n" +
                    if (AppPaths.isWindows()) {
                        "    powershell -ExecutionPolicy Bypass -File .\\scripts\\build-native.ps1"
                    } else {
                        "    ./scripts/build-native.sh"
                    }
                throw AudioEngineException(failure!!, e)
            }
        }
    }

    private fun load() {
        val os = AppPaths.osTag()
        val arch = AppPaths.archTag()
        val libName = AppPaths.nativeLibName()
        val resource = "native/$os-$arch/$libName"

        val stream = EngineLoader::class.java.classLoader.getResourceAsStream(resource)
        if (stream == null) {
            // Fall back to an installed library on java.library.path, which is
            // what a packaged desktop install uses.
            try {
                System.loadLibrary("scorp_engine")
            } catch (e: UnsatisfiedLinkError) {
                throw AudioEngineException("$libName was not found at $resource", e)
            }
            return
        }

        val dir = Files.createTempDirectory("scorp-engine")
        restrictToOwner(dir)
        val target = dir.resolve(libName)
        stream.use { input -> Files.copy(input, target, StandardCopyOption.REPLACE_EXISTING) }
        target.toFile().deleteOnExit()
        dir.toFile().deleteOnExit()
        restrictToOwner(target)
        System.load(target.toAbsolutePath().toString())
    }

    private fun restrictToOwner(path: Path) {
        try {
            val perms = if (Files.isDirectory(path)) {
                setOf(
                    PosixFilePermission.OWNER_READ,
                    PosixFilePermission.OWNER_WRITE,
                    PosixFilePermission.OWNER_EXECUTE,
                )
            } else {
                setOf(PosixFilePermission.OWNER_READ, PosixFilePermission.OWNER_EXECUTE)
            }
            Files.setPosixFilePermissions(path, perms)
        } catch (_: UnsupportedOperationException) {
            // Windows: the per-user temp directory ACL already applies.
        }
    }
}
