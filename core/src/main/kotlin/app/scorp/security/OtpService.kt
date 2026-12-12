package app.scorp.security

import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.nio.file.Files
import java.nio.file.Path
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

@Serializable
data class OtpChallenge(
    val hash: String,
    val issuedAt: Long,
    val expiresAt: Long,
    val attempts: Int = 0,
    val sends: List<Long> = emptyList(),
)

enum class OtpResult { OK, WRONG, EXPIRED, LOCKED, NONE }

/**
 * Six-digit codes, valid for five minutes.
 *
 * Only a keyed hash of the code is stored, so reading the file does not hand
 * over a live code. Attempts are counted and the code dies after five wrong
 * tries, which is what stops a six-digit space from being brute forced.
 */
class OtpService(
    private val path: Path,
    private val clock: () -> Long = System::currentTimeMillis,
    private val random: SecureRandom = SecureRandom(),
) {

    private val json = Json { prettyPrint = true; ignoreUnknownKeys = true }

    companion object {
        const val TTL_MS = 5 * 60_000L
        const val RESEND_COOLDOWN_MS = 60_000L
        const val MAX_ATTEMPTS = 5
        const val MAX_SENDS_PER_HOUR = 5
    }

    /** Creates a code and returns it, so the caller can mail it. */
    fun issue(saltBase64: String): String? {
        val now = clock()
        val previous = load()
        val sends = (previous?.sends ?: emptyList()).filter { now - it < 3_600_000L }
        if (sends.size >= MAX_SENDS_PER_HOUR) return null

        val code = buildString { repeat(6) { append(random.nextInt(10)) } }
        val challenge = OtpChallenge(
            hash = hash(code, saltBase64),
            issuedAt = now,
            expiresAt = now + TTL_MS,
            attempts = 0,
            sends = sends + now,
        )
        save(challenge)
        return code
    }

    fun verify(code: String, saltBase64: String): OtpResult {
        val challenge = load() ?: return OtpResult.NONE
        val now = clock()
        if (now > challenge.expiresAt) {
            clear()
            return OtpResult.EXPIRED
        }
        if (challenge.attempts >= MAX_ATTEMPTS) {
            clear()
            return OtpResult.LOCKED
        }

        val expected = challenge.hash
        val actual = hash(code.trim(), saltBase64)
        if (!MessageDigest.isEqual(expected.toByteArray(), actual.toByteArray())) {
            save(challenge.copy(attempts = challenge.attempts + 1))
            return if (challenge.attempts + 1 >= MAX_ATTEMPTS) OtpResult.LOCKED else OtpResult.WRONG
        }

        clear()
        return OtpResult.OK
    }

    fun cooldownRemainingMs(): Long {
        val last = load()?.issuedAt ?: return 0
        return (last + RESEND_COOLDOWN_MS - clock()).coerceAtLeast(0)
    }

    fun clear() {
        runCatching { Files.deleteIfExists(path) }
    }

    private fun hash(code: String, saltBase64: String): String {
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(saltBase64.toByteArray(), "HmacSHA256"))
        return mac.doFinal(code.toByteArray()).joinToString("") { "%02x".format(it) }
    }

    private fun load(): OtpChallenge? {
        if (!Files.exists(path)) return null
        return runCatching { json.decodeFromString<OtpChallenge>(Files.readString(path)) }.getOrNull()
    }

    private fun save(challenge: OtpChallenge) {
        Files.createDirectories(path.parent)
        Files.writeString(path, json.encodeToString(challenge))
        EncryptedFile.restrict(path)
    }
}
