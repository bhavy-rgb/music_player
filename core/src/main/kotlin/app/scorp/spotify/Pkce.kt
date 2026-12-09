package app.scorp.spotify

import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64

data class PkcePair(val verifier: String, val challenge: String)

/**
 * RFC 7636 code verifier and challenge.
 *
 * The verifier is 64 characters from the unreserved set, giving 384 bits of
 * entropy. The challenge is SHA-256 of the verifier, base64url without
 * padding, which is the S256 method Spotify requires.
 */
object Pkce {

    private const val UNRESERVED =
        "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-._~"

    fun generate(random: SecureRandom = SecureRandom(), length: Int = 64): PkcePair {
        require(length in 43..128) { "PKCE verifier must be 43 to 128 characters" }
        val verifier = buildString(length) {
            repeat(length) { append(UNRESERVED[random.nextInt(UNRESERVED.length)]) }
        }
        return PkcePair(verifier, challengeFor(verifier))
    }

    fun challengeFor(verifier: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(verifier.toByteArray(Charsets.US_ASCII))
        return Base64.getUrlEncoder().withoutPadding().encodeToString(digest)
    }

    fun state(random: SecureRandom = SecureRandom()): String {
        val bytes = ByteArray(32).also(random::nextBytes)
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)
    }
}
