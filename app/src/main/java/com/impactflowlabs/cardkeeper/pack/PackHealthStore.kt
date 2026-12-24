package com.impactflowlabs.cardkeeper.pack

import android.content.Context
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/**
 * Zero-PII persistent storage for [PackHealthEntry] metrics in SharedPreferences.
 */
class PackHealthStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val json = Json { ignoreUnknownKeys = true }

    fun loadTracker(): PackHealthTracker {
        val raw = prefs.getString(KEY_ENTRIES, null) ?: return PackHealthTracker()
        return try {
            val map = json.decodeFromString<Map<String, PackHealthEntry>>(raw)
            PackHealthTracker(map)
        } catch (_: Exception) {
            PackHealthTracker()
        }
    }

    fun saveTracker(tracker: PackHealthTracker) {
        prefs.edit().putString(KEY_ENTRIES, json.encodeToString(tracker.snapshot())).apply()
    }

    companion object {
        private const val PREFS_NAME = "kards_pack_health"
        private const val KEY_ENTRIES = "health_entries_json"
    }
}
