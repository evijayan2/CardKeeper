package com.impactflowlabs.cardkeeper.pack

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue

internal const val REGION_PREFS_NAME = "kards_region_packs"
internal const val KEY_ENABLED_PACKS = "enabled_pack_ids"

/**
 * SharedPreferences-backed [RegionPackPreferences] that always treats `"global"` as enabled.
 */
class SharedPrefsRegionPackPreferences(context: Context) : RegionPackPreferences {
    internal val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(REGION_PREFS_NAME, Context.MODE_PRIVATE)

    override fun getEnabledPackIds(): Set<String> =
        (prefs.getStringSet(KEY_ENABLED_PACKS, setOf("global")) ?: setOf("global")) + "global"

    override fun setPackEnabled(packId: String, enabled: Boolean) {
        val updated = getEnabledPackIds().toMutableSet()
        if (enabled) updated.add(packId) else if (packId != "global") updated.remove(packId)
        prefs.edit().putStringSet(KEY_ENABLED_PACKS, updated).apply()
    }
}

/**
 * Observes the currently enabled Region Pack IDs reactively via SharedPreferences listener.
 */
@Composable
fun rememberEnabledRegionPackIds(context: Context): Set<String> {
    val store = remember(context) { SharedPrefsRegionPackPreferences(context) }
    var enabledPackIds by remember(store) { mutableStateOf(store.getEnabledPackIds()) }

    DisposableEffect(store) {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (key == KEY_ENABLED_PACKS) {
                enabledPackIds = store.getEnabledPackIds()
            }
        }
        store.prefs.registerOnSharedPreferenceChangeListener(listener)
        // Re-sync in case preferences changed before listener registration
        enabledPackIds = store.getEnabledPackIds()
        onDispose {
            store.prefs.unregisterOnSharedPreferenceChangeListener(listener)
        }
    }

    return enabledPackIds
}
