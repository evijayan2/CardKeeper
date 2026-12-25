package com.impactflowlabs.cardkeeper.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.impactflowlabs.cardkeeper.data.entity.FinancialAccount
import com.impactflowlabs.cardkeeper.data.entity.GreenCard
import com.impactflowlabs.cardkeeper.data.entity.IdentityDocument
import com.impactflowlabs.cardkeeper.data.entity.InsuranceCard
import com.impactflowlabs.cardkeeper.data.entity.Passport
import com.impactflowlabs.cardkeeper.data.repository.FinancialRepository
import com.impactflowlabs.cardkeeper.data.repository.GreenCardRepository
import com.impactflowlabs.cardkeeper.data.repository.IdentityRepository
import com.impactflowlabs.cardkeeper.data.repository.InsuranceCardRepository
import com.impactflowlabs.cardkeeper.data.repository.PassportRepository
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.datetime.Clock
import kotlinx.datetime.TimeZone
import kotlinx.datetime.daysUntil
import kotlinx.datetime.todayIn

enum class ExpiryStatus {
    EXPIRED,
    EXPIRING_SOON, // 0-30 days
    EXPIRING_LATER // 31-90 days
}

data class DocumentExpiryItem(
    val id: Int,
    val title: String,
    val subtitle: String,
    val expiryDateStr: String,
    val daysRemaining: Int,
    val status: ExpiryStatus,
    val navigationRoute: String // e.g. "view_document/legacy:passport:1"
)

class ExpirationsViewModel(
    private val passportRepository: PassportRepository,
    private val identityRepository: IdentityRepository,
    private val financialRepository: FinancialRepository,
    private val greenCardRepository: GreenCardRepository,
    private val insuranceCardRepository: InsuranceCardRepository
) : ViewModel() {

    val allExpirations: StateFlow<List<DocumentExpiryItem>> = combine(
        passportRepository.allPassports,
        identityRepository.allDocuments,
        financialRepository.allAccounts,
        greenCardRepository.allGreenCards,
        insuranceCardRepository.allInsuranceCards
    ) { results ->
        @Suppress("UNCHECKED_CAST")
        val passports = results[0] as List<Passport>
        @Suppress("UNCHECKED_CAST")
        val identities = results[1] as List<IdentityDocument>
        @Suppress("UNCHECKED_CAST")
        val financials = results[2] as List<FinancialAccount>
        @Suppress("UNCHECKED_CAST")
        val greenCards = results[3] as List<GreenCard>
        @Suppress("UNCHECKED_CAST")
        val insurances = results[4] as List<InsuranceCard>

        val today = Clock.System.todayIn(TimeZone.currentSystemDefault())
        val list = mutableListOf<DocumentExpiryItem>()

        fun addItem(id: Int, title: String, subtitle: String, rawDate: String?, navigationRoute: String) {
            val parsed = parseExpiryDate(rawDate) ?: return
            val daysRemaining = today.daysUntil(parsed)
            val status = when {
                daysRemaining < 0 -> ExpiryStatus.EXPIRED
                daysRemaining <= 30 -> ExpiryStatus.EXPIRING_SOON
                daysRemaining <= 90 -> ExpiryStatus.EXPIRING_LATER
                else -> null // Omit valid documents far in the future (>90 days)
            }
            if (status != null) {
                list.add(DocumentExpiryItem(id, title, subtitle, rawDate.orEmpty(), daysRemaining, status, navigationRoute))
            }
        }

        val routes = com.impactflowlabs.cardkeeper.data.mapper.LegacyRecordRouteResolver
        passports.forEach { addItem(it.id, "Passport (${it.countryCode})", it.passportNumber, it.dateOfExpiry, routes.viewRoute(routes.KIND_PASSPORT, it.id)) }
        identities.forEach { addItem(it.id, "Identity Document (${it.type})", it.docNumber, it.expiryDate, routes.viewRoute(routes.KIND_IDENTITY, it.id)) }
        financials.forEach { addItem(it.id, "${it.institutionName} (${it.type})", it.number, it.expiryDate, routes.viewRoute(routes.KIND_FINANCIAL, it.id)) }
        greenCards.forEach { addItem(it.id, "Green Card", it.uscisNumber, it.expiryDate, routes.viewRoute(routes.KIND_GREEN_CARD, it.id)) }
        insurances.forEach { addItem(it.id, "Insurance (${it.providerName})", it.policyNumber, it.expiryDate, routes.viewRoute(routes.KIND_INSURANCE, it.id)) }

        list.sortedBy { it.daysRemaining }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = emptyList()
    )
}
