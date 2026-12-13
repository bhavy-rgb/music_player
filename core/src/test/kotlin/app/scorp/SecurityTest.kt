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

    @Test
    fun `round trips secrets`() {
        val dir = Files.createTempDirectory("vault-test")
        val vault = TokenVault(dir.resolve("vault.key"), dir.resolve("vault.bin"))

        vault.save(mapOf("access" to "abc", "refresh" to "def"))
        assertEquals(mapOf("access" to "abc", "refresh" to "def"), vault.load())

        vault.clear()
        assertEquals(emptyMap(), vault.load())
    }

    @Test
    fun `tampered ciphertext is rejected`() {
        val dir = Files.createTempDirectory("vault-tamper")
        val dataFile = dir.resolve("vault.bin")
        val vault = TokenVault(dir.resolve("vault.key"), dataFile)
        vault.save(mapOf("access" to "abc"))

        val bytes = Files.readAllBytes(dataFile)
        bytes[bytes.size - 1] = (bytes[bytes.size - 1] + 1).toByte()
        Files.write(dataFile, bytes)

        assertEquals(emptyMap(), vault.load())
    }

    @Test
    fun `a copied vault without its key cannot be read`() {
        val first = Files.createTempDirectory("vault-a")
        val second = Files.createTempDirectory("vault-b")
        TokenVault(first.resolve("vault.key"), first.resolve("vault.bin"))
            .save(mapOf("access" to "SECRETVALUE"))

        Files.copy(first.resolve("vault.bin"), second.resolve("vault.bin"))
        assertEquals(emptyMap(), TokenVault(second.resolve("vault.key"), second.resolve("vault.bin")).load())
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
