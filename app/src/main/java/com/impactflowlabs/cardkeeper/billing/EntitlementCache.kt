package com.impactflowlabs.cardkeeper.billing

import android.content.Context
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** Verified Pro entitlement persisted in the encrypted offline cache. */
@Serializable
data class CachedEntitlement(
    val sku: String,
    val purchaseToken: String,
    val purchaseState: String,
    val acknowledgedAt: Long? = null,
    val lastVerifiedAt: Long
)

/**
 * Single encrypted cache document: the verified entitlement (if any), the SKU of a
 * Play PENDING purchase (never an entitlement), and the last known localized price.
 */
@Serializable
data class EntitlementCache(
    val entitlement: CachedEntitlement? = null,
    val pendingSku: String? = null,
    val priceText: String? = null
)

/** Encrypts and decrypts [EntitlementCache] with a domain-derived key. Pure JVM. */
object EntitlementCacheCodec {
    const val STATE_PURCHASED: String = "PURCHASED"

    fun encode(cache: EntitlementCache, key: ByteArray, json: Json): String? {
        val plain = json.encodeToString(EntitlementCache.serializer(), cache).toByteArray(Charsets.UTF_8)
        return try {
            EntitlementCrypto.seal(plain, key)
        } finally {
            plain.fill(0)
        }
    }

    fun decode(blob: String, key: ByteArray, json: Json): EntitlementCache? {
        val plain = EntitlementCrypto.open(blob, key) ?: return null
        return try {
            json.decodeFromString(EntitlementCache.serializer(), plain.toString(Charsets.UTF_8))
        } catch (e: Exception) {
            null
        } finally {
            plain.fill(0)
        }
    }
}

/** Raw persistence for the already-encrypted cache blob. */
interface EntitlementCacheStore {
    fun read(): String?
    fun write(blob: String): Boolean
    fun delete()
}

/**
 * Stores the encrypted cache blob in `secure_prefs` under one key with a single
 * `commit()`. The blob is encrypted by [EntitlementCacheCodec] before it is written.
 */
class SecurePrefsEntitlementCacheStore(context: Context) : EntitlementCacheStore {

    private val prefs = context.applicationContext
        .getSharedPreferences(PREF_FILE_NAME, Context.MODE_PRIVATE)

    override fun read(): String? = try {
        prefs.getString(KEY_ENTITLEMENT_CACHE, null)
    } catch (e: Exception) {
        null
    }

    override fun write(blob: String): Boolean = try {
        prefs.edit().putString(KEY_ENTITLEMENT_CACHE, blob).commit()
    } catch (e: Exception) {
        false
    }

    override fun delete() {
        try {
            prefs.edit().remove(KEY_ENTITLEMENT_CACHE).commit()
        } catch (_: Exception) {
            // Fail closed: an unreadable cache is treated as no entitlement.
        }
    }

    companion object {
        const val PREF_FILE_NAME = "secure_prefs"
        const val KEY_ENTITLEMENT_CACHE = "entitlement_cache_v1"
    }
}
