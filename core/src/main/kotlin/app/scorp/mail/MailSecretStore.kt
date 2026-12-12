package app.scorp.mail

import app.scorp.security.EncryptedFile
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardOpenOption
import java.security.SecureRandom
import javax.crypto.SecretKey
import javax.crypto.spec.SecretKeySpec

/**
 * Holds the SMTP password.
 *
 * It cannot live under the account password: a password reset has to send a
 * code before the account can be unlocked. So it sits under its own key file,
 * readable only by this user. That is weaker than the token vault by design,
 * and the settings screen says so.
 */
class MailSecretStore(
    private val keyFile: Path,
    private val dataFile: Path,
    private val random: SecureRandom = SecureRandom(),
) {

    fun save(password: String) {
        EncryptedFile.write(dataFile, password.toByteArray(Charsets.UTF_8), key())
    }

    fun load(): String {
        if (!Files.exists(dataFile)) return ""
        val plain = EncryptedFile.read(dataFile, key()) ?: return ""
        return plain.toString(Charsets.UTF_8)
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
        require(existing.size == 32) { "mail key is corrupt" }
        return SecretKeySpec(existing, "AES")
    }
}
