package com.impactflowlabs.cardkeeper.worker

import android.content.Context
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
    val reminderDays: List<Int> = DEFAULT_REMINDER_DAYS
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
        badgeThresholdDays: Long = 30L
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
            if (daysRemaining.toInt() in entry.reminderDays) {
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

    private fun save(entries: List<ExpiryIndexEntry>) {
        prefs.edit().putString(KEY_ENTRIES, json.encodeToString(entries)).apply()
    }

    companion object {
        private const val PREFS_NAME = "kards_expiry_index"
        private const val KEY_ENTRIES = "entries_json"
    }
}
