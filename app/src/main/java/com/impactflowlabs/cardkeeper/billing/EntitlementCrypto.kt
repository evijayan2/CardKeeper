package com.impactflowlabs.cardkeeper.billing

import java.security.SecureRandom
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.Mac
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * Pure-JVM crypto helpers for the encrypted Pro entitlement cache (KARDS-303).
 *
 * The cache key is derived from the 32-byte vault master key (VMK) with
 * HMAC-SHA256 and a fixed domain label, so the raw DB passphrase is never used
 * directly as an encryption key. The sealed blob is `Base64(iv || ciphertext)`.
 */
object EntitlementCrypto {

    /** Domain label for the Kards Pro entitlement cache key. */
    const val CACHE_DOMAIN: String = "kards_pro_entitlement_cache_v1"

    private const val HMAC_ALGORITHM = "HmacSHA256"
    private const val CIPHER_TRANSFORMATION = "AES/GCM/NoPadding"
    private const val GCM_TAG_BITS = 128
    private const val GCM_IV_BYTES = 12
    private const val GCM_TAG_BYTES = GCM_TAG_BITS / 8
    private const val AES_KEY_BYTES = 32

    // SecureRandom is thread-safe; reuse one instance instead of allocating per seal().
    private val secureRandom = SecureRandom()

    /**
     * Derives a 256-bit cache key from [vmk]: `HMAC-SHA256(key = vmk, data = domain)`.
     * Deterministic for the same VMK and domain; different domains give unrelated keys.
     */
    fun deriveKey(vmk: ByteArray, domain: String = CACHE_DOMAIN): ByteArray {
        require(vmk.isNotEmpty()) { "VMK must not be empty" }
        val mac = Mac.getInstance(HMAC_ALGORITHM)
        mac.init(SecretKeySpec(vmk, HMAC_ALGORITHM))
        return mac.doFinal(domain.toByteArray(Charsets.UTF_8))
    }

    /**
     * Seals [plaintext] with AES-256-GCM using [key] and returns `Base64(iv || ciphertext)`,
     * or `null` when encryption fails.
     */
    fun seal(plaintext: ByteArray, key: ByteArray): String? = try {
        require(key.size == AES_KEY_BYTES) { "AES-256 key must be 32 bytes" }
        val iv = ByteArray(GCM_IV_BYTES).also { secureRandom.nextBytes(it) }
        val cipher = Cipher.getInstance(CIPHER_TRANSFORMATION)
        cipher.init(
            Cipher.ENCRYPT_MODE,
            SecretKeySpec(key, "AES"),
            GCMParameterSpec(GCM_TAG_BITS, iv)
        )
        Base64.getEncoder().encodeToString(iv + cipher.doFinal(plaintext))
    } catch (e: Exception) {
        null
    }

    /**
     * Opens a blob produced by [seal]. Returns `null` when the blob is malformed,
     * tampered with, or sealed under a different key.
     */
    fun open(sealedBase64: String, key: ByteArray): ByteArray? = try {
        require(key.size == AES_KEY_BYTES) { "AES-256 key must be 32 bytes" }
        val blob = Base64.getDecoder().decode(sealedBase64)
        if (blob.size <= GCM_IV_BYTES + GCM_TAG_BYTES) {
            null
        } else {
            val iv = blob.copyOfRange(0, GCM_IV_BYTES)
            val ciphertext = blob.copyOfRange(GCM_IV_BYTES, blob.size)
            val cipher = Cipher.getInstance(CIPHER_TRANSFORMATION)
            cipher.init(
                Cipher.DECRYPT_MODE,
                SecretKeySpec(key, "AES"),
                GCMParameterSpec(GCM_TAG_BITS, iv)
            )
            cipher.doFinal(ciphertext)
        }
    } catch (e: Exception) {
        null
    }
}
