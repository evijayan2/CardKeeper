package com.impactflowlabs.cardkeeper.pack

import android.content.Context
import com.impactflowlabs.cardkeeper.data.repository.UserPreferencesRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

private val packHealthScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

/**
 * Zero-PII persistent storage for [PackHealthEntry] metrics backed by DataStore
 * ([UserPreferencesRepository.packHealthEntriesJson]) in production, with a one-time
 * migration from legacy `kards_pack_health` SharedPreferences and a SharedPreferences
 * fallback for isolated JVM unit tests.
 */
class PackHealthStore(
    context: Context,
    private val userPreferencesRepository: UserPreferencesRepository? = resolveUserPreferencesRepository(context)
) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val json = Json { ignoreUnknownKeys = true }

    init {
        userPreferencesRepository?.let { repo ->
            migrateLegacyIfNeeded(repo)
        }
    }

    fun loadTracker(): PackHealthTracker {
        val raw = synchronized(LOCK) {
            val repo = userPreferencesRepository
            if (repo != null) {
                cachedEntriesJson ?: runBlocking(Dispatchers.IO) {
                    repo.packHealthEntriesJson.first()
                }.also { cachedEntriesJson = it }
            } else {
                prefs.getString(KEY_ENTRIES, null)
            }
        } ?: return PackHealthTracker()
        return try {
            val map = json.decodeFromString<Map<String, PackHealthEntry>>(raw)
            PackHealthTracker(map)
        } catch (_: Exception) {
            PackHealthTracker()
        }
    }

    fun saveTracker(tracker: PackHealthTracker) {
        val encoded = json.encodeToString(tracker.snapshot())
        val repo = userPreferencesRepository
        if (repo != null) {
            synchronized(LOCK) {
                cachedEntriesJson = encoded
            }
            packHealthScope.launch {
                repo.savePackHealthEntriesJson(encoded)
            }
            return
        }
        synchronized(LOCK) {
            prefs.edit().putString(KEY_ENTRIES, encoded).apply()
        }
    }

    /**
     * Atomically records a single zero-PII scan outcome for [qualifiedTypeId].
     */
    fun recordOutcome(
        qualifiedTypeId: String,
        success: Boolean,
        failedStepNames: List<String> = emptyList(),
        nowEpochMs: Long = System.currentTimeMillis()
    ) {
        synchronized(LOCK) {
            val tracker = loadTracker()
            if (success) {
                tracker.recordSuccess(qualifiedTypeId, nowEpochMs)
            } else {
                tracker.recordFailure(qualifiedTypeId, failedStepNames)
            }
            saveTracker(tracker)
        }
    }

    private fun migrateLegacyIfNeeded(repo: UserPreferencesRepository) {
        if (migratedToDataStore) return
        synchronized(LOCK) {
            if (migratedToDataStore) return
            val legacy = prefs.getString(KEY_ENTRIES, null)
            if (!legacy.isNullOrBlank()) {
                runBlocking(Dispatchers.IO) {
                    repo.seedPackHealthIfUnset(legacy)
                }
            }
            migratedToDataStore = true
        }
    }

    companion object {
        private val LOCK = Any()
        private const val PREFS_NAME = "kards_pack_health"
        private const val KEY_ENTRIES = "health_entries_json"
        @Volatile private var migratedToDataStore: Boolean = false
        @Volatile private var cachedEntriesJson: String? = null

        internal fun resetCacheForTests() {
            migratedToDataStore = false
            cachedEntriesJson = null
        }
    }
}
