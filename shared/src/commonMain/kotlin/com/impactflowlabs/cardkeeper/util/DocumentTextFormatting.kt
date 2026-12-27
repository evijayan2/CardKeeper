package com.impactflowlabs.cardkeeper.util

/** Exact document field keys that may hold an expiry date, in priority order. */
val EXPIRY_FIELD_KEYS: List<String> = listOf(
    "expiry_date",
    "date_of_expiry",
    "valid_until",
    "valid_till",
    "valid_to",
    "valid_through"
)

private val EXPIRY_FIELD_KEY_HINTS = listOf(
    "expir",
    "valid_until",
    "valid_till",
    "valid_to",
    "valid_through"
)

/**
 * Turns a `packId:type_slug` id into a title-cased human label
 * (for example `us:drivers_license` becomes "Drivers License").
 */
fun formatDocumentTypeLabel(qualifiedTypeId: String, fallback: String = ""): String =
    qualifiedTypeId.substringAfter(':')
        .split('_')
        .filter { it.isNotBlank() }
        .joinToString(" ") { part -> part.replaceFirstChar { it.uppercase() } }
        .ifBlank { fallback }

/**
 * True when a schema field key looks like an expiry date field. Callers also require
 * `inputType == "date"`; custom templates should prefer explicit `expiry` naming.
 */
fun isExpiryDateFieldKey(key: String): Boolean =
    EXPIRY_FIELD_KEY_HINTS.any { hint -> key.contains(hint, ignoreCase = true) }
