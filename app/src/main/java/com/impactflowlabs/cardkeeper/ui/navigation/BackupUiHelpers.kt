package com.impactflowlabs.cardkeeper.ui.navigation

import android.content.Context
import com.impactflowlabs.cardkeeper.data.backup.BackupUserException
import com.impactflowlabs.cardkeeper.pack.RegionPackParser
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Maps only typed [BackupUserException] failures to safe copy; other errors use [fallback]. */
internal fun userFacingBackupError(error: Throwable?, fallback: String): String =
    (error as? BackupUserException)?.failure?.userMessage ?: fallback

internal fun backupFileName(prefix: String): String {
    val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault()).format(Date())
    return "${prefix}_$timestamp.zip"
}

/** Resolves localized pack names from the bundled index instead of hardcoded per-pack labels. */
internal fun loadPackDisplayNames(context: Context, packIds: List<String>): Map<String, String> =
    runCatching {
        val raw = context.assets.open("packs/pack-index.json").bufferedReader().use { it.readText() }
        val localeTag = Locale.getDefault().toLanguageTag()
        RegionPackParser.parseIndex(raw).packs
            .filter { it.packId in packIds }
            .associate { it.packId to it.localizedDisplayName(localeTag) }
    }.getOrDefault(emptyMap())

internal fun isBackupOutputNonEmpty(
    context: Context,
    uri: android.net.Uri
): Boolean = runCatching {
    val fdLength = context.contentResolver.openAssetFileDescriptor(uri, "r")?.use { it.length } ?: -1L
    if (fdLength > 0L) {
        true
    } else if (fdLength == 0L) {
        false
    } else {
        context.contentResolver.openInputStream(uri)?.use { stream ->
            stream.read() >= 0
        } ?: false
    }
}.getOrDefault(false)
