package app.scorp.security

import java.security.SecureRandom
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * PBKDF2-HMAC-SHA256 for the account password and for the key-encryption key.
 *
 * PBKDF2 is used because it ships with the JDK, so the app has no native crypto
 * dependency and no build step that can fail on a user's machine. 210,000
 * iterations is the current OWASP figure for this algorithm; it is stored with
 * each account so the cost can be raised later without locking anyone out.
 */
object PasswordHasher {

    const val ITERATIONS = 210_000
    private const val KEY_BITS = 256

    fun newSalt(): ByteArray = ByteArray(16).also { SecureRandom().nextBytes(it) }

    fun hash(password: CharArray, salt: ByteArray, iterations: Int = ITERATIONS): ByteArray =
        derive(password, salt, iterations).encoded

    /** Constant-time comparison, so a wrong password leaks nothing by timing. */
    fun verify(
        password: CharArray,
        salt: ByteArray,
        expected: ByteArray,
        iterations: Int = ITERATIONS,
    ): Boolean {
        val actual = hash(password, salt, iterations)
        if (actual.size != expected.size) return false
        var diff = 0
        for (i in actual.indices) {
            diff = diff or (actual[i].toInt() xor expected[i].toInt())
        }
        return diff == 0
    }

    fun deriveKey(password: CharArray, salt: ByteArray, iterations: Int = ITERATIONS): SecretKey =
        derive(password, salt, iterations)

    private fun derive(password: CharArray, salt: ByteArray, iterations: Int): SecretKey {
        val spec = PBEKeySpec(password, salt, iterations, KEY_BITS)
        try {
            val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
            return SecretKeySpec(factory.generateSecret(spec).encoded, "AES")
        } finally {
            spec.clearPassword()
        }
    }

    fun wipe(chars: CharArray) {
        chars.fill('\u0000')
    }
}
