package com.impactflowlabs.cardkeeper.pack

import com.impactflowlabs.cardkeeper.pipeline.CURRENT_SCHEMA_VERSION
import com.impactflowlabs.cardkeeper.pipeline.ExtractionSpec
import com.impactflowlabs.cardkeeper.pipeline.PipelineJsonParser
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/**
 * Resolved runtime view of a [DocumentTypeDefinition] after namespacing and capability checks.
 */
data class ResolvedDocumentType(
    val packId: String,
    val packVersion: String,
    val qualifiedTypeId: String,
    val definition: DocumentTypeDefinition,
    val effectiveCaptureModes: List<String>,
    val effectiveSupportedScans: List<String>,
    val isDegraded: Boolean,
    val degradationReason: String? = null
) {
    /** Returns the localized display name for [localeTag] with fallback. */
    fun localizedDisplayName(localeTag: String): String = definition.localizedDisplayName(localeTag)

    /** Returns fields sorted by declarative [DocumentFieldDefinition.displayOrder]. */
    fun orderedFields(): List<DocumentFieldDefinition> =
        definition.fields.sortedBy { it.displayOrder }
}

/** Failure metadata recorded when a single pack cannot be verified or parsed during merge. */
data class PackLoadFailure(
    val packId: String,
    val reason: String
)

/**
 * Merged runtime registry of enabled Region Packs with lazy extraction pipeline parsing.
 */
class RegionPackRegistry(
    val packs: Map<String, RegionPackManifest>,
    val documentTypes: Map<String, ResolvedDocumentType>,
    val failures: List<PackLoadFailure> = emptyList()
) {
    private val extractionCache = mutableMapOf<String, ExtractionSpec?>()

    /** Looks up a document type by `qualifiedTypeId` (`packId:typeId`). */
    fun getDocumentType(qualifiedTypeId: String): ResolvedDocumentType? = documentTypes[qualifiedTypeId]

    /** Returns all enabled document types belonging to one of the 4 fixed top-level categories. */
    fun getByCategory(category: String): List<ResolvedDocumentType> =
        documentTypes.values.filter { it.definition.category == category }

    /** Returns all enabled document types from a specific [packId]. */
    fun getByPack(packId: String): List<ResolvedDocumentType> =
        documentTypes.values.filter { it.packId == packId }

    /**
     * Lazily parses and caches the [ExtractionSpec] for [qualifiedTypeId].
     * Returns `null` if the document type has no `extractions` block or is degraded.
     */
    fun resolveExtractions(qualifiedTypeId: String): ExtractionSpec? {
        if (extractionCache.containsKey(qualifiedTypeId)) {
            return extractionCache[qualifiedTypeId]
        }
        val resolved = documentTypes[qualifiedTypeId] ?: return null
        val rawExtractions: JsonObject = resolved.definition.extractions ?: return null
        if (resolved.isDegraded) {
            extractionCache[qualifiedTypeId] = null
            return null
        }
        val envelope = buildJsonObject {
            put("schemaVersion", JsonPrimitive(resolved.definition.extractionSchemaVersion))
            put("extractions", rawExtractions)
        }
        val parsed = PipelineJsonParser.parse(envelope.toString())
        extractionCache[qualifiedTypeId] = parsed
        return parsed
    }
}

/**
 * Loads, SHA-256 verifies, capability-checks, and merges enabled Region Packs into a [RegionPackRegistry].
 */
class RegionPackLoader(
    private val clientSchemaVersion: Int = CURRENT_SCHEMA_VERSION,
    private val clientCapabilities: Set<String> = emptySet(),
    private val verifyChecksums: Boolean = true
) {
    /**
     * Loads all enabled packs listed in [index] using [readPackBytes].
     * Disabled packs are skipped entirely; tampered/invalid packs are isolated in [RegionPackRegistry.failures].
     */
    fun loadEnabledPacks(
        index: PackIndex,
        enabledPackIds: Set<String>,
        readPackBytes: (entry: PackIndexEntry) -> ByteArray
    ): RegionPackRegistry {
        val loadedPacks = linkedMapOf<String, RegionPackManifest>()
        val mergedTypes = linkedMapOf<String, ResolvedDocumentType>()
        val failures = mutableListOf<PackLoadFailure>()

        for (entry in index.packs) {
            if (entry.packId !in enabledPackIds) continue
            try {
                val rawBytes = readPackBytes(entry)
                if (verifyChecksums) {
                    PackIntegrityVerifier.requireValid(rawBytes, entry.sha256, entry.packId)
                }
                val manifest = RegionPackParser.parseManifest(rawBytes.decodeToString())
                if (manifest.packId != entry.packId) {
                    throw PackValidationException(
                        "Pack ID mismatch: index='${entry.packId}', manifest='${manifest.packId}'."
                    )
                }
                loadedPacks[manifest.packId] = manifest
                for (doc in manifest.documentTypes) {
                    val resolved = resolveDocumentType(manifest, doc)
                    mergedTypes[resolved.qualifiedTypeId] = resolved
                }
            } catch (e: PackIntegrityException) {
                failures.add(PackLoadFailure(entry.packId, e.message ?: "Integrity check failed"))
            } catch (e: PackValidationException) {
                failures.add(PackLoadFailure(entry.packId, e.message ?: "Manifest validation failed"))
            } catch (e: Exception) {
                failures.add(PackLoadFailure(entry.packId, "Failed to load pack '${entry.packId}'."))
            }
        }

        return RegionPackRegistry(loadedPacks, mergedTypes, failures)
    }

    private fun resolveDocumentType(
        manifest: RegionPackManifest,
        doc: DocumentTypeDefinition
    ): ResolvedDocumentType {
        val qualifiedId = doc.qualifiedTypeId(manifest.packId)
        val requiredCaps = (manifest.requiredCapabilities + doc.requiredCapabilities).toSet()
        val missingCaps = requiredCaps - clientCapabilities
        val schemaTooNew = manifest.minSchemaVersion > clientSchemaVersion

        val degradationReason = when {
            schemaTooNew -> "Requires schema v${manifest.minSchemaVersion} (client supports v$clientSchemaVersion)"
            missingCaps.isNotEmpty() -> "Missing capabilities: ${missingCaps.sorted().joinToString()}"
            else -> null
        }

        val isDegraded = degradationReason != null
        return ResolvedDocumentType(
            packId = manifest.packId,
            packVersion = manifest.version,
            qualifiedTypeId = qualifiedId,
            definition = doc,
            effectiveCaptureModes = if (isDegraded) FALLBACK_CAPTURE_MODES else doc.captureModes,
            effectiveSupportedScans = if (isDegraded) listOf("photo") else doc.supportedScans,
            isDegraded = isDegraded,
            degradationReason = degradationReason
        )
    }
}
