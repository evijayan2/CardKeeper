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
 * directly as an encryption key. The sealed blob is `Base64(version || iv || ciphertext)`
 * with [CACHE_DOMAIN] bound as AES-GCM AAD by default.
 */
object EntitlementCrypto {

    /** Domain label for the Kards Pro entitlement cache key. */
    const val CACHE_DOMAIN: String = "kards_pro_entitlement_cache_v1"

    private const val ENVELOPE_VERSION: Byte = 1
    private const val VERSION_BYTES = 1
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
     * Seals [plaintext] with AES-256-GCM using [key] and returns
     * `Base64(version || iv || ciphertext)`, or `null` when encryption fails.
     * Binds [aad] (defaulting to [CACHE_DOMAIN]) to the authentication tag.
     */
    fun seal(
        plaintext: ByteArray,
        key: ByteArray,
        aad: ByteArray = CACHE_DOMAIN.toByteArray(Charsets.UTF_8)
    ): String? = try {
        require(key.size == AES_KEY_BYTES) { "AES-256 key must be 32 bytes" }
        val iv = ByteArray(GCM_IV_BYTES).also { secureRandom.nextBytes(it) }
        val cipher = Cipher.getInstance(CIPHER_TRANSFORMATION)
        cipher.init(
            Cipher.ENCRYPT_MODE,
            SecretKeySpec(key, "AES"),
            GCMParameterSpec(GCM_TAG_BITS, iv)
        )
        if (aad.isNotEmpty()) cipher.updateAAD(aad)
        val ciphertext = cipher.doFinal(plaintext)
        val envelope = ByteArray(VERSION_BYTES + iv.size + ciphertext.size)
        envelope[0] = ENVELOPE_VERSION
        iv.copyInto(envelope, destinationOffset = VERSION_BYTES)
        ciphertext.copyInto(envelope, destinationOffset = VERSION_BYTES + iv.size)
        Base64.getEncoder().encodeToString(envelope)
    } catch (e: Exception) {
        null
    }

    /**
     * Opens a blob produced by [seal]. Tries the v1 envelope (`version || iv || ciphertext` with
     * [aad]) first, and falls back to the legacy unversioned v0 format (`iv || ciphertext`, no
     * AAD) when reading with the default [CACHE_DOMAIN] AAD so existing Wave 3 beta caches keep
     * working offline. Returns `null` when malformed, tampered with, or the key/[aad] mismatches.
     */
    fun open(
        sealedBase64: String,
        key: ByteArray,
        aad: ByteArray = CACHE_DOMAIN.toByteArray(Charsets.UTF_8)
    ): ByteArray? = try {
        require(key.size == AES_KEY_BYTES) { "AES-256 key must be 32 bytes" }
        val blob = Base64.getDecoder().decode(sealedBase64)
        openV1(blob, key, aad)
            ?: if (aad.contentEquals(CACHE_DOMAIN.toByteArray(Charsets.UTF_8))) {
                openLegacyV0(blob, key)
            } else {
                null
            }
    } catch (e: Exception) {
        null
    }

    private fun openV1(blob: ByteArray, key: ByteArray, aad: ByteArray): ByteArray? {
        if (blob.size <= VERSION_BYTES + GCM_IV_BYTES + GCM_TAG_BYTES || blob[0] != ENVELOPE_VERSION) {
            return null
        }
        return try {
            decryptGcm(
                iv = blob.copyOfRange(VERSION_BYTES, VERSION_BYTES + GCM_IV_BYTES),
                ciphertext = blob.copyOfRange(VERSION_BYTES + GCM_IV_BYTES, blob.size),
                key = key,
                aad = aad
            )
        } catch (e: Exception) {
            null
        }
    }

    /** Read-only compatibility path for legacy `Base64(iv || ciphertext)` blobs without AAD. */
    private fun openLegacyV0(blob: ByteArray, key: ByteArray): ByteArray? {
        if (blob.size <= GCM_IV_BYTES + GCM_TAG_BYTES) return null
        return try {
            decryptGcm(
                iv = blob.copyOfRange(0, GCM_IV_BYTES),
                ciphertext = blob.copyOfRange(GCM_IV_BYTES, blob.size),
                key = key,
                aad = ByteArray(0)
            )
        } catch (e: Exception) {
            null
        }
    }

    private fun decryptGcm(
        iv: ByteArray,
        ciphertext: ByteArray,
        key: ByteArray,
        aad: ByteArray
    ): ByteArray {
        val cipher = Cipher.getInstance(CIPHER_TRANSFORMATION)
        cipher.init(
            Cipher.DECRYPT_MODE,
            SecretKeySpec(key, "AES"),
            GCMParameterSpec(GCM_TAG_BITS, iv)
        )
        if (aad.isNotEmpty()) cipher.updateAAD(aad)
        return cipher.doFinal(ciphertext)
    }
}
