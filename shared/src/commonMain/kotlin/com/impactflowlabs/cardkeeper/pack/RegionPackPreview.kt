package com.impactflowlabs.cardkeeper.pack

/**
 * Pure preview summary for a single field inside an inactive Region Pack (KARDS-306).
 */
data class FieldPreview(
    val key: String,
    val label: String,
    val sensitive: Boolean,
    val required: Boolean
)

/**
 * Pure preview summary for one document type inside an inactive Region Pack (KARDS-306).
 */
data class DocumentTypePreview(
    val qualifiedTypeId: String,
    val displayName: String,
    val category: String,
    val captureModes: List<String>,
    val supportedScans: List<String>,
    val fields: List<FieldPreview>,
    val isDegraded: Boolean,
    val degradationReason: String? = null
)

/**
 * UI-ready preview model for an inactive Region Pack catalog entry (KARDS-306).
 * Contains metadata and field labels only — never any user data or currency strings.
 */
data class RegionPackPreview(
    val packId: String,
    val displayName: String,
    val countryCode: String,
    val version: String,
    val documents: List<DocumentTypePreview>,
    val failureReason: String? = null
) {
    /** True when the pack failed to load cleanly and has no previewable document types. */
    val isUnavailable: Boolean get() = failureReason != null && documents.isEmpty()
}

/**
 * Builds a [RegionPackPreview] for a non-`global` [pack] from a loaded [RegionPackRegistry].
 *
 * Returns `null` for the immutable `global` pack. Filters explicitly by [PackIndexEntry.packId]
 * because `loadBundledPackRegistry` always merges `global` alongside the requested pack.
 */
fun buildRegionPackPreview(
    pack: PackIndexEntry,
    registry: RegionPackRegistry?,
    localeTag: String = "en"
): RegionPackPreview? {
    if (pack.packId == "global") return null

    val failureReason = when {
        registry == null -> "Unable to read this pack preview right now."
        else -> registry.failures.firstOrNull { it.packId == pack.packId }?.reason
    }

    val documents = registry
        ?.getByPack(pack.packId)
        .orEmpty()
        .map { resolved -> resolved.toPreview(localeTag) }

    return RegionPackPreview(
        packId = pack.packId,
        displayName = pack.localizedDisplayName(localeTag),
        countryCode = pack.countryCode,
        version = pack.version,
        documents = documents,
        failureReason = failureReason ?: if (documents.isEmpty()) {
            "No document types are available to preview in this pack."
        } else {
            null
        }
    )
}

/** Maps a [ResolvedDocumentType] into its [DocumentTypePreview] summary. */
private fun ResolvedDocumentType.toPreview(localeTag: String): DocumentTypePreview =
    DocumentTypePreview(
        qualifiedTypeId = qualifiedTypeId,
        displayName = localizedDisplayName(localeTag).trim(),
        category = definition.category,
        captureModes = effectiveCaptureModes,
        supportedScans = effectiveSupportedScans,
        fields = orderedFields().map { field ->
            FieldPreview(
                key = field.key,
                label = field.localizedLabel(localeTag).trim().ifBlank { field.key },
                sensitive = field.sensitive,
                required = field.required
            )
        },
        isDegraded = isDegraded,
        degradationReason = degradationReason
    )

/** Formats one of the 4 fixed top-level category slugs for display. */
fun formatPreviewCategoryLabel(category: String): String =
    category.trim().lowercase().replaceFirstChar { it.uppercase() }

/** Formats a declarative capture or scan mode slug (for example `pdf417` -> `PDF417`). */
fun formatPreviewModeLabel(mode: String): String = when (val normalized = mode.trim().lowercase()) {
    "pdf417", "aamva_pdf417" -> "PDF417"
    "qr", "aadhaar_secure_qr" -> "QR"
    "mrz", "icao_mrz" -> "MRZ"
    "nfc", "nfc_emv" -> "NFC"
    "ocr", "mlkit_text" -> "OCR"
    "photo" -> "Photo"
    "barcode", "barcode_passthrough" -> "Barcode"
    "manual" -> "Manual"
    else -> normalized
        .split('_')
        .filter { it.isNotBlank() }
        .joinToString(" ") { part -> part.replaceFirstChar { it.uppercase() } }
}

/** Returns a concise deduplicated summary of scan and capture modes for a document preview. */
fun DocumentTypePreview.modeSummary(): String {
    val rawModes = (supportedScans + captureModes)
        .map { formatPreviewModeLabel(it) }
        .filter { it.isNotBlank() }
        .distinct()
    return rawModes.joinToString(" · ")
}
