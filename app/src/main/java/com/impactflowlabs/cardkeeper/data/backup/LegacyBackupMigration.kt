package com.impactflowlabs.cardkeeper.data.backup

import com.impactflowlabs.cardkeeper.data.mapper.LegacyDocumentRecordConverter
import com.impactflowlabs.cardkeeper.data.model.BackupData
import com.impactflowlabs.cardkeeper.data.model.DocumentRecord
import com.impactflowlabs.cardkeeper.ui.viewmodel.parseExpiryDate
import com.impactflowlabs.cardkeeper.util.EXPIRY_FIELD_KEYS
import com.impactflowlabs.cardkeeper.util.KardsJson
import com.impactflowlabs.cardkeeper.worker.ExpiryIndexEntry
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.serialization.encodeToString

private val migrationJson = KardsJson

/**
 * Single source of truth for each legacy table's migrated id prefix and organization
 * assignment item type. Both record conversion and pre-clear id verification use this enum
 * so a changed kind string can never silently drop a row.
 */
internal enum class LegacyMigrationKind(val key: String, val assignmentType: String) {
    FINANCIAL("financial", "financial"),
    AADHAAR("aadhaar", "aadhar"),
    PAN("pan", "pancard"),
    PASSPORT("passport", "passport"),
    GREEN_CARD("greencard", "greencard"),
    IDENTITY("identity", "identity"),
    INSURANCE("insurance", "insurance"),
    GIFT_CARD("giftcard", "giftcard"),
    REWARDS("rewards", "rewards"),
    CUSTOM_CARD("customcard", "customcard");

    fun migratedId(legacyId: Int): String = "migrated:$key:$legacyId"
}

/** One legacy-table row paired with a converter to a standalone document record. */
internal class LegacyRowMigration(
    val kind: LegacyMigrationKind,
    val legacyId: Int,
    val convert: (timestampMs: Long) -> DocumentRecord
)

/** Lists every legacy-table row with its shared migration kind. */
internal fun BackupData.legacyRowMigrations(): List<LegacyRowMigration> = buildList {
    financialAccounts.forEach { account ->
        add(LegacyRowMigration(LegacyMigrationKind.FINANCIAL, account.id) {
            LegacyDocumentRecordConverter.fromFinancialAccount(account, it)
        })
    }
    aadharCards.forEach { card ->
        add(LegacyRowMigration(LegacyMigrationKind.AADHAAR, card.id) {
            LegacyDocumentRecordConverter.fromAadharCard(card, it)
        })
    }
    panCards.forEach { card ->
        add(LegacyRowMigration(LegacyMigrationKind.PAN, card.id) {
            LegacyDocumentRecordConverter.fromPanCard(card, it)
        })
    }
    passports.forEach { passport ->
        add(LegacyRowMigration(LegacyMigrationKind.PASSPORT, passport.id) {
            LegacyDocumentRecordConverter.fromPassport(passport, it)
        })
    }
    greenCards.forEach { card ->
        add(LegacyRowMigration(LegacyMigrationKind.GREEN_CARD, card.id) {
            LegacyDocumentRecordConverter.fromGreenCard(card, it)
        })
    }
    identityDocuments.forEach { document ->
        add(LegacyRowMigration(LegacyMigrationKind.IDENTITY, document.id) {
            LegacyDocumentRecordConverter.fromIdentityDocument(document, it)
        })
    }
    insuranceCards.forEach { card ->
        add(LegacyRowMigration(LegacyMigrationKind.INSURANCE, card.id) {
            LegacyDocumentRecordConverter.fromInsuranceCard(card, it)
        })
    }
    giftCards.forEach { card ->
        add(LegacyRowMigration(LegacyMigrationKind.GIFT_CARD, card.id) {
            LegacyDocumentRecordConverter.fromGiftCard(card, it)
        })
    }
    rewardCards.forEach { card ->
        add(LegacyRowMigration(LegacyMigrationKind.REWARDS, card.id) {
            LegacyDocumentRecordConverter.fromRewardCard(card, it)
        })
    }
    customCards.forEach { card ->
        add(LegacyRowMigration(LegacyMigrationKind.CUSTOM_CARD, card.id) {
            LegacyDocumentRecordConverter.fromCustomCard(card, it)
        })
    }
}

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
        data.legacyRowMigrations().forEach { row ->
            add(migrateRow(row.kind.key, row.kind.assignmentType, row.legacyId, row.convert))
        }
    }
    return migratedLegacyRows + dynamicRecords
}

private fun applyExpiry(record: DocumentRecord): DocumentRecord {
    if (record.expiryEpochMs != null) return record
    val fields = runCatching { record.fieldsMap() }.getOrDefault(emptyMap())
    val rawExpiry = EXPIRY_FIELD_KEYS.firstNotNullOfOrNull { key ->
        fields[key]?.takeIf { it.isNotBlank() }
    }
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
