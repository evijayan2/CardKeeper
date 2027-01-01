package com.impactflowlabs.cardkeeper.ui.settings

import androidx.compose.runtime.Composable
import kards.shared.generated.resources.Res
import kards.shared.generated.resources.set_language_english
import kards.shared.generated.resources.set_language_hindi
import kards.shared.generated.resources.set_language_tamil
import org.jetbrains.compose.resources.stringResource

/** Selection tag for following the device language. */
internal const val SYSTEM_LANGUAGE_TAG = "system"

/**
 * Builds the dropdown tags in display order: "system" first, then each supported
 * language tag (trimmed, lowercase, duplicates removed) in config order.
 */
internal fun languageDropdownTags(supportedTags: List<String>): List<String> {
    val languages = supportedTags
        .map { it.trim().lowercase() }
        .filter { it.isNotEmpty() && it != SYSTEM_LANGUAGE_TAG }
        .distinct()
    return listOf(SYSTEM_LANGUAGE_TAG) + languages
}

/**
 * Label for a language tag: the shared string for known languages,
 * otherwise the tag in uppercase so new locales_config entries still render.
 */
@Composable
internal fun languageOptionLabel(tag: String): String = when (tag) {
    "en" -> stringResource(Res.string.set_language_english)
    "hi" -> stringResource(Res.string.set_language_hindi)
    "ta" -> stringResource(Res.string.set_language_tamil)
    else -> tag.uppercase()
}
