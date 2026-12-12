package app.scorp.security

import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.nio.file.StandardOpenOption
import java.nio.file.attribute.PosixFilePermission
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * AES-256-GCM blobs on disk, with a magic header so a plaintext file from an
 * older install can still be recognised and migrated.
 *
 * Layout: "SCORP1" | 12-byte IV | ciphertext + 16-byte tag.
 */
object EncryptedFile {

    private val MAGIC = "SCORP1".toByteArray(Charsets.US_ASCII)
    private const val IV_LENGTH = 12
    private const val TAG_BITS = 128

    fun isEncrypted(path: Path): Boolean {
        if (!Files.exists(path)) return false
        if (Files.size(path) < MAGIC.size + IV_LENGTH) return false
        val head = ByteArray(MAGIC.size)
        Files.newInputStream(path).use { it.readNBytes(head, 0, MAGIC.size) }
        return head.contentEquals(MAGIC)
    }

    fun write(path: Path, plain: ByteArray, key: SecretKey) {
        val iv = ByteArray(IV_LENGTH).also { SecureRandom().nextBytes(it) }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(TAG_BITS, iv))
        val body = cipher.doFinal(plain)

        val out = MAGIC + iv + body
        Files.createDirectories(path.parent)
        val temp = path.resolveSibling("${path.fileName}.tmp")
        Files.write(temp, out, StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING)
        restrict(temp)
        try {
            Files.move(temp, path, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
        } catch (_: Exception) {
            Files.move(temp, path, StandardCopyOption.REPLACE_EXISTING)
        }
    }

    /** Returns null when the file is missing, corrupt, or encrypted with another key. */
    fun read(path: Path, key: SecretKey): ByteArray? {
        if (!Files.exists(path) || !isEncrypted(path)) return null
        return runCatching {
            val all = Files.readAllBytes(path)
            val iv = all.copyOfRange(MAGIC.size, MAGIC.size + IV_LENGTH)
            val body = all.copyOfRange(MAGIC.size + IV_LENGTH, all.size)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(TAG_BITS, iv))
            cipher.doFinal(body)
        }.getOrNull()
    }

    fun restrict(path: Path) {
        try {
            Files.setPosixFilePermissions(
                path,
                setOf(PosixFilePermission.OWNER_READ, PosixFilePermission.OWNER_WRITE),
            )
        } catch (_: UnsupportedOperationException) {
            // Windows inherits the user profile ACL.
        }
    }
}
