package app.scorp.security

import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

@Serializable
data class AccountRecord(
    val email: String,
    val passwordSalt: String,
    val passwordHash: String,
    val keySalt: String,
    val wrappedKey: String,
    val otpSalt: String,
    val iterations: Int = PasswordHasher.ITERATIONS,
    val createdAt: Long = 0,
)

/**
 * The local account.
 *
 * The password is never stored: only a PBKDF2 hash of it, with a random salt.
 * The master key that encrypts the library is stored wrapped under a key
 * derived from the password, so a wrong password cannot open the data and a
 * copied account file is useless without the password.
 */
class AccountStore(private val path: Path, private val random: SecureRandom = SecureRandom()) {

    private val json = Json { prettyPrint = true; ignoreUnknownKeys = true }

    fun exists(): Boolean = Files.exists(path)

    fun load(): AccountRecord? {
        if (!Files.exists(path)) return null
        return runCatching { json.decodeFromString<AccountRecord>(Files.readString(path)) }.getOrNull()
    }

    /** Creates the account and returns the master key the caller must keep for this session. */
    fun create(email: String, password: CharArray): Pair<AccountRecord, SecretKey> {
        val passwordSalt = PasswordHasher.newSalt()
        val passwordHash = PasswordHasher.hash(password, passwordSalt)

        val keySalt = PasswordHasher.newSalt()
        val kek = PasswordHasher.deriveKey(password, keySalt)
        val masterBytes = ByteArray(32).also(random::nextBytes)
        val wrapped = wrap(kek, masterBytes)

        val record = AccountRecord(
            email = email,
            passwordSalt = b64(passwordSalt),
            passwordHash = b64(passwordHash),
            keySalt = b64(keySalt),
            wrappedKey = b64(wrapped),
            otpSalt = b64(ByteArray(32).also(random::nextBytes)),
            createdAt = System.currentTimeMillis(),
        )
        save(record)
        return record to SecretKeySpec(masterBytes, "AES")
    }

    /** Returns the master key, or null when the password is wrong. */
    fun unlock(password: CharArray): SecretKey? {
        val record = load() ?: return null
        val salt = unb64(record.passwordSalt)
        val expected = unb64(record.passwordHash)
        if (!PasswordHasher.verify(password, salt, expected, record.iterations)) return null

        val kek = PasswordHasher.deriveKey(password, unb64(record.keySalt), record.iterations)
        val masterBytes = runCatching { unwrap(kek, unb64(record.wrappedKey)) }.getOrNull() ?: return null
        return SecretKeySpec(masterBytes, "AES")
    }

    /** Re-wraps the same master key under a new password. */
    fun changePassword(newPassword: CharArray, masterKey: SecretKey): AccountRecord {
        val record = load() ?: throw IllegalStateException("no account")
        val passwordSalt = PasswordHasher.newSalt()
        val keySalt = PasswordHasher.newSalt()
        val kek = PasswordHasher.deriveKey(newPassword, keySalt)

        val updated = record.copy(
            passwordSalt = b64(passwordSalt),
            passwordHash = b64(PasswordHasher.hash(newPassword, passwordSalt)),
            keySalt = b64(keySalt),
            wrappedKey = b64(wrap(kek, masterKey.encoded)),
        )
        save(updated)
        return updated
    }

    /**
     * Used by the reset flow, where the old password is gone and the master key
     * with it: the wrapped key is replaced, and any data encrypted under the old
     * key becomes unreadable by design.
     */
    fun replaceAfterReset(newPassword: CharArray): SecretKey {
        val record = load() ?: throw IllegalStateException("no account")
        val passwordSalt = PasswordHasher.newSalt()
        val keySalt = PasswordHasher.newSalt()
        val kek = PasswordHasher.deriveKey(newPassword, keySalt)
        val masterBytes = ByteArray(32).also(random::nextBytes)

        val updated = record.copy(
            passwordSalt = b64(passwordSalt),
            passwordHash = b64(PasswordHasher.hash(newPassword, passwordSalt)),
            keySalt = b64(keySalt),
            wrappedKey = b64(wrap(kek, masterBytes)),
            otpSalt = b64(ByteArray(32).also(random::nextBytes)),
        )
        save(updated)
        return SecretKeySpec(masterBytes, "AES")
    }

    fun delete() {
        runCatching { Files.deleteIfExists(path) }
    }

    private fun save(record: AccountRecord) {
        Files.createDirectories(path.parent)
        val temp = path.resolveSibling("${path.fileName}.tmp")
        Files.writeString(temp, json.encodeToString(record))
        EncryptedFile.restrict(temp)
        try {
            Files.move(temp, path, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
        } catch (_: Exception) {
            Files.move(temp, path, StandardCopyOption.REPLACE_EXISTING)
        }
    }

    private fun wrap(kek: SecretKey, plain: ByteArray): ByteArray {
        val iv = ByteArray(12).also(random::nextBytes)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, kek, GCMParameterSpec(128, iv))
        return iv + cipher.doFinal(plain)
    }

    private fun unwrap(kek: SecretKey, payload: ByteArray): ByteArray {
        require(payload.size > 12) { "wrapped key is truncated" }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, kek, GCMParameterSpec(128, payload.copyOfRange(0, 12)))
        return cipher.doFinal(payload.copyOfRange(12, payload.size))
    }

    private fun b64(bytes: ByteArray): String = Base64.getEncoder().encodeToString(bytes)

    private fun unb64(value: String): ByteArray = Base64.getDecoder().decode(value)
}
