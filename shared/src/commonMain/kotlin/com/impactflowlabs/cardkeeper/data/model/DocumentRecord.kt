package com.impactflowlabs.cardkeeper.data.model

import com.impactflowlabs.cardkeeper.pack.ALLOWED_DOCUMENT_CATEGORIES
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/** True for standalone records owned by the vault; false for derived `legacy:*` mirrors. */
fun DocumentRecord.isStandaloneRecord(): Boolean = !id.startsWith("legacy:")

/**
 * Generic encrypted document record storing arbitrary regional or custom schemas.
 * [category] is strictly constrained to the 4 immutable top-level categories.
 */
@Serializable
data class DocumentRecord(
    val id: String,
    val profileId: String = DEFAULT_PROFILE_ID,
    val qualifiedTypeId: String,
    val packId: String,
    val category: String,
    val displayTitle: String,
    val fieldsJson: String,
    val barcodePayload: String? = null,
    val barcodeFormat: String? = null,
    val expiryEpochMs: Long? = null,
    val reminderDaysJson: String? = null,
    val frontImageRef: String? = null,
    val backImageRef: String? = null,
    val extraImageRefsJson: String? = null,
    val schemaSnapshotJson: String? = null,
    val folderName: String? = null,
    val tagsJson: String? = null,
    val isPinned: Boolean = false,
    val createdAt: Long,
    val updatedAt: Long
) {
    init {
        require(category in ALLOWED_DOCUMENT_CATEGORIES) {
            "Invalid document category '$category'. Allowed: $ALLOWED_DOCUMENT_CATEGORIES"
        }
        require(profileId.isNotBlank()) { "profileId must not be blank" }
        require(qualifiedTypeId.contains(':')) {
            "qualifiedTypeId '$qualifiedTypeId' must use 'packId:typeId' format"
        }
    }

    /** Decodes [fieldsJson] into a string key-value map. */
    fun fieldsMap(): Map<String, String> =
        if (fieldsJson.isBlank()) emptyMap()
        else json.decodeFromString(fieldsJson)

    /** Decodes [extraImageRefsJson] into non-blank encrypted image paths, defaulting to empty on malformed input. */
    fun extraImageRefs(): List<String> {
        val raw = extraImageRefsJson?.takeIf { it.isNotBlank() } ?: return emptyList()
        return runCatching { json.decodeFromString<List<String>>(raw) }
            .getOrDefault(emptyList())
            .filter { it.isNotBlank() }
    }

    companion object {
        const val DEFAULT_PROFILE_ID: String = "self"
        private val json = Json { ignoreUnknownKeys = true }

        /** Encodes a map of field values to JSON, omitting null/blank values when desired. */
        fun encodeFields(fields: Map<String, String?>): String =
            json.encodeToString(fields.filterValues { !it.isNullOrBlank() }.mapValues { it.value!! })

        /** Encodes non-blank extra page image paths to JSON, or `null` when empty. */
        fun encodeExtraImageRefs(paths: List<String>): String? {
            val clean = paths.filter { it.isNotBlank() }
            return clean.takeIf { it.isNotEmpty() }?.let { json.encodeToString(it) }
        }
    }
}
