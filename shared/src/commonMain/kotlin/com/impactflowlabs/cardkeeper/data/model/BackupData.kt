package com.impactflowlabs.cardkeeper.data.model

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
import kotlinx.serialization.Serializable

@Serializable
data class BackupPreferences(
    val themeMode: String? = null,
    val dateFormat: String? = null,
    val notificationsEnabled: Boolean? = null,
    val reminder1Days: Int? = null,
    val reminder2Days: Int? = null,
    val reminder3Days: Int? = null,
    val autoLockTimeout: Int? = null
)

@Serializable
data class BackupData(
    val version: Int = 1,
    val timestamp: Long,
    val aadharCards: List<AadharCard> = emptyList(),
    val customCards: List<CustomCard> = emptyList(),
    val financialAccounts: List<FinancialAccount> = emptyList(),
    val giftCards: List<GiftCard> = emptyList(),
    val greenCards: List<GreenCard> = emptyList(),
    val identityDocuments: List<IdentityDocument> = emptyList(),
    val insuranceCards: List<InsuranceCard> = emptyList(),
    val panCards: List<PanCard> = emptyList(),
    val passports: List<Passport> = emptyList(),
    val rewardCards: List<RewardCard> = emptyList(),
    val organizationAssignments: List<OrganizationAssignment> = emptyList(),
    val documentRecords: List<DocumentRecord> = emptyList(),
    val userPreferences: BackupPreferences? = null
)
