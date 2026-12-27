package com.impactflowlabs.cardkeeper.data.backup

import com.impactflowlabs.cardkeeper.data.mapper.LegacyDocumentRecordConverter
import com.impactflowlabs.cardkeeper.data.model.BackupData
import com.impactflowlabs.cardkeeper.data.model.DocumentRecord
import com.impactflowlabs.cardkeeper.ui.viewmodel.parseExpiryDate
import com.impactflowlabs.cardkeeper.worker.ExpiryIndexEntry
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

private val migrationJson = Json { encodeDefaults = true }

/**
 * Converts every legacy-table row in an imported v1 backup into a standalone new-format
 * [DocumentRecord], carrying folder and tag metadata from [BackupData.organizationAssignments]
 * and keeping existing non-legacy document records.
 *
 * Legacy rows are re-keyed away from the reserved `legacy:` mirror prefix so the restored
 * cards become first-class records that regular backup/export flows include.
 */
internal fun migrateLegacyBackupToDocumentRecords(
    data: BackupData,
    fallbackTimestampMs: Long = System.currentTimeMillis()
): List<DocumentRecord> {
    val timestampMs = data.timestamp.takeIf { it > 0L } ?: fallbackTimestampMs
    val assignments = data.organizationAssignments.associateBy { it.itemType to it.itemId }
    val dynamicRecords = data.documentRecords.filterNot { it.id.startsWith("legacy:") }
    val usedIds = dynamicRecords.mapTo(mutableSetOf()) { it.id }

    fun nextMigratedId(kind: String, legacyId: Int): String {
        val base = "migrated:$kind:$legacyId"
        if (usedIds.add(base)) return base
        var suffix = 1
        while (true) {
            val candidate = "$base:$suffix"
            if (usedIds.add(candidate)) return candidate
            suffix += 1
        }
    }

    fun migrateRow(
        kind: String,
        assignmentType: String,
        legacyId: Int,
        convert: (Long) -> DocumentRecord
    ): DocumentRecord {
        val base = applyExpiry(convert(timestampMs).copy(id = nextMigratedId(kind, legacyId)))
        val assignment = assignments[assignmentType to legacyId] ?: return base
        val folder = assignment.folderName?.trim()?.takeIf { it.isNotBlank() }
        val tags = assignment.tags.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        return base.copy(
            folderName = folder ?: base.folderName,
            tagsJson = tags.takeIf { it.isNotEmpty() }?.let { migrationJson.encodeToString(it) } ?: base.tagsJson
        )
    }

    val migratedLegacyRows = buildList {
        data.financialAccounts.forEach { account ->
            add(migrateRow("financial", "financial", account.id) {
                LegacyDocumentRecordConverter.fromFinancialAccount(account, it)
            })
        }
        data.aadharCards.forEach { card ->
            add(migrateRow("aadhaar", "aadhar", card.id) {
                LegacyDocumentRecordConverter.fromAadharCard(card, it)
            })
        }
        data.panCards.forEach { card ->
            add(migrateRow("pan", "pancard", card.id) {
                LegacyDocumentRecordConverter.fromPanCard(card, it)
            })
        }
        data.passports.forEach { passport ->
            add(migrateRow("passport", "passport", passport.id) {
                LegacyDocumentRecordConverter.fromPassport(passport, it)
            })
        }
        data.greenCards.forEach { card ->
            add(migrateRow("greencard", "greencard", card.id) {
                LegacyDocumentRecordConverter.fromGreenCard(card, it)
            })
        }
        data.identityDocuments.forEach { document ->
            add(migrateRow("identity", "identity", document.id) {
                LegacyDocumentRecordConverter.fromIdentityDocument(document, it)
            })
        }
        data.insuranceCards.forEach { card ->
            add(migrateRow("insurance", "insurance", card.id) {
                LegacyDocumentRecordConverter.fromInsuranceCard(card, it)
            })
        }
        data.giftCards.forEach { card ->
            add(migrateRow("giftcard", "giftcard", card.id) {
                LegacyDocumentRecordConverter.fromGiftCard(card, it)
            })
        }
        data.rewardCards.forEach { card ->
            add(migrateRow("rewards", "rewards", card.id) {
                LegacyDocumentRecordConverter.fromRewardCard(card, it)
            })
        }
        data.customCards.forEach { card ->
            add(migrateRow("customcard", "customcard", card.id) {
                LegacyDocumentRecordConverter.fromCustomCard(card, it)
            })
        }
    }
    return migratedLegacyRows + dynamicRecords
}

private fun applyExpiry(record: DocumentRecord): DocumentRecord {
    if (record.expiryEpochMs != null) return record
    val fields = runCatching { record.fieldsMap() }.getOrDefault(emptyMap())
    val rawExpiry = listOf(
        "expiry_date",
        "date_of_expiry",
        "valid_until",
        "valid_till",
        "valid_to",
        "valid_through"
    ).firstNotNullOfOrNull { key -> fields[key]?.takeIf { it.isNotBlank() } }
        ?: return record
    val expiryEpochMs = parseExpiryDate(rawExpiry)
        ?.atStartOfDayIn(TimeZone.UTC)
        ?.toEpochMilliseconds()
        ?: return record
    return record.copy(
        expiryEpochMs = expiryEpochMs,
        reminderDaysJson = record.reminderDaysJson
            ?: migrationJson.encodeToString(ExpiryIndexEntry.DEFAULT_REMINDER_DAYS)
    )
}
