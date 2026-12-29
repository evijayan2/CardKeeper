package com.impactflowlabs.cardkeeper.util

import java.io.InputStream
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * Centralized PBKDF2-HMAC-SHA256 key derivation and AES-256-GCM parameter hygiene
 * shared across fallback recovery, `.zip` v1 backups, and `.kards` v2 backups.
 */
object PasswordKdf {
    const val ALGORITHM_ID: String = "PBKDF2-HMAC-SHA256"
    const val JCA_ALGORITHM: String = "PBKDF2WithHmacSHA256"
    const val CIPHER_ID: String = "AES-256-GCM"
    const val CIPHER_TRANSFORMATION: String = "AES/GCM/NoPadding"

    /** OWASP recommended PBKDF2-HMAC-SHA256 iteration count for all new writes. */
    const val DEFAULT_ITERATIONS: Int = 600_000

    /** Minimum allowed iterations when reading envelopes/archives (preserves legacy & test vectors). */
    const val MIN_ALLOWED_ITERATIONS: Int = 1_000

    /** Upper bound preventing CPU exhaustion from tampered envelope/archive headers. */
    const val MAX_ALLOWED_ITERATIONS: Int = 2_000_000

    const val KEY_LENGTH_BITS: Int = 256
    const val SALT_LENGTH_BYTES: Int = 16
    const val IV_LENGTH_BYTES: Int = 12
    const val GCM_TAG_LENGTH_BITS: Int = 128

    private val secureRandom = SecureRandom()

    fun generateSalt(): ByteArray = ByteArray(SALT_LENGTH_BYTES).also(secureRandom::nextBytes)

    fun generateIv(): ByteArray = ByteArray(IV_LENGTH_BYTES).also(secureRandom::nextBytes)

    fun validateIterations(iterations: Int) {
        require(iterations in MIN_ALLOWED_ITERATIONS..MAX_ALLOWED_ITERATIONS) {
            "PBKDF2 iterations must be between $MIN_ALLOWED_ITERATIONS and $MAX_ALLOWED_ITERATIONS."
        }
    }

    fun validateSaltAndIv(salt: ByteArray, iv: ByteArray) {
        require(salt.size == SALT_LENGTH_BYTES) {
            "Salt must be exactly $SALT_LENGTH_BYTES bytes."
        }
        require(iv.size == IV_LENGTH_BYTES) {
            "IV must be exactly $IV_LENGTH_BYTES bytes."
        }
    }

    /**
     * Derives a 256-bit AES key from [password] and [salt] as a raw byte array.
     * Callers must zero the returned array in a `finally` block as soon as the
     * cipher operation completes.
     */
    fun deriveAesKeyBytes(
        password: String,
        salt: ByteArray,
        iterations: Int = DEFAULT_ITERATIONS
    ): ByteArray {
        require(password.isNotEmpty()) { "Password must not be empty." }
        require(salt.size == SALT_LENGTH_BYTES) { "Salt must be exactly $SALT_LENGTH_BYTES bytes." }
        validateIterations(iterations)

        val chars = password.toCharArray()
        val spec = PBEKeySpec(chars, salt, iterations, KEY_LENGTH_BITS)
        return try {
            val factory = SecretKeyFactory.getInstance(JCA_ALGORITHM)
            factory.generateSecret(spec).encoded
        } finally {
            chars.fill('\u0000')
            spec.clearPassword()
        }
    }

    /**
     * Derives a 256-bit AES key from [password] and [salt], clearing the temporary
     * character array, [PBEKeySpec], and raw encoded key buffer before returning.
     */
    fun deriveAesKey(
        password: String,
        salt: ByteArray,
        iterations: Int = DEFAULT_ITERATIONS
    ): SecretKeySpec {
        val rawKey = deriveAesKeyBytes(password, salt, iterations)
        return try {
            SecretKeySpec(rawKey, "AES")
        } finally {
            rawKey.fill(0)
        }
    }

    /**
     * Reads exactly [buffer].size bytes from [input] across potentially short-returning streams
     * (such as Android SAF `ContentResolver` streams). Returns `false` if EOF is reached early.
     */
    fun readFully(input: InputStream, buffer: ByteArray): Boolean {
        var offset = 0
        while (offset < buffer.size) {
            val read = input.read(buffer, offset, buffer.size - offset)
            if (read < 0) return false
            offset += read
        }
        return true
    }
}
