package com.impactflowlabs.cardkeeper.util

import java.security.SecureRandom
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * Password complexity contract for the mandatory App Fallback Master Password.
 */
object FallbackPasswordPolicy {
    const val MIN_LENGTH: Int = 8
    const val ZERO_SERVER_WARNING: String =
        "Kards has no servers or cloud accounts. If you forget this fallback password and lose device keystore access, your encrypted vault cannot be recovered."

    data class ValidationResult(val isValid: Boolean, val errorMessage: String? = null)

    fun validate(password: String): ValidationResult = when {
        password.length < MIN_LENGTH ->
            ValidationResult(false, "Password must be at least $MIN_LENGTH characters.")
        password.none { it.isLetter() } ->
            ValidationResult(false, "Password must include at least one letter.")
        password.none { it.isDigit() } ->
            ValidationResult(false, "Password must include at least one number.")
        password.none { !it.isLetterOrDigit() && !it.isWhitespace() } ->
            ValidationResult(false, "Password must include at least one special character.")
        else -> ValidationResult(true)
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
 * Wraps and unwraps the 32-byte VMK using PBKDF2-HMAC-SHA256 (>= 310,000 iterations)
 * + random 16-byte salt + AES-256-GCM.
 */
object FallbackRecoveryCodec {
    const val DEFAULT_PBKDF2_ITERATIONS: Int = 310_000
    private val random = SecureRandom()

    fun wrapVmk(
        vmk: ByteArray,
        password: String,
        iterations: Int = DEFAULT_PBKDF2_ITERATIONS
    ): WrappedVmkEnvelope {
        require(vmk.size == 32) { "VMK must be exactly 32 bytes (256-bit)." }
        require(iterations >= 1_000) { "PBKDF2 iterations too low." }

        val salt = ByteArray(16).also(random::nextBytes)
        val iv = ByteArray(12).also(random::nextBytes)
        val kek = deriveKek(password, salt, iterations)

        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, kek, GCMParameterSpec(128, iv))
        val wrapped = cipher.doFinal(vmk)

        return WrappedVmkEnvelope(
            wrappedBase64 = Base64.getEncoder().encodeToString(wrapped),
            saltBase64 = Base64.getEncoder().encodeToString(salt),
            ivBase64 = Base64.getEncoder().encodeToString(iv),
            iterations = iterations
        )
    }

    fun unwrapVmk(envelope: WrappedVmkEnvelope, password: String): ByteArray {
        val salt = Base64.getDecoder().decode(envelope.saltBase64)
        val iv = Base64.getDecoder().decode(envelope.ivBase64)
        val wrapped = Base64.getDecoder().decode(envelope.wrappedBase64)
        val kek = deriveKek(password, salt, envelope.iterations)

        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, kek, GCMParameterSpec(128, iv))
        return cipher.doFinal(wrapped)
    }

    private fun deriveKek(password: String, salt: ByteArray, iterations: Int): SecretKeySpec {
        val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        val spec = PBEKeySpec(password.toCharArray(), salt, iterations, 256)
        return SecretKeySpec(factory.generateSecret(spec).encoded, "AES")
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
