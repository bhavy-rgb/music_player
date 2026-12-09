package app.scorp.security

import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardOpenOption
import java.nio.file.attribute.PosixFilePermission
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * Encrypts provider credentials at rest with AES-256-GCM.
 *
 * The key lives beside the data in a file only the current user can read. That
 * stops another account on the machine and stops the file being copied to a
 * different machine and decrypted. It does not stop malware already running as
 * this user, which is a limit worth stating plainly instead of implying more.
 */
class TokenVault(
    private val keyFile: Path,
    private val dataFile: Path,
    private val random: SecureRandom = SecureRandom(),
) {

    fun save(values: Map<String, String>) {
        val payload = values.entries
            .filter { it.key.isNotBlank() }
            .joinToString("\n") { "${it.key}=${it.value}" }
        val encrypted = encrypt(payload.toByteArray(Charsets.UTF_8))
        Files.createDirectories(dataFile.parent)
        Files.write(dataFile, encrypted, StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING)
        restrict(dataFile)
    }

    fun load(): Map<String, String> {
        if (!Files.exists(dataFile)) return emptyMap()
        return runCatching {
            val decrypted = decrypt(Files.readAllBytes(dataFile))
            decrypted.toString(Charsets.UTF_8)
                .lineSequence()
                .filter { it.contains('=') }
                .associate { line ->
                    val index = line.indexOf('=')
                    line.substring(0, index) to line.substring(index + 1)
                }
        }.getOrDefault(emptyMap())
    }

    fun clear() {
        runCatching { Files.deleteIfExists(dataFile) }
    }

    private fun encrypt(plain: ByteArray): ByteArray {
        val iv = ByteArray(IV_LENGTH).also(random::nextBytes)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key(), GCMParameterSpec(TAG_BITS, iv))
        return iv + cipher.doFinal(plain)
    }

    private fun decrypt(payload: ByteArray): ByteArray {
        require(payload.size > IV_LENGTH) { "vault file is truncated" }
        val iv = payload.copyOfRange(0, IV_LENGTH)
        val body = payload.copyOfRange(IV_LENGTH, payload.size)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(TAG_BITS, iv))
        return cipher.doFinal(body)
    }

    private fun key(): SecretKey {
        if (!Files.exists(keyFile)) {
            Files.createDirectories(keyFile.parent)
            val bytes = ByteArray(32).also(random::nextBytes)
            Files.write(keyFile, bytes, StandardOpenOption.CREATE_NEW)
            restrict(keyFile)
        }
        val existing = Files.readAllBytes(keyFile)
        require(existing.size == 32) { "vault key is corrupt" }
        return SecretKeySpec(existing, "AES")
    }

    private fun restrict(path: Path) {
        try {
            Files.setPosixFilePermissions(
                path,
                setOf(PosixFilePermission.OWNER_READ, PosixFilePermission.OWNER_WRITE),
            )
        } catch (_: UnsupportedOperationException) {
            // Windows: inherited profile ACL.
        }
    }

    companion object {
        private const val IV_LENGTH = 12
        private const val TAG_BITS = 128
    }
}
