package com.impactflowlabs.cardkeeper.util

import com.impactflowlabs.cardkeeper.security.PasswordPolicy
import com.impactflowlabs.cardkeeper.security.PasswordTier
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec

/**
 * Compatibility facade over [PasswordPolicy] for the App Fallback Master Password tier.
 */
object FallbackPasswordPolicy {
    const val MIN_LENGTH: Int = PasswordPolicy.STRICT_MIN_LENGTH
    const val ZERO_SERVER_WARNING: String = PasswordPolicy.ZERO_SERVER_WARNING

    data class ValidationResult(val isValid: Boolean, val errorMessage: String? = null)

    fun validate(password: String): ValidationResult {
        val result = PasswordPolicy.validate(password, PasswordTier.FALLBACK_MASTER)
        return ValidationResult(result.isValid, result.errorMessage)
    }
}

/**
 * Second-tier wrapped copy of the vault's existing 32-byte VMK.
 */
data class WrappedVmkEnvelope(
    val wrappedBase64: String,
    val saltBase64: String,
    val ivBase64: String,
    val iterations: Int = FallbackRecoveryCodec.DEFAULT_PBKDF2_ITERATIONS
)

/**
 * Wraps and unwraps the 32-byte VMK using centralized [PasswordKdf] (PBKDF2-HMAC-SHA256,
 * 600,000 iterations by default) + random 16-byte salt + AES-256-GCM.
 */
object FallbackRecoveryCodec {
    const val DEFAULT_PBKDF2_ITERATIONS: Int = PasswordKdf.DEFAULT_ITERATIONS

    fun wrapVmk(
        vmk: ByteArray,
        password: String,
        iterations: Int = DEFAULT_PBKDF2_ITERATIONS
    ): WrappedVmkEnvelope {
        require(vmk.size == 32) { "VMK must be exactly 32 bytes (256-bit)." }
        PasswordKdf.validateIterations(iterations)

        val salt = PasswordKdf.generateSalt()
        val iv = PasswordKdf.generateIv()
        val kek = PasswordKdf.deriveAesKey(password, salt, iterations)

        val cipher = Cipher.getInstance(PasswordKdf.CIPHER_TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, kek, GCMParameterSpec(PasswordKdf.GCM_TAG_LENGTH_BITS, iv))
        val wrapped = cipher.doFinal(vmk)

        return WrappedVmkEnvelope(
            wrappedBase64 = Base64.getEncoder().encodeToString(wrapped),
            saltBase64 = Base64.getEncoder().encodeToString(salt),
            ivBase64 = Base64.getEncoder().encodeToString(iv),
            iterations = iterations
        )
    }

    fun unwrapVmk(envelope: WrappedVmkEnvelope, password: String): ByteArray {
        require(password.isNotEmpty()) { "Fallback password must not be empty." }
        PasswordKdf.validateIterations(envelope.iterations)

        val salt = Base64.getDecoder().decode(envelope.saltBase64)
        val iv = Base64.getDecoder().decode(envelope.ivBase64)
        PasswordKdf.validateSaltAndIv(salt, iv)
        val wrapped = Base64.getDecoder().decode(envelope.wrappedBase64)
        val kek = PasswordKdf.deriveAesKey(password, salt, envelope.iterations)

        val cipher = Cipher.getInstance(PasswordKdf.CIPHER_TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, kek, GCMParameterSpec(PasswordKdf.GCM_TAG_LENGTH_BITS, iv))
        return cipher.doFinal(wrapped)
    }
}

/**
 * Progressive lockout state for failed fallback password recovery attempts
 * (5 failed attempts -> 30s cooldown, doubling on subsequent lockouts).
 */
data class RecoveryLockoutState(
    val failedAttempts: Int = 0,
    val cooldownUntilEpochMs: Long = 0L
) {
    fun remainingCooldownMs(nowEpochMs: Long): Long =
        (cooldownUntilEpochMs - nowEpochMs).coerceAtLeast(0L)

    fun isLockedOut(nowEpochMs: Long): Boolean = remainingCooldownMs(nowEpochMs) > 0L

    fun recordFailure(nowEpochMs: Long): RecoveryLockoutState {
        val nextFailures = failedAttempts + 1
        return if (nextFailures >= MAX_ATTEMPTS_BEFORE_LOCKOUT && nextFailures % MAX_ATTEMPTS_BEFORE_LOCKOUT == 0) {
            val multiplier = 1L shl ((nextFailures / MAX_ATTEMPTS_BEFORE_LOCKOUT) - 1).coerceAtMost(4)
            RecoveryLockoutState(
                failedAttempts = nextFailures,
                cooldownUntilEpochMs = nowEpochMs + (BASE_COOLDOWN_MS * multiplier)
            )
        } else {
            copy(failedAttempts = nextFailures)
        }
    }

    companion object {
        const val MAX_ATTEMPTS_BEFORE_LOCKOUT: Int = 5
        const val BASE_COOLDOWN_MS: Long = 30_000L
    }
}
