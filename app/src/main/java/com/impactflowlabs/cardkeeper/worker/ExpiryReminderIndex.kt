package com.impactflowlabs.cardkeeper.worker

import android.content.Context
import com.impactflowlabs.cardkeeper.data.model.DocumentRecord
import com.impactflowlabs.cardkeeper.pack.RegionPackParser
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.temporal.ChronoUnit

/**
 * Zero-PII expiry schedule entry readable without unlocking SQLCipher.
 * Must NEVER store document numbers, holder names, institution names, or sensitive values.
 */
@Serializable
data class ExpiryIndexEntry(
    val documentId: String,
    val packId: String,
    val displayLabel: String,
    val expiryEpochMs: Long,
    val reminderDays: List<Int> = DEFAULT_REMINDER_DAYS,
    val hasCustomReminderDays: Boolean = false
) {
    companion object {
        val DEFAULT_REMINDER_DAYS: List<Int> = listOf(30, 7, 1, 0)
    }
}

data class ExpiryEvaluation(
    val dueMessages: List<String>,
    val badgeCount: Int
)

/**
 * Pure evaluator converting zero-PII [ExpiryIndexEntry] items into safe notification messages.
 */
object ExpiryReminderEvaluator {
    fun evaluate(
        entries: List<ExpiryIndexEntry>,
        today: LocalDate,
        badgeThresholdDays: Long = 30L,
        globalReminderDays: List<Int>? = null
    ): ExpiryEvaluation {
        val dueMessages = mutableListOf<String>()
        var badgeCount = 0

        for (entry in entries) {
            val expiryDate = Instant.ofEpochMilli(entry.expiryEpochMs)
                .atZone(ZoneOffset.UTC)
                .toLocalDate()
            val daysRemaining = ChronoUnit.DAYS.between(today, expiryDate)

            if (daysRemaining in 0..badgeThresholdDays) {
                badgeCount++
            }
            val effectiveReminderDays = if (entry.hasCustomReminderDays || globalReminderDays == null) {
                entry.reminderDays
            } else {
                globalReminderDays
            }
            if (daysRemaining.toInt() in effectiveReminderDays) {
                val safeLabel = entry.displayLabel.trim().ifBlank { "Document" }
                val message = when (daysRemaining) {
                    0L -> "$safeLabel expires TODAY"
                    1L -> "$safeLabel expires in 1 day"
                    else -> "$safeLabel expires in $daysRemaining days"
                }
                dueMessages.add(message)
            }
        }
        return ExpiryEvaluation(dueMessages = dueMessages, badgeCount = badgeCount)
    }
}

/**
 * Derives a strictly zero-PII [ExpiryIndexEntry] for [record], or `null` when it has no expiry timestamp.
 * Uses only the document type label (from [overrideDisplayLabel], `schemaSnapshotJson.displayName`,
 * or formatted `qualifiedTypeId` slug) — NEVER `record.displayTitle` or any field values.
 */
fun buildZeroPiiExpiryEntry(
    record: DocumentRecord,
    overrideDisplayLabel: String? = null
): ExpiryIndexEntry? {
    val expiryEpochMs = record.expiryEpochMs ?: return null
    val json = Json { ignoreUnknownKeys = true }
    val snapshotLabel = record.schemaSnapshotJson
        ?.takeIf { it.isNotBlank() }
        ?.let { raw ->
            runCatching {
                val definition = RegionPackParser.parseSchemaSnapshot(
                    packId = record.packId,
                    qualifiedTypeId = record.qualifiedTypeId,
                    rawJson = raw
                )
                definition.displayName.takeIf { definition.category == record.category }
            }.getOrNull()
        }
        ?.trim()
        ?.takeIf { it.isNotEmpty() }
    val slugLabel = record.qualifiedTypeId
        .substringAfter(':')
        .split('_')
        .filter { it.isNotBlank() }
        .joinToString(" ") { part -> part.replaceFirstChar { it.uppercase() } }
        .ifBlank { "Document" }
    val safeLabel = overrideDisplayLabel?.trim()?.takeIf { it.isNotEmpty() }
        ?: snapshotLabel
        ?: slugLabel
    val customReminderDays = record.reminderDaysJson
        ?.takeIf { it.isNotBlank() }
        ?.let { raw -> runCatching { json.decodeFromString<List<Int>>(raw) }.getOrNull() }
        ?.takeIf { it.isNotEmpty() }
    return ExpiryIndexEntry(
        documentId = record.id,
        packId = record.packId,
        displayLabel = safeLabel,
        expiryEpochMs = expiryEpochMs,
        reminderDays = customReminderDays ?: ExpiryIndexEntry.DEFAULT_REMINDER_DAYS,
        hasCustomReminderDays = customReminderDays != null
    )
}

/**
 * Lightweight local store for [ExpiryIndexEntry] items accessible after process death
 * without requiring `KeyManager.cachedPassphrase` or opening SQLCipher.
 */
class ExpiryIndexStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val json = Json { ignoreUnknownKeys = true }

    fun getAll(): List<ExpiryIndexEntry> {
        val raw = prefs.getString(KEY_ENTRIES, null) ?: return emptyList()
        return try {
            json.decodeFromString<List<ExpiryIndexEntry>>(raw)
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun upsert(entry: ExpiryIndexEntry) {
        val updated = getAll().filterNot { it.documentId == entry.documentId } + entry
        save(updated)
    }

    fun removeByDocumentId(documentId: String) {
        save(getAll().filterNot { it.documentId == documentId })
    }

    fun removeByPackId(packId: String) {
        save(getAll().filterNot { it.packId == packId })
    }

    fun clear() {
        prefs.edit().remove(KEY_ENTRIES).apply()
    }

    /** Replaces the entire zero-PII expiry index (used for atomic restore rollback). */
    internal fun replaceAll(entries: List<ExpiryIndexEntry>) {
        save(entries)
    }

    private fun save(entries: List<ExpiryIndexEntry>) {
        prefs.edit().putString(KEY_ENTRIES, json.encodeToString(entries)).apply()
    }

    companion object {
        private const val PREFS_NAME = "kards_expiry_index"
        private const val KEY_ENTRIES = "entries_json"
    }
}
