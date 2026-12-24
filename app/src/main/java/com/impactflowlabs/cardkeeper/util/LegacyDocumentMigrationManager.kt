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
    private val documentRecordRepository: DocumentRecordRepository
) {

    /**
     * Runs the migration on [Dispatchers.IO] and returns the number of legacy rows upserted.
     */
    suspend fun performMigration(nowMs: Long = System.currentTimeMillis()): Int =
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
                records.forEach(documentRecordRepository::upsert)
                if (BuildConfig.DEBUG) {
                    val elapsedMs = System.currentTimeMillis() - startMs
                    Log.d(TAG, "Migrated ${records.size} legacy records in ${elapsedMs}ms")
                }
                records.size
            } catch (e: Exception) {
                Log.e(TAG, "Legacy document migration failed: ${e.javaClass.simpleName}")
                0
            }
        }

    private companion object {
        const val TAG = "LegacyDocMigration"
    }
}
