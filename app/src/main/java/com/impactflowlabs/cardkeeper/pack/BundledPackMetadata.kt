package com.impactflowlabs.cardkeeper.pack

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import com.impactflowlabs.cardkeeper.pipeline.CURRENT_SCHEMA_VERSION
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Capabilities supported by the bundled Android client when resolving Region Packs. */
val DEFAULT_CLIENT_CAPABILITIES: Set<String> = setOf(
    "aadhaar_secure_qr",
    "aamva_pdf417",
    "icao_mrz"
)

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
 * Loads and remembers the `packId -> countryCode` map off the main thread
 * from `assets/packs/pack-index.json`.
 */
@Composable
fun rememberPackCountriesByPackId(context: Context): Map<String, String> {
    val appContext = context.applicationContext
    val countries by produceState<Map<String, String>>(initialValue = emptyMap(), appContext) {
        value = withContext(Dispatchers.IO) {
            loadPackCountriesByPackId(appContext)
        }
    }
    return countries
}

/**
 * Loads and SHA-256 verifies all requested bundled Region Packs from `assets/packs/`.
 * Returns `null` if the index itself cannot be read or parsed.
 */
fun loadBundledPackRegistry(
    context: Context,
    enabledPackIds: Set<String>
): RegionPackRegistry? = runCatching {
    val indexRaw = context.assets.open("packs/pack-index.json").bufferedReader().use { it.readText() }
    val index = RegionPackParser.parseIndex(indexRaw)
    val activePackIds = enabledPackIds + "global"
    RegionPackLoader(
        clientSchemaVersion = CURRENT_SCHEMA_VERSION,
        clientCapabilities = DEFAULT_CLIENT_CAPABILITIES,
        verifyChecksums = true
    ).loadEnabledPacks(
        index = index,
        enabledPackIds = activePackIds,
        readDocumentTypeBytes = { relPath ->
            context.assets.open("packs/$relPath").use { it.readBytes() }
        }
    ) { entry ->
        context.assets.open("packs/${entry.file}").use { it.readBytes() }
    }
}.getOrNull()

/**
 * Loads and remembers all enabled [ResolvedDocumentType] definitions off the main thread
 * so cold-start SHA-256 verification and JSON parsing never block UI frames.
 */
@Composable
fun rememberBundledPackDocumentTypes(
    context: Context,
    enabledPackIds: Set<String>
): List<ResolvedDocumentType> {
    val appContext = context.applicationContext
    val types by produceState<List<ResolvedDocumentType>>(
        initialValue = emptyList(),
        appContext,
        enabledPackIds
    ) {
        value = withContext(Dispatchers.IO) {
            loadBundledPackRegistry(appContext, enabledPackIds)
                ?.documentTypes
                ?.values
                ?.toList()
                .orEmpty()
        }
    }
    return types
}

