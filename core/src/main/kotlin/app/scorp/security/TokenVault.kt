package app.scorp.security

import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardOpenOption
import java.security.SecureRandom
import javax.crypto.SecretKey
import javax.crypto.spec.SecretKeySpec

/**
 * Provider tokens, encrypted at rest.
 *
 * The key is a random 32 bytes in its own file, readable only by this user.
 * That stops another account on the machine and a data folder copied
 * elsewhere; it does not stop code already running as this user.
 */
class TokenVault(
    private val keyFile: Path,
    private val dataFile: Path,
    private val random: SecureRandom = SecureRandom(),
) {

    fun save(values: Map<String, String>) {
        val payload = values.entries
            .filter { it.key.isNotBlank() && it.value.isNotBlank() }
            .joinToString("\n") { "${it.key}=${it.value}" }
        EncryptedFile.write(dataFile, payload.toByteArray(Charsets.UTF_8), key())
    }

    fun load(): Map<String, String> {
        if (!Files.exists(dataFile)) return emptyMap()
        val plain = EncryptedFile.read(dataFile, key()) ?: return emptyMap()
        return plain.toString(Charsets.UTF_8)
            .lineSequence()
            .filter { it.contains('=') }
            .associate { line ->
                val index = line.indexOf('=')
                line.substring(0, index) to line.substring(index + 1)
            }
    }

    fun clear() {
        runCatching { Files.deleteIfExists(dataFile) }
    }

    private fun key(): SecretKey {
        if (!Files.exists(keyFile)) {
            Files.createDirectories(keyFile.parent)
            val bytes = ByteArray(32).also(random::nextBytes)
            Files.write(keyFile, bytes, StandardOpenOption.CREATE_NEW)
            EncryptedFile.restrict(keyFile)
        }
        val existing = Files.readAllBytes(keyFile)
        require(existing.size == 32) { "vault key is corrupt" }
        return SecretKeySpec(existing, "AES")
    }
}
