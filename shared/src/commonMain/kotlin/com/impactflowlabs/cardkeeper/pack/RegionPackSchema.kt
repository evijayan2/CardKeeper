package com.impactflowlabs.cardkeeper.pack

import com.impactflowlabs.cardkeeper.pipeline.CURRENT_SCHEMA_VERSION
import com.impactflowlabs.cardkeeper.pipeline.PipelineJsonParser
import com.impactflowlabs.cardkeeper.pipeline.UnsupportedPipelineException
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject

/** The four immutable top-level categories enforced across Kards. */
val ALLOWED_DOCUMENT_CATEGORIES: Set<String> = setOf("finance", "identity", "travel", "rewards")

/** Default fallback capture modes when required capabilities are unavailable. */
val FALLBACK_CAPTURE_MODES: List<String> = listOf("photo", "manual")

/** Supported card face slots for declarative layout hints. */
val ALLOWED_CARD_FACE_SLOTS: Set<String> = setOf("primary", "secondary")

/** Supported declarative input types for dynamic form rendering. */
val ALLOWED_INPUT_TYPES: Set<String> = setOf("text", "multiline", "date", "phone", "masked_id")

/** Supported optional field-level scanner actions for dynamic form rendering. */
val ALLOWED_FIELD_SCAN_ACTIONS: Set<String> = setOf("barcode", "qr", "pdf417")

/** Exception thrown when a Region Pack manifest fails structural or policy validation. */
class PackValidationException(
    message: String,
    cause: Throwable? = null
) : Exception(message, cause)

/** Exception thrown when a Region Pack fails SHA-256 integrity verification. */
class PackIntegrityException(
    message: String
) : SecurityException(message)

/**
 * Lightweight bundled or remote index listing available Region Packs and detached checksums.
 */
@Serializable
data class PackIndex(
    val indexVersion: Int = 1,
    val packs: List<PackIndexEntry> = emptyList()
)

/**
 * Metadata and detached SHA-256 checksum for a single Region Pack entry.
 */
@Serializable
data class PackIndexEntry(
    val packId: String,
    val displayName: String,
    val version: String,
    val file: String,
    val sha256: String,
    val countryCode: String,
    val languages: List<String> = listOf("en"),
    val minSchemaVersion: Int = 1,
    val requiredCapabilities: List<String> = emptyList(),
    val bundled: Boolean = true,
    val labels: Map<String, String> = emptyMap()
) {
    /** Returns the localized display name for [localeTag] with English/default fallback. */
    fun localizedDisplayName(localeTag: String): String =
        resolveLocalizedText(displayName, labels, localeTag)
}

/**
 * Reference to a standalone document type JSON file and its detached SHA-256 checksum.
 */
@Serializable
data class DocumentTypeFileRef(
    val file: String,
    val sha256: String
)

/**
 * Region Pack v2.1 manifest declaring document types, capture modes, and lazy extraction specs.
 * Supports either inline [documentTypes] or split per-type [documentTypeFiles].
 */
@Serializable
data class RegionPackManifest(
    val packId: String,
    val displayName: String,
    val version: String,
    val minSchemaVersion: Int = 1,
    val requiredCapabilities: List<String> = emptyList(),
    val countryCode: String,
    val languages: List<String> = listOf("en"),
    val labels: Map<String, String> = emptyMap(),
    val documentTypes: List<DocumentTypeDefinition> = emptyList(),
    val documentTypeFiles: List<DocumentTypeFileRef> = emptyList()
) {
    /** Returns the localized pack display name for [localeTag] with fallback. */
    fun localizedDisplayName(localeTag: String): String =
        resolveLocalizedText(displayName, labels, localeTag)
}

/**
 * Declarative definition for one document type inside a Region Pack.
 * [extractions] stays as a raw [JsonObject] so cold-start loading avoids parsing pipelines eagerly.
 */
@Serializable
data class DocumentTypeDefinition(
    val typeId: String,
    val category: String,
    val displayName: String,
    val labels: Map<String, String> = emptyMap(),
    val icon: String? = null,
    val cardColorToken: String? = null,
    val captureModes: List<String> = FALLBACK_CAPTURE_MODES,
    val supportedScans: List<String> = listOf("photo"),
    val hasBackSide: Boolean = true,
    val supportsExtraPages: Boolean = false,
    val extraPagesLabel: String? = null,
    val requiredCapabilities: List<String> = emptyList(),
    val searchAliases: List<String> = emptyList(),
    val fields: List<DocumentFieldDefinition> = emptyList(),
    val extractions: JsonObject? = null,
    val extractionSchemaVersion: Int = CURRENT_SCHEMA_VERSION
) {
    /** Returns the namespaced type key (`packId:typeId`). */
    fun qualifiedTypeId(packId: String): String = formatQualifiedTypeId(packId, typeId)

    /** Returns the localized document type name for [localeTag] with fallback. */
    fun localizedDisplayName(localeTag: String): String =
        resolveLocalizedText(displayName, labels, localeTag)
}

/**
 * Declarative field metadata including masking rules and optional UI layout hints.
 */
@Serializable
data class DocumentFieldDefinition(
    val key: String,
    val label: String,
    val labels: Map<String, String> = emptyMap(),
    val sensitive: Boolean = false,
    val maskPattern: String? = null,
    val required: Boolean = false,
    val displayOrder: Int = 0,
    val cardFaceSlot: String = "secondary",
    val inputType: String = "text",
    val scanAction: String? = null,
    val quickCopy: Boolean = false,
    val searchIssuer: Boolean = false
) {
    /** Returns the localized field label for [localeTag] with fallback. */
    fun localizedLabel(localeTag: String): String =
        resolveLocalizedText(label, labels, localeTag)
}

/** Formats a collision-free qualified document type ID (`packId:typeId`). */
fun formatQualifiedTypeId(packId: String, typeId: String): String = "${packId.trim()}:${typeId.trim()}"

/**
 * Resolves localized text using exact BCP-47 tag, base language, `"en"`, then [defaultText].
 */
fun resolveLocalizedText(
    defaultText: String,
    labels: Map<String, String>,
    localeTag: String
): String {
    if (labels.isEmpty()) return defaultText
    val normalized = labels.entries.associate { (k, v) -> k.trim().replace('_', '-').lowercase() to v.trim() }
    val tag = localeTag.trim().replace('_', '-').lowercase()
    val baseLang = tag.substringBefore('-')
    return normalized[tag]?.takeIf { it.isNotEmpty() }
        ?: normalized[baseLang]?.takeIf { it.isNotEmpty() }
        ?: normalized["en"]?.takeIf { it.isNotEmpty() }
        ?: defaultText.trim()
}

/** Strict-enough forward-compatible parser and policy validator for Region Pack v2.1 JSON. */
object RegionPackParser {
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = false
    }

    /** Parses a `pack-index.json` payload into a [PackIndex]. */
    fun parseIndex(rawJson: String): PackIndex {
        val index = try {
            json.decodeFromString<PackIndex>(rawJson)
        } catch (e: SerializationException) {
            throw PackValidationException("Failed to parse pack-index.json.", e)
        } catch (e: IllegalArgumentException) {
            throw PackValidationException("Invalid pack-index.json structure.", e)
        }
        val seenIds = mutableSetOf<String>()
        index.packs.forEach { entry ->
            if (entry.packId.isBlank() || entry.packId.contains(':')) {
                throw PackValidationException("Invalid packId '${entry.packId}' in pack index.")
            }
            if (!seenIds.add(entry.packId)) {
                throw PackValidationException("Duplicate packId '${entry.packId}' in pack index.")
            }
            if (entry.sha256.isBlank()) {
                throw PackValidationException("Missing sha256 checksum for pack '${entry.packId}'.")
            }
        }
        return index
    }

    /** Parses and validates a Region Pack manifest JSON payload without eagerly parsing pipelines. */
    fun parseManifest(rawJson: String): RegionPackManifest {
        val manifest = try {
            json.decodeFromString<RegionPackManifest>(rawJson)
        } catch (e: SerializationException) {
            throw PackValidationException("Failed to parse region pack manifest JSON.", e)
        } catch (e: IllegalArgumentException) {
            throw PackValidationException("Invalid region pack manifest structure.", e)
        }
        validateManifest(manifest)
        return manifest
    }

    /** Parses and validates a single standalone document type JSON file belonging to [packId]. */
    fun parseDocumentType(packId: String, rawJson: String): DocumentTypeDefinition {
        val doc = try {
            json.decodeFromString<DocumentTypeDefinition>(rawJson)
        } catch (e: SerializationException) {
            throw PackValidationException("Failed to parse document type JSON in pack '$packId'.", e)
        } catch (e: IllegalArgumentException) {
            throw PackValidationException("Invalid document type structure in pack '$packId'.", e)
        }
        validateDocumentType(packId, doc, mutableSetOf())
        return doc
    }

    /**
     * Parses and policy-validates a stored `schemaSnapshotJson` payload for a document record.
     * Snapshots can originate from imported encrypted backups, so they are treated as untrusted
     * JSON and must both pass document-type validation and match the record's [qualifiedTypeId].
     */
    fun parseSchemaSnapshot(
        packId: String,
        qualifiedTypeId: String,
        rawJson: String
    ): DocumentTypeDefinition {
        if (packId.isBlank()) {
            throw PackValidationException("Snapshot packId must not be blank.")
        }
        val doc = parseDocumentType(packId, rawJson)
        if (doc.qualifiedTypeId(packId) != qualifiedTypeId) {
            throw PackValidationException(
                "Snapshot type '${doc.typeId}' does not match record qualifiedTypeId '$qualifiedTypeId'."
            )
        }
        val rawExtractions = doc.extractions
        if (rawExtractions != null && doc.extractionSchemaVersion <= CURRENT_SCHEMA_VERSION) {
            val envelope = buildJsonObject {
                put("schemaVersion", JsonPrimitive(doc.extractionSchemaVersion))
                put("extractions", rawExtractions)
            }
            try {
                PipelineJsonParser.parse(envelope.toString())
            } catch (e: UnsupportedPipelineException) {
                throw PackValidationException("Invalid extraction pipeline in schema snapshot.", e)
            }
        }
        return doc
    }

    private fun validateManifest(manifest: RegionPackManifest) {
        if (manifest.packId.isBlank() || manifest.packId.contains(':')) {
            throw PackValidationException("Invalid packId '${manifest.packId}'.")
        }
        if (manifest.displayName.isBlank()) {
            throw PackValidationException("Pack '${manifest.packId}' must declare a displayName.")
        }
        if (manifest.version.isBlank()) {
            throw PackValidationException("Pack '${manifest.packId}' must declare a semver version.")
        }
        if (manifest.countryCode.isBlank()) {
            throw PackValidationException("Pack '${manifest.packId}' must declare a countryCode.")
        }
        if (manifest.minSchemaVersion < 1) {
            throw PackValidationException("Pack '${manifest.packId}' has invalid minSchemaVersion=${manifest.minSchemaVersion}.")
        }
        val seenFiles = mutableSetOf<String>()
        manifest.documentTypeFiles.forEach { ref ->
            if (ref.file.isBlank() || ref.file.contains("..") || ref.file.startsWith("/")) {
                throw PackValidationException("Invalid documentTypeFile path '${ref.file}' in pack '${manifest.packId}'.")
            }
            if (!seenFiles.add(ref.file)) {
                throw PackValidationException("Duplicate documentTypeFile '${ref.file}' in pack '${manifest.packId}'.")
            }
            if (ref.sha256.isBlank()) {
                throw PackValidationException("Missing sha256 checksum for '${ref.file}' in pack '${manifest.packId}'.")
            }
        }
        val seenTypes = mutableSetOf<String>()
        manifest.documentTypes.forEach { doc ->
            validateDocumentType(manifest.packId, doc, seenTypes)
        }
    }

    private fun validateDocumentType(
        packId: String,
        doc: DocumentTypeDefinition,
        seenTypes: MutableSet<String>
    ) {
        if (doc.typeId.isBlank() || doc.typeId.contains(':')) {
            throw PackValidationException("Invalid typeId '${doc.typeId}' in pack '$packId'.")
        }
        if (!seenTypes.add(doc.typeId)) {
            throw PackValidationException("Duplicate typeId '${doc.typeId}' in pack '$packId'.")
        }
        if (doc.category !in ALLOWED_DOCUMENT_CATEGORIES) {
            throw PackValidationException(
                "Invalid category '${doc.category}' for '$packId:${doc.typeId}'. Allowed: $ALLOWED_DOCUMENT_CATEGORIES."
            )
        }
        if (doc.extractionSchemaVersion < 1) {
            throw PackValidationException(
                "Invalid extractionSchemaVersion=${doc.extractionSchemaVersion} for '$packId:${doc.typeId}'."
            )
        }
        if (doc.searchAliases.any { it.isBlank() }) {
            throw PackValidationException(
                "Blank search alias in '$packId:${doc.typeId}'."
            )
        }
        if (doc.fields.any { it.searchIssuer && it.sensitive }) {
            throw PackValidationException(
                "Sensitive field cannot be a search issuer in '$packId:${doc.typeId}'."
            )
        }
        val seenFieldKeys = mutableSetOf<String>()
        doc.fields.forEach { field ->
            if (field.key.isBlank()) {
                throw PackValidationException("Empty field key in '$packId:${doc.typeId}'.")
            }
            if (!seenFieldKeys.add(field.key)) {
                throw PackValidationException(
                    "Duplicate field key '${field.key}' in '$packId:${doc.typeId}'."
                )
            }
            if (field.cardFaceSlot !in ALLOWED_CARD_FACE_SLOTS) {
                throw PackValidationException(
                    "Invalid cardFaceSlot '${field.cardFaceSlot}' for field '${field.key}' in '$packId:${doc.typeId}'."
                )
            }
            if (field.inputType !in ALLOWED_INPUT_TYPES) {
                throw PackValidationException(
                    "Invalid inputType '${field.inputType}' for field '${field.key}' in '$packId:${doc.typeId}'."
                )
            }
            if (field.scanAction != null && field.scanAction !in ALLOWED_FIELD_SCAN_ACTIONS) {
                throw PackValidationException(
                    "Invalid scanAction '${field.scanAction}' for field '${field.key}' in '$packId:${doc.typeId}'."
                )
            }
        }
    }
}
