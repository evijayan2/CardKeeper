package com.impactflowlabs.cardkeeper.pack

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.impactflowlabs.cardkeeper.CardKeeperApplication
import com.impactflowlabs.cardkeeper.data.repository.UserPreferencesRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking

internal const val REGION_PREFS_NAME = "kards_region_packs"
internal const val KEY_ENABLED_PACKS = "enabled_pack_ids"
internal const val KEY_ONBOARDING_COMPLETED = "region_onboarding_completed"

private val regionPrefsScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

internal fun resolveUserPreferencesRepository(context: Context): UserPreferencesRepository? =
    runCatching {
        (context.applicationContext as? CardKeeperApplication)?.container?.userPreferencesRepository
    }.getOrNull()

/**
 * [RegionPackPreferences] backed by DataStore via [UserPreferencesRepository] in production,
 * with a one-time migration from legacy `kards_region_packs` SharedPreferences and a
 * SharedPreferences fallback for isolated JVM unit tests.
 */
class SharedPrefsRegionPackPreferences(
    context: Context,
    private val userPreferencesRepository: UserPreferencesRepository? = resolveUserPreferencesRepository(context)
) : RegionPackPreferences {
    internal val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(REGION_PREFS_NAME, Context.MODE_PRIVATE)

    init {
        userPreferencesRepository?.let { repo ->
            migrateLegacyPrefsIfNeeded(repo)
        }
    }

    override fun getEnabledPackIds(): Set<String> {
        val repo = userPreferencesRepository
        if (repo != null) {
            return cachedEnabledPacks ?: runBlocking(Dispatchers.IO) {
                repo.enabledRegionPacks.first()
            }.also { cachedEnabledPacks = it }
        }
        return (prefs.getStringSet(KEY_ENABLED_PACKS, setOf("global")) ?: setOf("global")) + "global"
    }

    override fun setPackEnabled(packId: String, enabled: Boolean) {
        val repo = userPreferencesRepository
        if (repo != null) {
            val updated = getEnabledPackIds().toMutableSet()
            if (enabled) updated.add(packId) else if (packId != "global") updated.remove(packId)
            cachedEnabledPacks = updated + "global"
            regionPrefsScope.launch {
                repo.setRegionPackEnabled(packId, enabled)
            }
            return
        }
        val updated = getEnabledPackIds().toMutableSet()
        if (enabled) updated.add(packId) else if (packId != "global") updated.remove(packId)
        prefs.edit().putStringSet(KEY_ENABLED_PACKS, updated).apply()
    }

    /** Returns `true` once first-launch region pack selection has been persisted. */
    fun isOnboardingCompleted(): Boolean {
        val repo = userPreferencesRepository
        if (repo != null) {
            return cachedOnboardingCompleted ?: runBlocking(Dispatchers.IO) {
                repo.regionOnboardingCompleted.first()
            }.also { cachedOnboardingCompleted = it }
        }
        return prefs.getBoolean(KEY_ONBOARDING_COMPLETED, false)
    }

    /**
     * Persists the first-launch region selection (idempotent). Always keeps `"global"` enabled
     * and enables [suggestedPackId] when provided.
     */
    fun applyInitialRegionSelection(suggestedPackId: String?) {
        if (isOnboardingCompleted()) return
        val updated = getEnabledPackIds().toMutableSet()
        updated.add("global")
        if (!suggestedPackId.isNullOrBlank() && suggestedPackId != "global") {
            updated.add(suggestedPackId)
        }
        val repo = userPreferencesRepository
        if (repo != null) {
            cachedEnabledPacks = updated
            cachedOnboardingCompleted = true
            regionPrefsScope.launch {
                repo.applyInitialRegionSelection(suggestedPackId)
            }
            return
        }
        prefs.edit()
            .putStringSet(KEY_ENABLED_PACKS, updated)
            .putBoolean(KEY_ONBOARDING_COMPLETED, true)
            .apply()
    }

    private fun migrateLegacyPrefsIfNeeded(repo: UserPreferencesRepository) {
        if (migratedToDataStore) return
        synchronized(MIGRATION_LOCK) {
            if (migratedToDataStore) return
            val hasLegacyPacks = prefs.contains(KEY_ENABLED_PACKS)
            val hasLegacyOnboarding = prefs.contains(KEY_ONBOARDING_COMPLETED)
            if (hasLegacyPacks || hasLegacyOnboarding) {
                val legacyPacks = (prefs.getStringSet(KEY_ENABLED_PACKS, setOf("global")) ?: setOf("global")) + "global"
                val legacyOnboarding = prefs.getBoolean(KEY_ONBOARDING_COMPLETED, false)
                runBlocking(Dispatchers.IO) {
                    repo.seedRegionPacksIfUnset(legacyPacks, legacyOnboarding)
                }
            }
            migratedToDataStore = true
        }
    }

    companion object {
        private val MIGRATION_LOCK = Any()
        @Volatile private var migratedToDataStore: Boolean = false
        @Volatile private var cachedEnabledPacks: Set<String>? = null
        @Volatile private var cachedOnboardingCompleted: Boolean? = null

        internal fun resetCacheForTests() {
            migratedToDataStore = false
            cachedEnabledPacks = null
            cachedOnboardingCompleted = null
        }
    }
}

/**
 * Observes the currently enabled Region Pack IDs reactively via DataStore
 * ([UserPreferencesRepository.enabledRegionPacks]), falling back to SharedPreferences in tests.
 */
@Composable
fun rememberEnabledRegionPackIds(context: Context): Set<String> {
    val repo = remember(context) { resolveUserPreferencesRepository(context) }
    if (repo != null) {
        val initial = remember(context, repo) { SharedPrefsRegionPackPreferences(context, repo).getEnabledPackIds() }
        val enabledPackIds by repo.enabledRegionPacks.collectAsState(initial = initial)
        return enabledPackIds + "global"
    }

    val store = remember(context) { SharedPrefsRegionPackPreferences(context, null) }
    var enabledPackIds by remember(store) { mutableStateOf(store.getEnabledPackIds()) }

    DisposableEffect(store) {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (key == KEY_ENABLED_PACKS) {
                enabledPackIds = store.getEnabledPackIds()
            }
        }
        store.prefs.registerOnSharedPreferenceChangeListener(listener)
        enabledPackIds = store.getEnabledPackIds()
        onDispose {
            store.prefs.unregisterOnSharedPreferenceChangeListener(listener)
        }
    }

    return enabledPackIds
}
