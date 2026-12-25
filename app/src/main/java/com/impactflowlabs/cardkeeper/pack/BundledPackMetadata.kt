package com.impactflowlabs.cardkeeper.pack

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember

/**
 * Loads `packId -> countryCode` from `assets/packs/pack-index.json`.
 * Adding a country pack to `pack-index.json` automatically enables its region badge
 * and filter chip without editing UI code.
 */
fun loadPackCountriesByPackId(context: Context): Map<String, String> =
    runCatching {
        val raw = context.assets.open("packs/pack-index.json").bufferedReader().use { it.readText() }
        RegionPackParser.parseIndex(raw).packs.associate { it.packId to it.countryCode }
    }.getOrDefault(emptyMap())

/**
 * Remembers the `packId -> countryCode` map read from `assets/packs/pack-index.json`.
 */
@Composable
fun rememberPackCountriesByPackId(context: Context): Map<String, String> =
    remember(context.applicationContext) {
        loadPackCountriesByPackId(context.applicationContext)
    }
