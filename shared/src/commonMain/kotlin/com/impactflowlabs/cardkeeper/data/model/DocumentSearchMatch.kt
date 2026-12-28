package com.impactflowlabs.cardkeeper.data.model

/**
 * Lightweight row returned by the KARDS-308 FTS index. It carries only the metadata that the
 * search list renders, so a prefix search never decrypts full records or sensitive fields.
 */
data class DocumentSearchMatch(
    val id: String,
    val qualifiedTypeId: String,
    val category: String,
    val displayTitle: String,
    val folderName: String?,
    val frontImageRef: String?
)
