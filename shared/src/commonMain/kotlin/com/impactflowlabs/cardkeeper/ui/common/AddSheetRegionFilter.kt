package com.impactflowlabs.cardkeeper.ui.common

import com.impactflowlabs.cardkeeper.pack.ResolvedDocumentType

/** One selectable region in the Add sheet filter. `packId == "global"` means Global Essentials. */
data class AddSheetPackChoice(
    val packId: String,
    val countryCode: String
) {
    /** Short label shown on the pill and on tiles, e.g. "IN". Falls back to the pack id. */
    val code: String get() = countryCode.ifBlank { packId.uppercase() }
}

/**
 * Returns the enabled country packs for the Add sheet filter (Global excluded),
 * sorted by country code. Packs with no document types are left out.
 */
fun addSheetPackChoices(
    enabledPackIds: Set<String>?,
    packDocumentTypes: List<ResolvedDocumentType>
): List<AddSheetPackChoice> {
    val activePacks = enabledPackIds?.plus("global")
    return packDocumentTypes
        .asSequence()
        .filter { it.packId != "global" && (activePacks == null || it.packId in activePacks) }
        .associate { it.packId to AddSheetPackChoice(it.packId, it.countryCode) }
        .values
        .sortedBy { it.code }
}

/**
 * Picks the default region for the Add sheet: the device country pack when it is enabled,
 * otherwise Global. Returns null when no country pack is enabled (show everything).
 */
fun defaultAddSheetPackId(
    choices: List<AddSheetPackChoice>,
    localeTag: String
): String? {
    if (choices.isEmpty()) return null
    val region = localeTag.substringAfter('-', "").substringBefore('-').uppercase()
    return choices.firstOrNull { it.countryCode.equals(region, ignoreCase = true) }?.packId
        ?: "global"
}

/** Emoji flag for an ISO 3166-1 alpha-2 code ("IN" -> 🇮🇳). Returns "" for unknown codes. */
fun countryFlagEmoji(countryCode: String): String {
    val code = countryCode.trim().uppercase()
    if (code.length != 2 || code.any { it !in 'A'..'Z' }) return ""
    return buildString {
        code.forEach { letter ->
            val cp = 0x1F1E6 + (letter - 'A')
            append((0xD800 + ((cp - 0x10000) shr 10)).toChar())
            append((0xDC00 + ((cp - 0x10000) and 0x3FF)).toChar())
        }
    }
}

/** Small tag shown on an Add sheet tile, e.g. "🇮🇳 IN". Global items get the globe icon. */
fun AddSheetItem.regionTag(): String {
    val packId = requiredPacks.firstOrNull() ?: "global"
    if (packId == "global") return "\uD83C\uDF10"
    val code = countryCode.ifBlank { packId.uppercase() }
    val flag = countryFlagEmoji(countryCode)
    return if (flag.isEmpty()) code else "$flag $code"
}
