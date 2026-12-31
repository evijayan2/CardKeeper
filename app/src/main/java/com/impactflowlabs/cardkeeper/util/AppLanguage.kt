package com.impactflowlabs.cardkeeper.util

import android.content.Context
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.ConfigurationCompat
import androidx.core.os.LocaleListCompat
import com.impactflowlabs.cardkeeper.R
import org.xmlpull.v1.XmlPullParser

/**
 * Per-app language control built on AppCompatDelegate.
 * "system" follows the device language; other values come from res/xml/locales_config.xml.
 */
object AppLanguage {
    const val SYSTEM = "system"

    private const val ANDROID_NS = "http://schemas.android.com/apk/res/android"

    /** Supported selection values (system + languages declared in locales_config.xml). */
    fun supportedTags(context: Context): List<String> = listOf(SYSTEM) + readLocaleConfig(context)

    /** Maps a tag to the supported list, or to "system" when unknown. */
    fun normalize(tag: String?, supportedTags: Collection<String>): String {
        val value = tag?.trim()?.lowercase().orEmpty()
        return if (value in supportedTags) value else SYSTEM
    }

    fun normalize(context: Context, tag: String?): String = normalize(tag, supportedTags(context))

    /** Active locale tag for localized pack data: chosen app language, or device language for "system". */
    fun effectiveLocaleTag(context: Context): String {
        val locales = ConfigurationCompat.getLocales(context.resources.configuration)
        val tags = (0 until locales.size()).mapNotNull { index -> locales[index]?.toLanguageTag() }
        return localeTagFor(tags)
    }

    /** Returns the first usable language tag, or "en" when the list is empty. */
    fun localeTagFor(languageTags: List<String>): String =
        languageTags.firstOrNull { it.isNotBlank() }?.trim() ?: "en"

    /** Current per-app language tag, or "system" when no override is set. */
    fun currentTag(context: Context): String {
        val locales = AppCompatDelegate.getApplicationLocales()
        if (locales.isEmpty) return SYSTEM
        return normalize(context, locales.toLanguageTags().substringBefore(',').substringBefore('-'))
    }

    /** Applies the chosen language and lets AppCompat save and recreate screens. */
    fun apply(context: Context, tag: String) {
        val normalized = normalize(context, tag)
        val locales = if (normalized == SYSTEM) {
            LocaleListCompat.getEmptyLocaleList()
        } else {
            LocaleListCompat.forLanguageTags(normalized)
        }
        if (AppCompatDelegate.getApplicationLocales() != locales) {
            AppCompatDelegate.setApplicationLocales(locales)
        }
    }

    private fun readLocaleConfig(context: Context): List<String> = runCatching {
        val parser = context.resources.getXml(R.xml.locales_config)
        val tags = mutableListOf<String>()
        try {
            var event = parser.eventType
            while (event != XmlPullParser.END_DOCUMENT) {
                if (event == XmlPullParser.START_TAG && parser.name == "locale") {
                    val name = parser.getAttributeValue(ANDROID_NS, "name")
                    if (!name.isNullOrBlank() && name.trim().lowercase() != SYSTEM) {
                        tags += name.trim().lowercase()
                    }
                }
                event = parser.next()
            }
        } finally {
            parser.close()
        }
        tags.distinct()
    }.getOrDefault(emptyList())
}
