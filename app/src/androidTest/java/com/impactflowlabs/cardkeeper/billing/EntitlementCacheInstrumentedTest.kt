package com.impactflowlabs.cardkeeper.billing

import android.content.Context
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.google.common.truth.Truth.assertThat
import com.impactflowlabs.cardkeeper.monetization.KARDS_PRO_SKU
import kotlinx.serialization.json.Json
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.security.SecureRandom

/**
 * Instrumented round trip for the encrypted entitlement cache in `secure_prefs`
 * (KARDS-303). Uses a VMK-shaped random key instead of the Keystore-wrapped VMK so
 * the test does not need a biometric prompt.
 */
@RunWith(AndroidJUnit4::class)
class EntitlementCacheInstrumentedTest {

    private val context: Context = InstrumentationRegistry.getInstrumentation().targetContext
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    @Before
    fun clearCache() {
        SecurePrefsEntitlementCacheStore(context).delete()
    }

    @Test
    fun encryptedCacheRoundTripsThroughSecurePrefs() {
        val vmk = ByteArray(32).also { SecureRandom().nextBytes(it) }
        val key = EntitlementCrypto.deriveKey(vmk, EntitlementCrypto.CACHE_DOMAIN)
        val store = SecurePrefsEntitlementCacheStore(context)
        val cache = EntitlementCache(
            entitlement = CachedEntitlement(
                sku = KARDS_PRO_SKU,
                purchaseToken = "instrumented-token",
                purchaseState = EntitlementCacheCodec.STATE_PURCHASED,
                acknowledgedAt = 1_000L,
                lastVerifiedAt = 2_000L
            ),
            priceText = "$4.99"
        )

        val blob = EntitlementCacheCodec.encode(cache, key, json)
        assertThat(blob).isNotNull()
        assertThat(blob).doesNotContain("instrumented-token")
        assertThat(store.write(blob!!)).isTrue()

        // A fresh store instance reads the same single secure_prefs entry.
        val raw = SecurePrefsEntitlementCacheStore(context).read()
        assertThat(raw).isEqualTo(blob)
        assertThat(EntitlementCacheCodec.decode(raw!!, key, json)).isEqualTo(cache)

        val prefs = context.getSharedPreferences(
            SecurePrefsEntitlementCacheStore.PREF_FILE_NAME,
            Context.MODE_PRIVATE
        )
        assertThat(prefs.getString(SecurePrefsEntitlementCacheStore.KEY_ENTITLEMENT_CACHE, null))
            .isEqualTo(blob)

        // A different VMK cannot decrypt the cache.
        val wrongKey = EntitlementCrypto.deriveKey(ByteArray(32) { 9 }, EntitlementCrypto.CACHE_DOMAIN)
        assertThat(EntitlementCacheCodec.decode(blob, wrongKey, json)).isNull()

        store.delete()
        assertThat(store.read()).isNull()
    }
}
