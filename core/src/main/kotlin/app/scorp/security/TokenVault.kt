package app.scorp.security

import java.nio.file.Files
import java.nio.file.Path
import javax.crypto.SecretKey

/**
 * Provider credentials, encrypted with the account's master key.
 *
 * The key is derived from the account password, so the vault is only readable
 * inside an unlocked session. Deleting the vault file, or resetting the
 * password, leaves nothing behind that can be decrypted.
 */
class TokenVault(
    private val dataFile: Path,
    private val key: SecretKey,
) {

    fun save(values: Map<String, String>) {
        val payload = values.entries
            .filter { it.key.isNotBlank() && it.value.isNotBlank() }
            .joinToString("\n") { "${it.key}=${it.value}" }
        EncryptedFile.write(dataFile, payload.toByteArray(Charsets.UTF_8), key)
    }

    fun load(): Map<String, String> {
        if (!Files.exists(dataFile)) return emptyMap()
        val plain = EncryptedFile.read(dataFile, key) ?: return emptyMap()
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
}
