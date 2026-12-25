package com.impactflowlabs.cardkeeper.pack

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import com.impactflowlabs.cardkeeper.pipeline.CURRENT_SCHEMA_VERSION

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
 * Remembers the `packId -> countryCode` map read from `assets/packs/pack-index.json`.
 */
@Composable
fun rememberPackCountriesByPackId(context: Context): Map<String, String> =
    remember(context.applicationContext) {
        loadPackCountriesByPackId(context.applicationContext)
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
 * Remembers all enabled [ResolvedDocumentType] definitions loaded from bundled Region Packs.
 * Any new JSON document type added to a pack manifest appears here automatically.
 */
@Composable
fun rememberBundledPackDocumentTypes(
    context: Context,
    enabledPackIds: Set<String>
): List<ResolvedDocumentType> {
    val appContext = context.applicationContext
    return remember(appContext, enabledPackIds) {
        loadBundledPackRegistry(appContext, enabledPackIds)
            ?.documentTypes
            ?.values
            ?.toList()
            .orEmpty()
    }
}

