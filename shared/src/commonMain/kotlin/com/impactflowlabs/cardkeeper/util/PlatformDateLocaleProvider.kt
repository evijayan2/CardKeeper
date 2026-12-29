package com.impactflowlabs.cardkeeper.util

/** Day/month/year ordering used when formatting or parsing locale-sensitive numeric dates. */
enum class DateOrder {
    DMY,
    MDY,
    YMD
}

/**
 * KMP locale date provider resolved dynamically on every call (never cached in a static singleton).
 */
expect object PlatformDateLocaleProvider {
    fun currentLocaleTag(): String
    fun currentDateOrder(): DateOrder
    fun currentDatePattern(): String
}

/** Maps a BCP-47/Java locale tag (including legacy `in_IN`) to its numeric [DateOrder]. */
fun dateOrderForLocale(localeTag: String): DateOrder {
    val normalized = localeTag.trim().replace('_', '-').lowercase()
    val parts = normalized.split('-')
    val lang = parts.firstOrNull().orEmpty()
    val region = parts.getOrNull(1).orEmpty()

    return when {
        lang in setOf("ja", "zh", "ko", "hu") || region in setOf("jp", "cn", "kr", "tw", "hk") -> DateOrder.YMD
        region == "us" || (lang == "en" && region == "ph") -> DateOrder.MDY
        else -> DateOrder.DMY // Includes en_IN, hi_IN, legacy in_IN, en_GB, de_DE, fr_FR, etc.
    }
}

/** Maps a BCP-47/Java locale tag to its display date pattern with localized separator. */
fun displayPatternForLocale(localeTag: String): String {
    val normalized = localeTag.trim().replace('_', '-').lowercase()
    val lang = normalized.substringBefore('-')
    return when {
        lang == "de" || lang == "ru" || lang == "pl" -> "dd.MM.yyyy"
        else -> when (dateOrderForLocale(normalized)) {
            DateOrder.MDY -> "MM/dd/yyyy"
            DateOrder.YMD -> "yyyy/MM/dd"
            DateOrder.DMY -> "dd/MM/yyyy"
        }
    }
}
