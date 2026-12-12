package app.scorp.security

import java.nio.file.Files
import app.scorp.spotify.Pkce
import java.util.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class InputValidationTest {

    @Test
    fun `control characters are removed and length is capped`() {
        val cleaned = InputValidation.text("Hello\u0000\u0007 World\n\n", max = 50)
        assertEquals("Hello World", cleaned)
        assertEquals(5, InputValidation.text("abcdefghij", max = 5).length)
    }

    @Test
    fun `only https urls survive`() {
        assertNull(InputValidation.httpsUrl("http://open.spotify.com/playlist/x"))
        assertNull(InputValidation.httpsUrl("javascript:alert(1)"))
        assertNull(InputValidation.httpsUrl("https://user:pass@example.com/x"))
        assertTrue(InputValidation.httpsUrl("https://example.com/x") != null)
    }

    @Test
    fun `file names with separators are rejected`() {
        assertNull(InputValidation.safeFileName("../../etc/passwd"))
        assertNull(InputValidation.safeFileName("a/b.txt"))
        assertEquals("plain.txt", InputValidation.safeFileName("plain.txt"))
    }

    @Test
    fun `spotify links parse in all three shapes`() {
        assertEquals("37i9dQZF1DXcBWIGoYBM5M", SpotifyLinkParser.playlistId(
            "https://open.spotify.com/playlist/37i9dQZF1DXcBWIGoYBM5M?si=abc"))
        assertEquals("37i9dQZF1DXcBWIGoYBM5M", SpotifyLinkParser.playlistId("spotify:playlist:37i9dQZF1DXcBWIGoYBM5M"))
        assertNull(SpotifyLinkParser.playlistId("https://example.com/playlist/37i9dQZF1DXcBWIGoYBM5M"))
        assertNull(SpotifyLinkParser.playlistId("https://open.spotify.com/track/abc"))
    }

    @Test
    fun `international paths and query strings parse`() {
        assertEquals(
            "37i9dQZF1DXcBWIGoYBM5M",
            SpotifyLinkParser.playlistId("https://open.spotify.com/intl-de/playlist/37i9dQZF1DXcBWIGoYBM5M?si=abc&pt=x"),
        )
    }

    @Test
    fun `share links are recognised but carry no id`() {
        assertEquals("https://spotify.link/abc123", SpotifyLinkParser.shortLink("https://spotify.link/abc123"))
        assertEquals("https://spoti.fi/abc", SpotifyLinkParser.shortLink("https://spoti.fi/abc"))
        assertNull(SpotifyLinkParser.playlistId("https://spotify.link/abc123"))
        assertNull(SpotifyLinkParser.shortLink("https://open.spotify.com/playlist/37i9dQZF1DXcBWIGoYBM5M"))
        assertNull(SpotifyLinkParser.shortLink("http://spotify.link/abc123"))
        assertNull(SpotifyLinkParser.shortLink("javascript:alert(1)"))
    }
}

class PkceTest {

    @Test
    fun `challenge matches the RFC 7636 vector`() {
        assertEquals(
            "E9Melhoa2OwvFrEMTJguCHaoeK1t8URWbuGJSstw-cM",
            Pkce.challengeFor("dBjftJeZ4CVP-mB92K27uhbUJU1p1r_wW1gFWFOEjXk"),
        )
    }

    @Test
    fun `verifier length is inside the spec range`() {
        val pair = Pkce.generate(Random(7).let { SecureRandomStub(it) })
        assertTrue(pair.verifier.length in 43..128)
        assertFalse(pair.verifier.contains('='))
        assertFalse(pair.challenge.contains('='))
    }

    /** Deterministic SecureRandom so the test does not flake. */
    private class SecureRandomStub(random: Random) : java.security.SecureRandom() {
        private val source = random
        override fun nextInt(bound: Int): Int = source.nextInt(bound)
        override fun nextBytes(bytes: ByteArray) {
            val filler = ByteArray(bytes.size)
            source.nextBytes(filler)
            filler.copyInto(bytes)
        }
    }
}

class TokenVaultTest {

    private fun key(): javax.crypto.SecretKey {
        val bytes = ByteArray(32)
        java.security.SecureRandom().nextBytes(bytes)
        return javax.crypto.spec.SecretKeySpec(bytes, "AES")
    }

    @Test
    fun `round trips secrets`() {
        val dir = Files.createTempDirectory("vault-test")
        val vault = TokenVault(dir.resolve("vault.bin"), key())

        vault.save(mapOf("access" to "abc", "refresh" to "def"))
        assertEquals(mapOf("access" to "abc", "refresh" to "def"), vault.load())

        vault.clear()
        assertEquals(emptyMap(), vault.load())
    }

    @Test
    fun `tampered ciphertext is rejected`() {
        val dir = Files.createTempDirectory("vault-tamper")
        val dataFile = dir.resolve("vault.bin")
        val vault = TokenVault(dataFile, key())
        vault.save(mapOf("access" to "abc"))

        val bytes = Files.readAllBytes(dataFile)
        bytes[bytes.size - 1] = (bytes[bytes.size - 1] + 1).toByte()
        Files.write(dataFile, bytes)

        assertEquals(emptyMap(), vault.load())
    }

    @Test
    fun `another key cannot read the vault`() {
        val dir = Files.createTempDirectory("vault-key")
        val dataFile = dir.resolve("vault.bin")
        TokenVault(dataFile, key()).save(mapOf("access" to "SECRETVALUE"))
        assertEquals(emptyMap(), TokenVault(dataFile, key()).load())
    }
}

class AccountStoreTest {

    @Test
    fun `password unlocks the same master key and a wrong one does not`() {
        val dir = Files.createTempDirectory("account")
        val store = AccountStore(dir.resolve("account.json"))
        val (record, key) = store.create("a@b.com", "correct horse battery".toCharArray())

        assertEquals("a@b.com", record.email)
        assertFalse(record.passwordHash.contains("correct horse"))

        val unlocked = store.unlock("correct horse battery".toCharArray())
        assertEquals(true, unlocked != null)
        assertEquals(key.encoded.toList(), unlocked!!.encoded.toList())

        assertNull(store.unlock("wrong password here".toCharArray()))
    }

    @Test
    fun `changing the password keeps the data key`() {
        val dir = Files.createTempDirectory("account-change")
        val store = AccountStore(dir.resolve("account.json"))
        val (_, key) = store.create("a@b.com", "first password 1".toCharArray())

        store.changePassword("second password 2".toCharArray(), key)
        assertNull(store.unlock("first password 1".toCharArray()))
        assertEquals(key.encoded.toList(), store.unlock("second password 2".toCharArray())!!.encoded.toList())
    }

    @Test
    fun `reset issues a fresh key`() {
        val dir = Files.createTempDirectory("account-reset")
        val store = AccountStore(dir.resolve("account.json"))
        val (_, oldKey) = store.create("a@b.com", "first password 1".toCharArray())

        val newKey = store.replaceAfterReset("third password 3".toCharArray())
        assertEquals(false, newKey.encoded.contentEquals(oldKey.encoded))
        assertNull(store.unlock("first password 1".toCharArray()))
        assertEquals(newKey.encoded.toList(), store.unlock("third password 3".toCharArray())!!.encoded.toList())
    }
}

class OtpServiceTest {

    private var now = 1_000_000L

    private fun service(dir: java.nio.file.Path) = OtpService(dir.resolve("otp.json"), clock = { now })

    @Test
    fun `code verifies once and then is gone`() {
        val otp = service(Files.createTempDirectory("otp"))
        val salt = "c2FsdA=="
        val code = otp.issue(salt)!!

        assertEquals(OtpResult.OK, otp.verify(code, salt))
        assertEquals(OtpResult.NONE, otp.verify(code, salt))
    }

    @Test
    fun `code expires`() {
        val otp = service(Files.createTempDirectory("otp-exp"))
        val salt = "c2FsdA=="
        val code = otp.issue(salt)!!
        now += OtpService.TTL_MS + 1
        assertEquals(OtpResult.EXPIRED, otp.verify(code, salt))
    }

    @Test
    fun `five wrong tries lock the code`() {
        val otp = service(Files.createTempDirectory("otp-lock"))
        val salt = "c2FsdA=="
        val code = otp.issue(salt)!!
        val wrong = if (code == "000000") "111111" else "000000"

        repeat(4) { assertEquals(OtpResult.WRONG, otp.verify(wrong, salt)) }
        assertEquals(OtpResult.LOCKED, otp.verify(wrong, salt))
    }

    @Test
    fun `sends are rate limited`() {
        val otp = service(Files.createTempDirectory("otp-rate"))
        val salt = "c2FsdA=="
        repeat(OtpService.MAX_SENDS_PER_HOUR) { assertEquals(true, otp.issue(salt) != null) }
        assertNull(otp.issue(salt))
    }
}

class EncryptedFileTest {

    private fun key(): javax.crypto.SecretKey {
        val bytes = ByteArray(32)
        java.security.SecureRandom().nextBytes(bytes)
        return javax.crypto.spec.SecretKeySpec(bytes, "AES")
    }

    @Test
    fun `round trips and does not leak plaintext`() {
        val dir = Files.createTempDirectory("enc")
        val file = dir.resolve("library.enc")
        val k = key()
        EncryptedFile.write(file, "SECRET LIBRARY".toByteArray(), k)

        assertEquals("SECRET LIBRARY", EncryptedFile.read(file, k)!!.toString(Charsets.UTF_8))
        assertFalse(Files.readAllBytes(file).toString(Charsets.ISO_8859_1).contains("SECRET"))
        assertTrue(EncryptedFile.isEncrypted(file))
    }

    @Test
    fun `wrong key returns null rather than garbage`() {
        val dir = Files.createTempDirectory("enc-wrong")
        val file = dir.resolve("library.enc")
        EncryptedFile.write(file, "x".toByteArray(), key())
        assertNull(EncryptedFile.read(file, key()))
    }
}

class SafePathsTest {

    @Test
    fun `paths outside the root are rejected`() {
        val root = java.nio.file.Path.of("/music")
        assertTrue(SafePaths.within(root, java.nio.file.Path.of("/music/album/song.flac")))
        assertFalse(SafePaths.within(root, java.nio.file.Path.of("/music/../etc/passwd")))
    }

    @Test
    fun `oversized files are refused before reading`() {
        val file = Files.createTempFile("cap", ".txt")
        Files.writeString(file, "x".repeat(64))
        val error = runCatching { SafePaths.readTextCapped(file, 16) }.exceptionOrNull()
        assertTrue(error is IllegalArgumentException)
    }
}
