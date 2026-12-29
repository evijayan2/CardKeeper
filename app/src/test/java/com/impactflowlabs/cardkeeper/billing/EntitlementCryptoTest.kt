package com.impactflowlabs.cardkeeper.billing

import com.google.common.truth.Truth.assertThat
import com.impactflowlabs.cardkeeper.monetization.KARDS_PRO_SKU
import com.impactflowlabs.cardkeeper.util.KardsJson
import com.impactflowlabs.cardkeeper.util.KeyManager
import org.junit.jupiter.api.Test
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

class EntitlementCryptoTest {

    private val json = KardsJson

    @Test
    fun `deriveKey is deterministic for a domain and separated across domains`() {
        val vmk = ByteArray(32) { it.toByte() }
        val first = EntitlementCrypto.deriveKey(vmk, EntitlementCrypto.CACHE_DOMAIN)
        val second = EntitlementCrypto.deriveKey(vmk, EntitlementCrypto.CACHE_DOMAIN)
        val otherDomain = EntitlementCrypto.deriveKey(vmk, "other_domain_v1")
        val otherVmk = EntitlementCrypto.deriveKey(ByteArray(32) { (it + 1).toByte() }, EntitlementCrypto.CACHE_DOMAIN)

        assertThat(first).hasLength(32)
        assertThat(first).isEqualTo(second)
        assertThat(otherDomain).isNotEqualTo(first)
        assertThat(otherVmk).isNotEqualTo(first)
    }

    @Test
    fun `seal and open round trip and reject tampered or wrong-key blobs`() {
        val key = EntitlementCrypto.deriveKey(ByteArray(32).also { SecureRandom().nextBytes(it) })
        val plaintext = "kards pro entitlement".toByteArray(Charsets.UTF_8)

        val sealed = EntitlementCrypto.seal(plaintext, key)
        assertThat(sealed).isNotNull()
        assertThat(EntitlementCrypto.open(sealed!!, key)).isEqualTo(plaintext)

        val wrongKey = EntitlementCrypto.deriveKey(ByteArray(32) { 7 })
        assertThat(EntitlementCrypto.open(sealed, wrongKey)).isNull()

        val blob = Base64.getDecoder().decode(sealed)
        blob[blob.size - 1] = (blob[blob.size - 1].toInt() xor 0x01).toByte()
        val tampered = Base64.getEncoder().encodeToString(blob)
        assertThat(EntitlementCrypto.open(tampered, key)).isNull()

        val wrongVersion = Base64.getDecoder().decode(sealed).also { it[0] = 99 }
        assertThat(EntitlementCrypto.open(Base64.getEncoder().encodeToString(wrongVersion), key)).isNull()

        val wrongAad = "other_domain".toByteArray(Charsets.UTF_8)
        assertThat(EntitlementCrypto.open(sealed, key, aad = wrongAad)).isNull()

        assertThat(EntitlementCrypto.open("not-base64!!", key)).isNull()
        assertThat(EntitlementCrypto.open("", key)).isNull()
        assertThat(EntitlementCrypto.seal(plaintext, ByteArray(3))).isNull()
        // Only 256-bit keys are accepted; shorter AES keys fail closed.
        assertThat(EntitlementCrypto.seal(plaintext, ByteArray(16))).isNull()
        assertThat(EntitlementCrypto.seal(plaintext, ByteArray(24))).isNull()
        assertThat(EntitlementCrypto.open(sealed, ByteArray(16))).isNull()
    }

    @Test
    fun `open reads legacy v0 blobs without version byte or AAD including iv starting with 1`() {
        val key = EntitlementCrypto.deriveKey(ByteArray(32) { 11 })
        val plaintext = """{"entitlement":null,"priceText":"$4.99"}""".toByteArray(Charsets.UTF_8)

        fun sealLegacyV0(firstIvByte: Byte): String {
            val iv = ByteArray(12) { it.toByte() }.also { it[0] = firstIvByte }
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(128, iv))
            return Base64.getEncoder().encodeToString(iv + cipher.doFinal(plaintext))
        }

        // Regular legacy IV and worst-case IV colliding with v1 version byte (0x01).
        val legacyBlob = sealLegacyV0(0x42)
        val collidingIvBlob = sealLegacyV0(0x01)
        assertThat(EntitlementCrypto.open(legacyBlob, key)).isEqualTo(plaintext)
        assertThat(EntitlementCrypto.open(collidingIvBlob, key)).isEqualTo(plaintext)

        // Wrong key, tampered ciphertext, and custom AAD must still fail closed.
        val wrongKey = EntitlementCrypto.deriveKey(ByteArray(32) { 12 })
        assertThat(EntitlementCrypto.open(legacyBlob, wrongKey)).isNull()
        val tampered = Base64.getDecoder().decode(legacyBlob).also { it[it.size - 1] = (it[it.size - 1].toInt() xor 1).toByte() }
        assertThat(EntitlementCrypto.open(Base64.getEncoder().encodeToString(tampered), key)).isNull()
        assertThat(EntitlementCrypto.open(legacyBlob, key, aad = "custom_domain".toByteArray())).isNull()
    }

    @Test
    fun `cache codec round trips entitlement and fails closed on corrupt data`() {
        val key = EntitlementCrypto.deriveKey(ByteArray(32) { 5 })
        val cache = EntitlementCache(
            entitlement = CachedEntitlement(
                sku = KARDS_PRO_SKU,
                purchaseToken = "token-123",
                purchaseState = EntitlementCacheCodec.STATE_PURCHASED,
                acknowledgedAt = 1_000L,
                lastVerifiedAt = 2_000L
            ),
            priceText = "$4.99"
        )

        val blob = EntitlementCacheCodec.encode(cache, key, json)
        assertThat(blob).isNotNull()
        assertThat(blob).doesNotContain("token-123")
        assertThat(EntitlementCacheCodec.decode(blob!!, key, json)).isEqualTo(cache)

        val garbageKey = EntitlementCrypto.deriveKey(ByteArray(32) { 6 })
        assertThat(EntitlementCacheCodec.decode(blob, garbageKey, json)).isNull()

        val keyText = Base64.getEncoder().encodeToString(key)
        assertThat(EntitlementCacheCodec.decode(keyText, key, json)).isNull()
        assertThat(EntitlementCacheCodec.decode("corrupt", key, json)).isNull()
    }

    @Test
    fun `KeyManager deriveKey fails closed while the vault is locked`() {
        KeyManager.lock()
        assertThat(KeyManager.deriveKey(EntitlementCrypto.CACHE_DOMAIN)).isNull()
    }
}
