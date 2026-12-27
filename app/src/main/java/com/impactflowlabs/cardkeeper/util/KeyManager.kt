package com.impactflowlabs.cardkeeper.util

import android.content.Context
import android.os.SystemClock
import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.security.SecureRandom
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.spec.GCMParameterSpec

object KeyManager {

    private const val PREF_FILE_NAME = "secure_prefs"
    private const val KEY_ENCRYPTED_PASSPHRASE = "encrypted_db_passphrase"
    private const val KEY_IV = "iv_db_passphrase"
    private const val KEYSTORE_PROVIDER = "AndroidKeyStore"
    private const val KEY_ALIAS = "cardkeeper_master_key"
    private const val KEY_VMK_PASSWORD_WRAPPED = "vmk_password_wrapped"
    private const val KEY_VMK_PASSWORD_SALT = "vmk_password_salt"
    private const val KEY_VMK_PASSWORD_IV = "vmk_password_iv"
    private const val KEY_VMK_PASSWORD_ITERATIONS = "vmk_password_iterations"
    private const val KEY_RECOVERY_FAILED_ATTEMPTS = "recovery_failed_attempts"
    private const val KEY_RECOVERY_COOLDOWN_UNTIL = "recovery_cooldown_until"
    private const val KEY_RECOVERY_COOLDOWN_UNTIL_ELAPSED = "recovery_cooldown_until_elapsed"
    private const val MAX_LOCKOUT_WINDOW_MS = RecoveryLockoutState.BASE_COOLDOWN_MS * 16L

    @Volatile
    private var cachedPassphrase: ByteArray? = null

    /** Returns `true` when the vault DB key is currently unlocked in memory. */
    fun isUnlocked(): Boolean = synchronized(this) {
        cachedPassphrase != null
    }

    /**
     * Returns a defensive copy of the unlocked DB passphrase, or `null` when locked.
     * Callers should zero the returned array in a `finally` block once finished.
     */
    fun getPassphraseCopy(): ByteArray? = synchronized(this) {
        cachedPassphrase?.copyOf()
    }

    fun lock() {
        synchronized(this) {
            val existing = cachedPassphrase
            cachedPassphrase = null
            existing?.fill(0)
        }
    }

    /**
     * Test-only hook: installs [passphrase] in memory without touching Keystore or
     * preferences. Used by instrumentation tests to bypass authentication.
     */
    internal fun setTestPassphrase(passphrase: String) {
        synchronized(this) {
            cachedPassphrase?.fill(0)
            cachedPassphrase = passphrase.toByteArray()
        }
    }

    /**
     * Derives a domain-separated 256-bit key from the unlocked VMK using
     * HMAC-SHA256 (see [com.impactflowlabs.cardkeeper.billing.EntitlementCrypto]).
     * Returns `null` when the vault is locked. Callers must zero the returned array.
     */
    fun deriveKey(domain: String): ByteArray? = synchronized(this) {
        val vmk = cachedPassphrase?.copyOf() ?: return null
        try {
            com.impactflowlabs.cardkeeper.billing.EntitlementCrypto.deriveKey(vmk, domain)
        } finally {
            vmk.fill(0)
        }
    }

    fun isKeyCreated(context: Context): Boolean {
        val prefs = context.getSharedPreferences("app_meta", Context.MODE_PRIVATE)
        return prefs.getBoolean("security_setup_complete", false)
    }

    fun hasFallbackPassword(context: Context): Boolean {
        val prefs = context.getSharedPreferences(PREF_FILE_NAME, Context.MODE_PRIVATE)
        return !prefs.getString(KEY_VMK_PASSWORD_WRAPPED, null).isNullOrBlank() &&
            !prefs.getString(KEY_VMK_PASSWORD_SALT, null).isNullOrBlank() &&
            !prefs.getString(KEY_VMK_PASSWORD_IV, null).isNullOrBlank()
    }

    /**
     * Background-safe wrapper for [setupOrUpdateFallbackPassword] so PBKDF2 derivation
     * never blocks the main thread.
     */
    suspend fun setupOrUpdateFallbackPasswordAsync(
        context: Context,
        password: String
    ): FallbackPasswordPolicy.ValidationResult = withContext(Dispatchers.Default) {
        setupOrUpdateFallbackPassword(context.applicationContext, password)
    }

    /**
     * Wraps the existing 32-byte VMK using the user's Fallback Master Password.
     * Requires the vault to be unlocked (`cachedPassphrase != null`). Zero DB re-encryption needed.
     * Call off the main thread (prefer [setupOrUpdateFallbackPasswordAsync]).
     */
    fun setupOrUpdateFallbackPassword(context: Context, password: String): FallbackPasswordPolicy.ValidationResult {
        val validation = FallbackPasswordPolicy.validate(password)
        if (!validation.isValid) return validation

        val vmkCopy = synchronized(this) {
            cachedPassphrase?.copyOf() ?: return FallbackPasswordPolicy.ValidationResult(
                false,
                "Unlock your vault before updating the fallback password."
            )
        }
        val envelope = try {
            FallbackRecoveryCodec.wrapVmk(vmkCopy, password)
        } finally {
            vmkCopy.fill(0)
        }
        context.getSharedPreferences(PREF_FILE_NAME, Context.MODE_PRIVATE).edit()
            .putString(KEY_VMK_PASSWORD_WRAPPED, envelope.wrappedBase64)
            .putString(KEY_VMK_PASSWORD_SALT, envelope.saltBase64)
            .putString(KEY_VMK_PASSWORD_IV, envelope.ivBase64)
            .putInt(KEY_VMK_PASSWORD_ITERATIONS, envelope.iterations)
            .putInt(KEY_RECOVERY_FAILED_ATTEMPTS, 0)
            .putLong(KEY_RECOVERY_COOLDOWN_UNTIL, 0L)
            .putLong(KEY_RECOVERY_COOLDOWN_UNTIL_ELAPSED, 0L)
            .commit()
        return FallbackPasswordPolicy.ValidationResult(true)
    }

    /**
     * Returns current progressive lockout status for fallback password recovery attempts.
     */
    fun getRecoveryLockoutState(context: Context): RecoveryLockoutState {
        val prefs = context.getSharedPreferences(PREF_FILE_NAME, Context.MODE_PRIVATE)
        return RecoveryLockoutState(
            failedAttempts = prefs.getInt(KEY_RECOVERY_FAILED_ATTEMPTS, 0),
            cooldownUntilEpochMs = prefs.getLong(KEY_RECOVERY_COOLDOWN_UNTIL, 0L)
        )
    }

    /**
     * Returns remaining cooldown combining wall-clock and monotonic elapsed-realtime deadlines
     * so rolling the device clock backward cannot bypass lockout during the same boot session.
     */
    fun getRemainingRecoveryCooldownMs(
        context: Context,
        nowEpochMs: Long = System.currentTimeMillis(),
        nowElapsedMs: Long = SystemClock.elapsedRealtime()
    ): Long {
        val prefs = context.getSharedPreferences(PREF_FILE_NAME, Context.MODE_PRIVATE)
        val wallRemaining = (prefs.getLong(KEY_RECOVERY_COOLDOWN_UNTIL, 0L) - nowEpochMs).coerceAtLeast(0L)
        val elapsedDeadline = prefs.getLong(KEY_RECOVERY_COOLDOWN_UNTIL_ELAPSED, 0L)
        val monotonicRemaining = if (elapsedDeadline > 0L && elapsedDeadline >= nowElapsedMs) {
            val delta = elapsedDeadline - nowElapsedMs
            if (delta <= MAX_LOCKOUT_WINDOW_MS) delta else 0L
        } else {
            0L
        }
        return maxOf(wallRemaining, monotonicRemaining)
    }

    /**
     * Background-safe wrapper for [recoverAndRewrapKeystore] so PBKDF2 derivation
     * never blocks the main thread.
     */
    suspend fun recoverAndRewrapKeystoreAsync(
        context: Context,
        password: String
    ): Result<ByteArray> = withContext(Dispatchers.Default) {
        recoverAndRewrapKeystore(context.applicationContext, password)
    }

    /**
     * Unwraps `vmk_password_wrapped` on Keystore invalidation, regenerates `cardkeeper_master_key`,
     * re-wraps `encrypted_db_passphrase`, and unlocks the vault immediately.
     * Call off the main thread (prefer [recoverAndRewrapKeystoreAsync]).
     */
    fun recoverAndRewrapKeystore(
        context: Context,
        password: String,
        nowEpochMs: Long = System.currentTimeMillis(),
        nowElapsedMs: Long = SystemClock.elapsedRealtime()
    ): Result<ByteArray> = synchronized(this) {
        val prefs = context.getSharedPreferences(PREF_FILE_NAME, Context.MODE_PRIVATE)
        val lockout = getRecoveryLockoutState(context)
        val remainingMs = getRemainingRecoveryCooldownMs(context, nowEpochMs, nowElapsedMs)
        if (remainingMs > 0L) {
            val seconds = (remainingMs / 1000L) + 1L
            return Result.failure(IllegalStateException("Too many attempts. Try again in ${seconds}s."))
        }

        val wrapped = prefs.getString(KEY_VMK_PASSWORD_WRAPPED, null)
        val salt = prefs.getString(KEY_VMK_PASSWORD_SALT, null)
        val iv = prefs.getString(KEY_VMK_PASSWORD_IV, null)
        val iterations = prefs.getInt(KEY_VMK_PASSWORD_ITERATIONS, FallbackRecoveryCodec.DEFAULT_PBKDF2_ITERATIONS)
        if (wrapped.isNullOrBlank() || salt.isNullOrBlank() || iv.isNullOrBlank()) {
            return Result.failure(IllegalStateException("Fallback password is not configured."))
        }
        if (password.isEmpty()) {
            return Result.failure(IllegalArgumentException("Enter your fallback master password."))
        }

        return try {
            val vmk = FallbackRecoveryCodec.unwrapVmk(
                WrappedVmkEnvelope(wrapped, salt, iv, iterations),
                password
            )
            // Regenerate invalidated Android Keystore master key and re-wrap the same VMK.
            val keyStore = java.security.KeyStore.getInstance(KEYSTORE_PROVIDER).apply { load(null) }
            if (keyStore.containsAlias(KEY_ALIAS)) {
                keyStore.deleteEntry(KEY_ALIAS)
            }
            val (reEncrypted, newIv) = encryptKey(vmk)
            prefs.edit()
                .putString(KEY_ENCRYPTED_PASSPHRASE, Base64.encodeToString(reEncrypted, Base64.DEFAULT))
                .putString(KEY_IV, Base64.encodeToString(newIv, Base64.DEFAULT))
                .putInt(KEY_RECOVERY_FAILED_ATTEMPTS, 0)
                .putLong(KEY_RECOVERY_COOLDOWN_UNTIL, 0L)
                .putLong(KEY_RECOVERY_COOLDOWN_UNTIL_ELAPSED, 0L)
                .commit()
            cachedPassphrase = vmk
            Result.success(vmk)
        } catch (e: Exception) {
            val updated = lockout.recordFailure(nowEpochMs)
            val updatedElapsedDeadline = if (updated.cooldownUntilEpochMs > nowEpochMs) {
                nowElapsedMs + (updated.cooldownUntilEpochMs - nowEpochMs)
            } else {
                0L
            }
            prefs.edit()
                .putInt(KEY_RECOVERY_FAILED_ATTEMPTS, updated.failedAttempts)
                .putLong(KEY_RECOVERY_COOLDOWN_UNTIL, updated.cooldownUntilEpochMs)
                .putLong(KEY_RECOVERY_COOLDOWN_UNTIL_ELAPSED, updatedElapsedDeadline)
                .commit()
            val message = when (e) {
                is AEADBadTagException -> "Incorrect fallback password."
                is IllegalArgumentException -> "Recovery data is invalid or corrupted."
                else -> "Could not recover vault. Please try again."
            }
            Result.failure(IllegalStateException(message))
        }
    }

    /**
     * Retrieves the database passphrase. MUST be called only after successful User Authentication
     * (Biometric/PIN) because the Keystore key requires it.
     */
    fun getOrCreatePassphrase(context: Context): ByteArray {
        synchronized(this) {
            cachedPassphrase?.let {
                return it
            }

            val prefs = context.getSharedPreferences(PREF_FILE_NAME, Context.MODE_PRIVATE)
            val encryptedKeyBase64 = prefs.getString(KEY_ENCRYPTED_PASSPHRASE, null)
            val ivBase64 = prefs.getString(KEY_IV, null)

            if (encryptedKeyBase64 != null && ivBase64 != null) {
                // Decrypt existing key
                val encryptedKey = Base64.decode(encryptedKeyBase64, Base64.DEFAULT)
                val iv = Base64.decode(ivBase64, Base64.DEFAULT)
                val key = decryptKey(encryptedKey, iv)
                cachedPassphrase = key
                return key
            } else {
                // Generate and encrypt new key
                val random = SecureRandom()
                val keyBytes = ByteArray(32) // 256-bit DB key
                random.nextBytes(keyBytes)

                val (encryptedBytes, iv) = encryptKey(keyBytes)

                prefs.edit()
                        .putString(
                                KEY_ENCRYPTED_PASSPHRASE,
                                Base64.encodeToString(encryptedBytes, Base64.DEFAULT)
                        )
                        .putString(KEY_IV, Base64.encodeToString(iv, Base64.DEFAULT))
                        .apply()

                context.getSharedPreferences("app_meta", Context.MODE_PRIVATE)
                        .edit()
                        .putBoolean("security_setup_complete", true)
                        .apply()

                cachedPassphrase = keyBytes
                return keyBytes
            }
        }
    }

    private fun getMasterKey(): java.security.Key {
        val keyStore = java.security.KeyStore.getInstance(KEYSTORE_PROVIDER)
        keyStore.load(null)

        if (!keyStore.containsAlias(KEY_ALIAS)) {
            val keyGenerator =
                    KeyGenerator.getInstance(
                            android.security.keystore.KeyProperties.KEY_ALGORITHM_AES,
                            KEYSTORE_PROVIDER
                    )
            val keyGenParameterSpec =
                    android.security.keystore.KeyGenParameterSpec.Builder(
                                    KEY_ALIAS,
                                    android.security.keystore.KeyProperties.PURPOSE_ENCRYPT or
                                            android.security.keystore.KeyProperties.PURPOSE_DECRYPT
                            )
                            .setBlockModes(android.security.keystore.KeyProperties.BLOCK_MODE_GCM)
                            .setEncryptionPaddings(
                                    android.security.keystore.KeyProperties.ENCRYPTION_PADDING_NONE
                            )
                            .setUserAuthenticationRequired(true)
                            .apply {
                                if (android.os.Build.VERSION.SDK_INT >=
                                                android.os.Build.VERSION_CODES.R
                                ) {
                                    setUserAuthenticationParameters(
                                            30,
                                            android.security.keystore.KeyProperties
                                                    .AUTH_BIOMETRIC_STRONG or
                                                    android.security.keystore.KeyProperties
                                                            .AUTH_DEVICE_CREDENTIAL
                                    )
                                } else {
                                    @Suppress("DEPRECATION")
                                    setUserAuthenticationValidityDurationSeconds(30)
                                }
                            }
                            .setKeySize(256)
                            .build()

            keyGenerator.init(keyGenParameterSpec)
            keyGenerator.generateKey()
        }
        return keyStore.getKey(KEY_ALIAS, null)
    }

    private fun encryptKey(data: ByteArray): Pair<ByteArray, ByteArray> {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, getMasterKey())
        val iv = cipher.iv
        val encryptedData = cipher.doFinal(data)
        return Pair(encryptedData, iv)
    }

    private fun decryptKey(encryptedData: ByteArray, iv: ByteArray): ByteArray {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        val spec = GCMParameterSpec(128, iv)
        cipher.init(Cipher.DECRYPT_MODE, getMasterKey(), spec)
        return cipher.doFinal(encryptedData)
    }
}
