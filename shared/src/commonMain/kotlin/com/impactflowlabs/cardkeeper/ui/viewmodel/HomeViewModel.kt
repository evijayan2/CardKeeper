package com.impactflowlabs.cardkeeper.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.impactflowlabs.cardkeeper.data.entity.AadharCard
import com.impactflowlabs.cardkeeper.data.entity.CustomCard
import com.impactflowlabs.cardkeeper.data.entity.FinancialAccount
import com.impactflowlabs.cardkeeper.data.entity.GiftCard
import com.impactflowlabs.cardkeeper.data.entity.GreenCard
import com.impactflowlabs.cardkeeper.data.entity.IdentityDocument
import com.impactflowlabs.cardkeeper.data.entity.InsuranceCard
import com.impactflowlabs.cardkeeper.data.entity.PanCard
import com.impactflowlabs.cardkeeper.data.entity.Passport
import com.impactflowlabs.cardkeeper.data.entity.RewardCard
import com.impactflowlabs.cardkeeper.data.model.DocumentRecord
import com.impactflowlabs.cardkeeper.data.repository.AadharCardRepository
import com.impactflowlabs.cardkeeper.data.repository.CustomCardRepository
import com.impactflowlabs.cardkeeper.data.repository.DocumentRecordRepository
import com.impactflowlabs.cardkeeper.data.repository.FinancialRepository
import com.impactflowlabs.cardkeeper.data.repository.GiftCardRepository
import com.impactflowlabs.cardkeeper.data.repository.GreenCardRepository
import com.impactflowlabs.cardkeeper.data.repository.IdentityRepository
import com.impactflowlabs.cardkeeper.data.repository.InsuranceCardRepository
import com.impactflowlabs.cardkeeper.data.repository.OrganizationRepository
import com.impactflowlabs.cardkeeper.data.repository.PanCardRepository
import com.impactflowlabs.cardkeeper.data.repository.PassportRepository
import com.impactflowlabs.cardkeeper.data.repository.RewardCardRepository
import com.impactflowlabs.cardkeeper.util.DateNormalizer
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.datetime.Clock
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.Instant
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.daysUntil
import kotlinx.datetime.minus
import kotlinx.datetime.toLocalDateTime
import kotlinx.datetime.todayIn

enum class ExpiringCategory {
    FINANCIAL,
    IDENTITY,
    PASSPORT,
    GREEN_CARD,
    INSURANCE,
    CUSTOM,
    DOCUMENT
}

data class ExpiringItem(
    val id: Int,
    val title: String,
    val category: ExpiringCategory,
    val daysRemaining: Int,
    val documentId: String? = null
)

private val MONTH_YEAR_REGEX = Regex("""\d{1,2}/\d{2}""")

/**
 * Parses `MM/yy` (end of month) or any [DateNormalizer.parseStrict] date format into a [LocalDate].
 * Returns `null` for blank, null, or invalid date strings without throwing.
 */
fun parseExpiryDate(expiryDateStr: String?): LocalDate? {
    if (expiryDateStr.isNullOrBlank()) return null
    val trimmed = expiryDateStr.trim()
    return try {
        if (MONTH_YEAR_REGEX.matches(trimmed)) {
            val parts = trimmed.split("/")
            val month = parts[0].toIntOrNull() ?: return null
            if (month !in 1..12) return null
            val year = 2000 + (parts[1].toIntOrNull() ?: return null)
            val nextMonth = if (month == 12) 1 else month + 1
            val nextMonthYear = if (month == 12) year + 1 else year
            LocalDate(nextMonthYear, nextMonth, 1).minus(DatePeriod(days = 1))
        } else {
            runCatching { LocalDate.parse(trimmed) }.getOrNull()
                ?: DateNormalizer.parseStrict(trimmed)
        }
    } catch (_: Exception) {
        null
    }
}

/**
 * Collects all stored items expiring within `0..30` days of [today], sorted by soonest expiry.
 */
fun findExpiringSoonItems(
    bankAccounts: List<FinancialAccount> = emptyList(),
    identityDocuments: List<IdentityDocument> = emptyList(),
    passports: List<Passport> = emptyList(),
    greenCards: List<GreenCard> = emptyList(),
    insuranceCards: List<InsuranceCard> = emptyList(),
    customCards: List<CustomCard> = emptyList(),
    dynamicDocuments: List<DocumentRecord> = emptyList(),
    today: LocalDate = Clock.System.todayIn(TimeZone.currentSystemDefault())
): List<ExpiringItem> {
    val result = mutableListOf<ExpiringItem>()

    fun maybeAdd(id: Int, title: String, category: ExpiringCategory, rawDate: String?) {
        val parsed = parseExpiryDate(rawDate) ?: return
        val daysRemaining = today.daysUntil(parsed)
        if (daysRemaining in 0..30) {
            result.add(ExpiringItem(id = id, title = title, category = category, daysRemaining = daysRemaining))
        }
    }

    bankAccounts.forEach { account ->
        val title = listOf(account.institutionName, account.accountName)
            .filter { it.isNotBlank() }
            .joinToString(" ")
            .ifBlank { "Card" }
        maybeAdd(account.id, title, ExpiringCategory.FINANCIAL, account.expiryDate)
    }

    identityDocuments.forEach { doc ->
        val typeLabel = doc.type.name.split("_").joinToString(" ") { part ->
            part.lowercase().replaceFirstChar { it.uppercase() }
        }
        val title = if (doc.holderName.isNotBlank()) "$typeLabel (${doc.holderName})" else typeLabel
        maybeAdd(doc.id, title, ExpiringCategory.IDENTITY, doc.expiryDate)
    }

    passports.forEach { passport ->
        val title = if (passport.countryCode.isNotBlank()) "Passport (${passport.countryCode})" else "Passport"
        maybeAdd(passport.id, title, ExpiringCategory.PASSPORT, passport.dateOfExpiry)
    }

    greenCards.forEach { gc ->
        val name = listOf(gc.givenName, gc.surname).filter { it.isNotBlank() }.joinToString(" ")
        val title = if (name.isNotBlank()) "Green Card ($name)" else "Green Card"
        maybeAdd(gc.id, title, ExpiringCategory.GREEN_CARD, gc.expiryDate)
    }

    insuranceCards.forEach { card ->
        val typeLabel = card.type.name.lowercase().replaceFirstChar { it.uppercase() }
        val title = if (card.providerName.isNotBlank()) "${card.providerName} ($typeLabel)" else typeLabel
        maybeAdd(card.id, title, ExpiringCategory.INSURANCE, card.expiryDate)
    }

    customCards.forEach { card ->
        maybeAdd(card.id, card.title, ExpiringCategory.CUSTOM, card.expiryDate)
    }

    dynamicDocuments.forEach { doc ->
        val fields = runCatching { doc.fieldsMap() }.getOrDefault(emptyMap())
        val expiryDate = doc.expiryEpochMs
            ?.let { Instant.fromEpochMilliseconds(it).toLocalDateTime(TimeZone.UTC).date }
            ?: parseExpiryDate(fields["expiry_date"] ?: fields["date_of_expiry"])
            ?: return@forEach
        val daysRemaining = today.daysUntil(expiryDate)
        if (daysRemaining in 0..30) {
            result.add(
                ExpiringItem(
                    id = 0,
                    title = doc.displayTitle,
                    category = ExpiringCategory.DOCUMENT,
                    daysRemaining = daysRemaining,
                    documentId = doc.id
                )
            )
        }
    }

    return result.sortedBy { it.daysRemaining }
}

fun matchesOrganizationFilter(
    assignments: List<com.impactflowlabs.cardkeeper.data.model.OrganizationAssignment>,
    itemType: String,
    itemId: Int,
    folderName: String?,
    tagName: String?
): Boolean {
    val assignment = assignments.firstOrNull { it.itemType == itemType && it.itemId == itemId }
    val folderMatches = folderName == null || assignment?.folderName == folderName
    val tagMatches = tagName == null || assignment?.tags?.contains(tagName) == true
    return folderMatches && tagMatches
}

class HomeViewModel(
        financialRepository: FinancialRepository,
        identityRepository: IdentityRepository,
        passportRepository: PassportRepository,
        greenCardRepository: GreenCardRepository,
        aadharCardRepository: AadharCardRepository,
        giftCardRepository: GiftCardRepository,
        panCardRepository: PanCardRepository,
        rewardCardRepository: RewardCardRepository,
        insuranceCardRepository: InsuranceCardRepository,
        organizationRepository: OrganizationRepository,
        customCardRepository: CustomCardRepository? = null,
        documentRecordRepository: DocumentRecordRepository? = null
) : ViewModel() {

        val organizationAssignments = organizationRepository.allAssignments.stateIn(
                viewModelScope,
                SharingStarted.Eagerly,
                emptyList()
        )

        val bankAccounts: StateFlow<List<FinancialAccount>> =
                financialRepository
                        .allAccounts
                        .map { list ->
                                list.filter {
                                        it.type !=
                                                com.impactflowlabs.cardkeeper.data.entity.AccountType
                                                        .REWARDS_CARD &&
                                                it.type !=
                                                        com.impactflowlabs.cardkeeper.data.entity.AccountType
                                                                .LIBRARY_CARD
                                }
                        }
                        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

        val rewardsCards: StateFlow<List<RewardCard>> =
                rewardCardRepository
                        .getAllRewardCards()
                        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

        val identityDocuments: StateFlow<List<IdentityDocument>> =
                identityRepository.allDocuments.stateIn(
                        viewModelScope,
                        SharingStarted.Eagerly,
                        emptyList()
                )

        val passports: StateFlow<List<Passport>> =
                passportRepository.allPassports.stateIn(
                        viewModelScope,
                        SharingStarted.Eagerly,
                        emptyList()
                )

        val greenCards: StateFlow<List<GreenCard>> =
                greenCardRepository.allGreenCards.stateIn(
                        viewModelScope,
                        SharingStarted.Eagerly,
                        emptyList()
                )

        val aadharCards: StateFlow<List<AadharCard>> =
                aadharCardRepository.allAadharCards.stateIn(
                        viewModelScope,
                        SharingStarted.Eagerly,
                        emptyList()
                )

        val giftCards: StateFlow<List<GiftCard>> =
                giftCardRepository.getAllGiftCards().stateIn(
                        viewModelScope,
                        SharingStarted.Eagerly,
                        emptyList()
                )

    val panCards: StateFlow<List<PanCard>> =
            panCardRepository.allPanCards.stateIn(
                    viewModelScope,
                    SharingStarted.Eagerly,
                    emptyList()
            )

    val insuranceCards: StateFlow<List<InsuranceCard>> =
            insuranceCardRepository.allInsuranceCards.stateIn(
                    viewModelScope,
                    SharingStarted.Eagerly,
                    emptyList()
            )

    val customCards: StateFlow<List<CustomCard>> =
            (customCardRepository?.getAllCustomCards() ?: flowOf(emptyList()))
                    .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    /** Non-legacy schema-driven documents created via Region Pack dynamic forms. */
    val dynamicDocuments: StateFlow<List<DocumentRecord>> =
            (documentRecordRepository?.observeAll() ?: flowOf(emptyList()))
                    .map { records -> records.filterNot { it.id.startsWith("legacy:") } }
                    .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val expiringSoonItems: StateFlow<List<ExpiringItem>> =
            combine(
                    bankAccounts,
                    identityDocuments,
                    passports,
                    greenCards,
                    insuranceCards,
                    customCards,
                    dynamicDocuments
            ) { results ->
                @Suppress("UNCHECKED_CAST")
                findExpiringSoonItems(
                    bankAccounts = results[0] as List<FinancialAccount>,
                    identityDocuments = results[1] as List<IdentityDocument>,
                    passports = results[2] as List<Passport>,
                    greenCards = results[3] as List<GreenCard>,
                    insuranceCards = results[4] as List<InsuranceCard>,
                    customCards = results[5] as List<CustomCard>,
                    dynamicDocuments = results[6] as List<DocumentRecord>
                )
            }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
}
