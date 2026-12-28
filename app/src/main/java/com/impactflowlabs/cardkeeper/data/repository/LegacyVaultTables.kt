package com.impactflowlabs.cardkeeper.data.repository

import com.impactflowlabs.cardkeeper.di.AppContainer
import kotlinx.coroutines.flow.first

/**
 * Deletes every row from the legacy card tables. New-format records live in
 * `document_records` and are not touched here. Shared by backup restore and UI test cleanup
 * so both paths stay in sync when a legacy table is added.
 */
internal suspend fun AppContainer.clearLegacyTables() {
    aadharCardRepository.allAadharCards.first().forEach { aadharCardRepository.delete(it) }
    customCardRepository.getAllCustomCards().first().forEach { customCardRepository.deleteCustomCard(it) }
    financialRepository.allAccounts.first().forEach { financialRepository.deleteAccount(it) }
    giftCardRepository.getAllGiftCards().first().forEach { giftCardRepository.deleteGiftCard(it) }
    greenCardRepository.allGreenCards.first().forEach { greenCardRepository.delete(it) }
    identityRepository.allDocuments.first().forEach { identityRepository.deleteDocument(it) }
    insuranceCardRepository.allInsuranceCards.first().forEach { insuranceCardRepository.delete(it) }
    panCardRepository.allPanCards.first().forEach { panCardRepository.delete(it) }
    passportRepository.allPassports.first().forEach { passportRepository.delete(it) }
    rewardCardRepository.getAllRewardCards().first().forEach { rewardCardRepository.deleteRewardCard(it) }
}
