package com.impactflowlabs.cardkeeper.ui.home

import com.impactflowlabs.cardkeeper.data.model.DocumentRecord
import kotlin.test.Test
import kotlin.test.assertEquals

class FinanceGroupingTest {

    private fun record(
        id: String,
        category: String,
        qualifiedTypeId: String,
        fieldsJson: String = "{}"
    ) = DocumentRecord(
        id = id,
        qualifiedTypeId = qualifiedTypeId,
        packId = qualifiedTypeId.substringBefore(':'),
        category = category,
        displayTitle = id,
        fieldsJson = fieldsJson,
        createdAt = 1L,
        updatedAt = 1L
    )

    @Test
    fun groupsFinanceDocumentsInCanonicalOrderAndOmitsEmptyGroups() {
        val bank = record(
            id = "bank1",
            category = "finance",
            qualifiedTypeId = "global:cheque",
            fieldsJson = """{"legacy_account_type":"BANK_ACCOUNT"}"""
        )
        val debit = record(
            id = "debit1",
            category = "finance",
            qualifiedTypeId = "global:credit_card",
            fieldsJson = """{"legacy_account_type":"DEBIT_CARD"}"""
        )
        val credit = record(id = "credit1", category = "finance", qualifiedTypeId = "global:credit_card")
        val insurance = record(id = "ins1", category = "finance", qualifiedTypeId = "us:health_insurance")
        val other = record(id = "other1", category = "finance", qualifiedTypeId = "global:custom_finance")

        val sections = groupTabDocuments("finance", listOf(other, bank, credit, debit, insurance))
        assertEquals(
            listOf(
                "Health Insurance",
                "Credit Cards",
                "Debit Cards",
                "Bank Accounts",
                "Other"
            ),
            sections.map { it.title }
        )
        assertEquals(
            listOf(
                "finance:health_insurance",
                "finance:credit_card",
                "finance:debit_card",
                "finance:bank_account",
                "finance:other"
            ),
            sections.map { it.key }
        )
        assertEquals(listOf("ins1"), sections[0].documents.map { it.id })
        assertEquals(listOf("credit1"), sections[1].documents.map { it.id })
        assertEquals(listOf("debit1"), sections[2].documents.map { it.id })
        assertEquals(listOf("bank1"), sections[3].documents.map { it.id })
        assertEquals(listOf("other1"), sections[4].documents.map { it.id })

        val partial = groupTabDocuments("finance", listOf(credit, insurance))
        assertEquals(listOf("Health Insurance", "Credit Cards"), partial.map { it.title })
    }

    @Test
    fun groupsNonFinanceTabsAlphabeticallyAndMergesSameTypeAcrossPacks() {
        val globalRewards = record("r1", "rewards", "global:rewards_card")
        val indiaRewards = record("r2", "rewards", "in:rewards_card")
        val gift = record("g1", "rewards", "global:gift_card")

        val rewardsSections = groupTabDocuments("rewards", listOf(globalRewards, gift, indiaRewards))
        assertEquals(listOf("Gift Card", "Rewards Card"), rewardsSections.map { it.title })
        assertEquals(listOf("rewards:gift_card", "rewards:reward_card"), rewardsSections.map { it.key })
        assertEquals(listOf("r1", "r2"), rewardsSections[1].documents.map { it.id })

        val passport = record("p1", "travel", "global:passport")
        val passports = record("p2", "travel", "xx:passports")
        val globalEntry = record("ge1", "travel", "us:global_entry")
        val travelSections = groupTabDocuments("travel", listOf(passport, globalEntry, passports))
        assertEquals(listOf("Global Entry", "Passport"), travelSections.map { it.title })
        assertEquals(listOf("p1", "p2"), travelSections[1].documents.map { it.id })

        val ssn = record("s1", "identity", "us:ssn")
        val pan = record("pan1", "identity", "in:pan")
        val usLicense = record("us_dl", "identity", "us:drivers_license")
        val inLicense = record("in_dl", "identity", "in:driving_license")
        val identitySections = groupTabDocuments("identity", listOf(ssn, usLicense, pan, inLicense))
        assertEquals(listOf("Driver's License", "Pan", "Ssn"), identitySections.map { it.title })
        assertEquals(
            listOf("identity:driver_license", "identity:pan", "identity:ssn"),
            identitySections.map { it.key }
        )
        assertEquals(listOf("us_dl", "in_dl"), identitySections[0].documents.map { it.id })
    }

    @Test
    fun handlesMalformedFieldsJsonSafely() {
        val malformed = record("bad", "finance", "global:credit_card", fieldsJson = "{not-json")
        assertEquals(FinanceGroup.CREDIT_CARD, resolveFinanceGroup(malformed))
    }
}
