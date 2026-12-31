package com.impactflowlabs.cardkeeper.data.backup

import com.impactflowlabs.cardkeeper.util.PasswordKdf
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

internal const val LEGACY_BACKUP_V1_ITERATIONS: Int = 65_536
internal val BACKUP_V1_HARDENED_MAGIC: ByteArray = "KARDSB1\n".encodeToByteArray()

/**
 * Encrypts a backup ZIP payload using the self-identifying hardened v1 envelope:
 * `[8B magic "KARDSB1\n"][4B BE iterations][16B salt][12B IV][AES-256-GCM ciphertext]`.
 */
internal fun encryptBackupArchiveBytes(
    plainZip: ByteArray,
    password: String,
    iterations: Int = PasswordKdf.DEFAULT_ITERATIONS
): ByteArray {
    PasswordKdf.validateIterations(iterations)
    val salt = PasswordKdf.generateSalt()
    val iv = PasswordKdf.generateIv()
    val keyBytes = PasswordKdf.deriveAesKeyBytes(password, salt, iterations)

    val ciphertext = try {
        val cipher = Cipher.getInstance(PasswordKdf.CIPHER_TRANSFORMATION)
        cipher.init(
            Cipher.ENCRYPT_MODE,
            SecretKeySpec(keyBytes, "AES"),
            GCMParameterSpec(PasswordKdf.GCM_TAG_LENGTH_BITS, iv)
        )
        cipher.doFinal(plainZip)
    } finally {
        keyBytes.fill(0)
    }

    return try {
        ByteArrayOutputStream().use { out ->
            out.write(BACKUP_V1_HARDENED_MAGIC)
            out.write(ByteBuffer.allocate(4).putInt(iterations).array())
            out.write(salt)
            out.write(iv)
            out.write(ciphertext)
            out.toByteArray()
        }
    } finally {
        salt.fill(0)
        iv.fill(0)
        ciphertext.fill(0)
    }
}

/**
 * Decrypts and fully authenticates (GCM tag checked via `doFinal`) either:
 * - Hardened v1 archives (`KARDSB1\n` prefix with explicit PBKDF2 iteration count), OR
 * - Legacy v1 archives (`[16B salt][12B IV][ciphertext]` with 65,536 PBKDF2 iterations).
 */
internal fun decryptBackupArchiveBytes(rawBytes: ByteArray, password: String): ByteArray {
    val isHardened = rawBytes.size >= BACKUP_V1_HARDENED_MAGIC.size + 4 &&
        BACKUP_V1_HARDENED_MAGIC.indices.all { rawBytes[it] == BACKUP_V1_HARDENED_MAGIC[it] }

    val (iterations, headerOffset) = if (isHardened) {
        val parsed = ByteBuffer.wrap(rawBytes, BACKUP_V1_HARDENED_MAGIC.size, 4).int
        PasswordKdf.validateIterations(parsed)
        parsed to (BACKUP_V1_HARDENED_MAGIC.size + 4)
    } else {
        LEGACY_BACKUP_V1_ITERATIONS to 0
    }

    val minSize = headerOffset + PasswordKdf.SALT_LENGTH_BYTES + PasswordKdf.IV_LENGTH_BYTES + 16
    if (rawBytes.size < minSize) throw BackupUserException(BackupUserFailure.FILE_TOO_SHORT)

    val saltEnd = headerOffset + PasswordKdf.SALT_LENGTH_BYTES
    val ivEnd = saltEnd + PasswordKdf.IV_LENGTH_BYTES
    val salt = rawBytes.copyOfRange(headerOffset, saltEnd)
    val iv = rawBytes.copyOfRange(saltEnd, ivEnd)
    val ciphertext = rawBytes.copyOfRange(ivEnd, rawBytes.size)

    val keyBytes = PasswordKdf.deriveAesKeyBytes(password, salt, iterations)
    return try {
        val cipher = Cipher.getInstance(PasswordKdf.CIPHER_TRANSFORMATION)
        cipher.init(
            Cipher.DECRYPT_MODE,
            SecretKeySpec(keyBytes, "AES"),
            GCMParameterSpec(PasswordKdf.GCM_TAG_LENGTH_BITS, iv)
        )
        cipher.doFinal(ciphertext)
    } finally {
        keyBytes.fill(0)
        salt.fill(0)
        iv.fill(0)
        ciphertext.fill(0)
    }
}
