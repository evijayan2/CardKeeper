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

/** Baseline "expiring soon" window when the user has not configured a longer reminder lead time. */
const val DEFAULT_EXPIRING_SOON_DAYS: Int = 30

/** Baseline upper bound for the dashboard's "Later" bucket (documents beyond this are omitted). */
const val DEFAULT_EXPIRY_LATER_DAYS: Int = 90

/**
 * Effective "expiring soon" window derived from the user's reminder schedule (days before expiry).
 * Never shrinks below [DEFAULT_EXPIRING_SOON_DAYS], but extends when the user asks for an earlier
 * first reminder — e.g. a first reminder at 40 days makes a 34-day card "expiring soon" in the
 * Home banner, the Expirations dashboard, and the daily reminder worker.
 */
fun expiringSoonWindowDays(reminderDays: List<Int>): Int {
    val maxReminder = reminderDays.filter { it >= 0 }.maxOrNull() ?: 0
    return maxOf(DEFAULT_EXPIRING_SOON_DAYS, maxReminder)
}
