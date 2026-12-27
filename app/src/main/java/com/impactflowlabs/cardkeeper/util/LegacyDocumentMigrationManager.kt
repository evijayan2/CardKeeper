package com.impactflowlabs.cardkeeper.util

import android.util.Log
import com.impactflowlabs.cardkeeper.BuildConfig
import com.impactflowlabs.cardkeeper.data.mapper.LegacyDocumentRecordConverter
import com.impactflowlabs.cardkeeper.data.repository.AadharCardRepository
import com.impactflowlabs.cardkeeper.data.repository.CustomCardRepository
import com.impactflowlabs.cardkeeper.data.repository.DocumentRecordRepository
import com.impactflowlabs.cardkeeper.data.repository.FinancialRepository
import com.impactflowlabs.cardkeeper.data.repository.GiftCardRepository
import com.impactflowlabs.cardkeeper.data.repository.GreenCardRepository
import com.impactflowlabs.cardkeeper.data.repository.IdentityRepository
import com.impactflowlabs.cardkeeper.data.repository.InsuranceCardRepository
import com.impactflowlabs.cardkeeper.data.repository.PanCardRepository
import com.impactflowlabs.cardkeeper.data.repository.PassportRepository
import com.impactflowlabs.cardkeeper.data.repository.RewardCardRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Idempotently migrates records from the 10 legacy tables into the generic encrypted
 * `document_records` table (`KARDS-217`).
 *
 * Uses deterministic IDs (`legacy:<type>:<id>`) so repeated runs never create duplicates.
 * Debug logging (gated by [BuildConfig.DEBUG]) records only counts and elapsed ms — zero PII.
 */
class LegacyDocumentMigrationManager(
    private val financialRepository: FinancialRepository,
    private val identityRepository: IdentityRepository,
    private val passportRepository: PassportRepository,
    private val greenCardRepository: GreenCardRepository,
    private val aadharCardRepository: AadharCardRepository,
    private val insuranceCardRepository: InsuranceCardRepository,
    private val giftCardRepository: GiftCardRepository,
    private val panCardRepository: PanCardRepository,
    private val rewardCardRepository: RewardCardRepository,
    private val customCardRepository: CustomCardRepository,
    private val documentRecordRepository: DocumentRecordRepository,
    private val migrationMutex: Mutex = Mutex()
) {

    /**
     * Runs the migration on [Dispatchers.IO] and returns the number of legacy rows upserted.
     * Serialized with image migration, export, and backup restore through the shared
     * [migrationMutex] so concurrent callers never observe half-migrated state.
     */
    suspend fun performMigration(nowMs: Long = System.currentTimeMillis()): Int =
        migrationMutex.withLock { performMigrationLocked(nowMs) }

    /**
     * Runs [block] while holding the shared migration mutex. Callers that need to run the
     * migration themselves inside the lock must call [performMigrationLocked] (not
     * [performMigration], which would deadlock on the non-reentrant lock).
     */
    internal suspend fun runExclusively(block: suspend () -> Unit) {
        migrationMutex.withLock { block() }
    }

    internal suspend fun performMigrationLocked(nowMs: Long = System.currentTimeMillis()): Int =
        withContext(Dispatchers.IO) {
            val startMs = System.currentTimeMillis()
            try {
                val records = buildList {
                    financialRepository.allAccounts.first().forEach {
                        add(LegacyDocumentRecordConverter.fromFinancialAccount(it, nowMs))
                    }
                    identityRepository.allDocuments.first().forEach {
                        add(LegacyDocumentRecordConverter.fromIdentityDocument(it, nowMs))
                    }
                    passportRepository.allPassports.first().forEach {
                        add(LegacyDocumentRecordConverter.fromPassport(it, nowMs))
                    }
                    greenCardRepository.allGreenCards.first().forEach {
                        add(LegacyDocumentRecordConverter.fromGreenCard(it, nowMs))
                    }
                    aadharCardRepository.allAadharCards.first().forEach {
                        add(LegacyDocumentRecordConverter.fromAadharCard(it, nowMs))
                    }
                    insuranceCardRepository.allInsuranceCards.first().forEach {
                        add(LegacyDocumentRecordConverter.fromInsuranceCard(it, nowMs))
                    }
                    giftCardRepository.getAllGiftCards().first().forEach {
                        add(LegacyDocumentRecordConverter.fromGiftCard(it, nowMs))
                    }
                    panCardRepository.allPanCards.first().forEach {
                        add(LegacyDocumentRecordConverter.fromPanCard(it, nowMs))
                    }
                    rewardCardRepository.getAllRewardCards().first().forEach {
                        add(LegacyDocumentRecordConverter.fromRewardCard(it, nowMs))
                    }
                    customCardRepository.getAllCustomCards().first().forEach {
                        add(LegacyDocumentRecordConverter.fromCustomCard(it, nowMs))
                    }
                }
                records.forEach { migrated ->
                    val existing = documentRecordRepository.getById(migrated.id)
                    val merged = if (existing == null) {
                        migrated
                    } else {
                        mergePreservingMetadata(existing, migrated)
                    }
                    documentRecordRepository.upsert(merged)
                }
                if (BuildConfig.DEBUG) {
                    val elapsedMs = System.currentTimeMillis() - startMs
                    Log.d(TAG, "Migrated ${records.size} legacy records in ${elapsedMs}ms")
                }
                records.size
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Legacy document migration failed: ${e.javaClass.simpleName}")
                throw e
            }
        }

    private companion object {
        const val TAG = "LegacyDocMigration"
    }
}

/**
 * Merges a legacy-table row into an existing `document_records` row without clobbering
 * columns owned solely by `document_records` (profile, expiry index metadata, schema snapshot,
 * organization fields, original creation timestamp, and extra multipage images when legacy
 * rows have none).
 */
internal fun mergePreservingMetadata(
    existing: com.impactflowlabs.cardkeeper.data.model.DocumentRecord,
    migrated: com.impactflowlabs.cardkeeper.data.model.DocumentRecord
): com.impactflowlabs.cardkeeper.data.model.DocumentRecord = migrated.copy(
    profileId = existing.profileId,
    expiryEpochMs = existing.expiryEpochMs,
    reminderDaysJson = existing.reminderDaysJson,
    schemaSnapshotJson = existing.schemaSnapshotJson,
    folderName = existing.folderName,
    tagsJson = existing.tagsJson,
    extraImageRefsJson = migrated.extraImageRefsJson ?: existing.extraImageRefsJson,
    barcodePayload = existing.barcodePayload ?: migrated.barcodePayload,
    barcodeFormat = existing.barcodeFormat ?: migrated.barcodeFormat,
    createdAt = existing.createdAt
)
