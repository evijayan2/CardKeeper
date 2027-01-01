package com.impactflowlabs.cardkeeper.worker

import android.content.Context
import com.impactflowlabs.cardkeeper.data.model.DocumentRecord
import com.impactflowlabs.cardkeeper.pack.RegionPackParser
import com.impactflowlabs.cardkeeper.util.KardsJson
import com.impactflowlabs.cardkeeper.util.formatDocumentTypeLabel
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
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
    val hasCustomReminderDays: Boolean = false,
    /** Reminder tier (days-before-expiry threshold) already delivered to the user. */
    val lastNotifiedThresholdDays: Int? = null
) {
    companion object {
        val DEFAULT_REMINDER_DAYS: List<Int> = listOf(30, 7, 1, 0)
    }
}

data class DueReminder(
    val label: String,
    val daysRemaining: Long
)

data class ExpiryEvaluation(
    val dueMessages: List<String>,
    val badgeCount: Int,
    /** Document ids whose reminder message was emitted, mapped to the tier to persist after posting. */
    val dueThresholdByDocumentId: Map<String, Int> = emptyMap(),
    /** Structured due reminders so callers can format localized notification text. */
    val dueReminders: List<DueReminder> = emptyList(),
    /** Due document with the fewest days remaining, used for the notification tap target. */
    val primaryDueDocumentId: String? = null
)

/**
 * Pure evaluator converting zero-PII [ExpiryIndexEntry] items into safe notification messages.
 *
 * Reminder days act as thresholds rather than exact-day matches: a card inside the user's
 * earliest reminder window (for example 34 days left with a first reminder at 40 days) is
 * notified once for that tier, then again when it crosses the next tier. This catches up
 * reminders missed because a card was added or the schedule changed mid-window.
 */
object ExpiryReminderEvaluator {
    fun evaluate(
        entries: List<ExpiryIndexEntry>,
        today: LocalDate,
        badgeThresholdDays: Long = 30L,
        globalReminderDays: List<Int>? = null
    ): ExpiryEvaluation {
        val dueMessages = mutableListOf<String>()
        val dueReminders = mutableListOf<DueReminder>()
        val dueThresholds = mutableMapOf<String, Int>()
        var badgeCount = 0
        var primaryDueDocumentId: String? = null
        var soonestDueDays = Long.MAX_VALUE

        for (entry in entries) {
            val expiryDate = Instant.ofEpochMilli(entry.expiryEpochMs)
                .atZone(ZoneOffset.UTC)
                .toLocalDate()
            val daysRemaining = ChronoUnit.DAYS.between(today, expiryDate)

            // Older index entries persisted the default schedule and flagged it as custom;
            // treat that sentinel as "follow the user's global Settings schedule".
            val usesCustomSchedule = entry.hasCustomReminderDays &&
                entry.reminderDays != ExpiryIndexEntry.DEFAULT_REMINDER_DAYS
            val effectiveReminderDays = if (usesCustomSchedule || globalReminderDays == null) {
                entry.reminderDays
            } else {
                globalReminderDays
            }
            // Always include 0 so expiry-day still produces a final "expires TODAY" tier.
            val thresholds = (effectiveReminderDays.filter { it >= 0 } + 0)
                .distinct()
                .sorted()
            val effectiveWindow = maxOf(badgeThresholdDays, (thresholds.lastOrNull() ?: 0).toLong())

            if (daysRemaining in 0..effectiveWindow) {
                badgeCount++
            }
            if (daysRemaining < 0) continue

            val currentTier = thresholds.firstOrNull { daysRemaining <= it } ?: continue
            if (entry.lastNotifiedThresholdDays == currentTier) continue

            val safeLabel = entry.displayLabel.trim().ifBlank { "Document" }
            val message = when (daysRemaining) {
                0L -> "$safeLabel expires TODAY"
                1L -> "$safeLabel expires in 1 day"
                else -> "$safeLabel expires in $daysRemaining days"
            }
            dueMessages.add(message)
            dueReminders.add(DueReminder(label = safeLabel, daysRemaining = daysRemaining))
            dueThresholds[entry.documentId] = currentTier
            if (daysRemaining < soonestDueDays) {
                soonestDueDays = daysRemaining
                primaryDueDocumentId = entry.documentId
            }
        }
        return ExpiryEvaluation(
            dueMessages = dueMessages,
            badgeCount = badgeCount,
            dueThresholdByDocumentId = dueThresholds,
            dueReminders = dueReminders,
            primaryDueDocumentId = primaryDueDocumentId
        )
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
    val slugLabel = formatDocumentTypeLabel(record.qualifiedTypeId, fallback = "Document")
    val safeLabel = overrideDisplayLabel?.trim()?.takeIf { it.isNotEmpty() }
        ?: snapshotLabel
        ?: slugLabel
    val customReminderDays = record.reminderDaysJson
        ?.takeIf { it.isNotBlank() }
        ?.let { raw -> runCatching { KardsJson.decodeFromString<List<Int>>(raw) }.getOrNull() }
        ?.takeIf { it.isNotEmpty() }
    // Rows saved before the global schedule was applied still carry the default list in
    // reminderDaysJson; treat that sentinel as "use the user's Settings schedule".
    val hasCustomReminderDays = customReminderDays != null &&
        customReminderDays != ExpiryIndexEntry.DEFAULT_REMINDER_DAYS
    return ExpiryIndexEntry(
        documentId = record.id,
        packId = record.packId,
        displayLabel = safeLabel,
        expiryEpochMs = expiryEpochMs,
        reminderDays = customReminderDays ?: ExpiryIndexEntry.DEFAULT_REMINDER_DAYS,
        hasCustomReminderDays = hasCustomReminderDays
    )
}

/**
 * Lightweight local store for [ExpiryIndexEntry] items accessible after process death
 * without requiring `KeyManager.cachedPassphrase` or opening SQLCipher.
 */
class ExpiryIndexStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun getAll(): List<ExpiryIndexEntry> {
        val raw = prefs.getString(KEY_ENTRIES, null) ?: return emptyList()
        return try {
            KardsJson.decodeFromString<List<ExpiryIndexEntry>>(raw)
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
        prefs.edit().putString(KEY_ENTRIES, KardsJson.encodeToString(entries)).apply()
    }

    companion object {
        private const val PREFS_NAME = "kards_expiry_index"
        private const val KEY_ENTRIES = "entries_json"
    }
}
