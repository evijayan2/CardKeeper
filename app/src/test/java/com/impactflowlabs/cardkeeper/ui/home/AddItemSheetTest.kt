package com.impactflowlabs.cardkeeper.ui.home

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Face
import com.google.common.truth.Truth.assertThat
import com.impactflowlabs.cardkeeper.ui.common.addSheetGroups
import org.junit.jupiter.api.Test

class AddItemSheetTest {

    @Test
    fun `addSheetGroups returns the 6 expected groups in order`() {
        val groups = addSheetGroups()
        assertThat(groups.map { it.title }).containsExactly(
            "Finance",
            "Identity",
            "Travel",
            "Health & Insurance",
            "Gift & Rewards",
            "Custom Card"
        ).inOrder()
    }

    @Test
    fun `addSheetGroups covers all 11 category and type mappings with unique types and non-empty labels`() {
        val allItems = addSheetGroups().flatMap { it.items }

        assertThat(allItems).hasSize(11)
        assertThat(allItems.map { it.type }).containsNoDuplicates()
        allItems.forEach { item ->
            assertThat(item.label.trim()).isNotEmpty()
            assertThat(item.icon).isNotEqualTo(Icons.Filled.Face)
        }

        val mappings = allItems.map { it.category to it.type }
        assertThat(mappings).containsExactly(
            0 to "CREDIT_CARD",
            0 to "BANK_ACCOUNT",
            1 to "DRIVER_LICENSE",
            2 to "PASSPORT",
            4 to "GREEN_CARD",
            5 to "AADHAR",
            7 to "PAN",
            8 to "INSURANCE",
            3 to "REWARDS_CARD",
            6 to "GIFT_CARD",
            9 to "CUSTOM_CARD"
        )
    }

    @Test
    fun `addSheetGroups covers all 10 form categories 0 through 9`() {
        val categories = addSheetGroups()
            .flatMap { it.items }
            .map { it.category }
            .toSet()

        assertThat(categories).containsExactlyElementsIn((0..9).toSet())
    }

    @Test
    fun `addSheetGroups with global only hides regional items and empty groups`() {
        val groups = addSheetGroups(setOf("global"))
        assertThat(groups.map { it.title }).containsExactly(
            "Finance",
            "Travel",
            "Gift & Rewards",
            "Custom Card"
        ).inOrder()
        assertThat(groups.flatMap { it.items }.map { it.type }).containsExactly(
            "CREDIT_CARD",
            "BANK_ACCOUNT",
            "PASSPORT",
            "REWARDS_CARD",
            "GIFT_CARD",
            "CUSTOM_CARD"
        )
    }

    @Test
    fun `addSheetGroups with emptySet still enforces global pack`() {
        val types = addSheetGroups(emptySet()).flatMap { it.items }.map { it.type }
        assertThat(types).containsExactly(
            "CREDIT_CARD",
            "BANK_ACCOUNT",
            "PASSPORT",
            "REWARDS_CARD",
            "GIFT_CARD",
            "CUSTOM_CARD"
        )
    }

    @Test
    fun `addSheetGroups with india pack includes driver license aadhaar and pan only`() {
        val groups = addSheetGroups(setOf("global", "in"))
        assertThat(groups.map { it.title }).doesNotContain("Health & Insurance")
        assertThat(groups.flatMap { it.items }.map { it.type }).containsExactly(
            "CREDIT_CARD",
            "BANK_ACCOUNT",
            "DRIVER_LICENSE",
            "PASSPORT",
            "AADHAR",
            "PAN",
            "REWARDS_CARD",
            "GIFT_CARD",
            "CUSTOM_CARD"
        )
    }

    @Test
    fun `addSheetGroups with us pack includes driver license green card and insurance`() {
        val groups = addSheetGroups(setOf("global", "us"))
        assertThat(groups.map { it.title }).contains("Health & Insurance")
        assertThat(groups.flatMap { it.items }.map { it.type }).containsExactly(
            "CREDIT_CARD",
            "BANK_ACCOUNT",
            "DRIVER_LICENSE",
            "PASSPORT",
            "GREEN_CARD",
            "INSURANCE",
            "REWARDS_CARD",
            "GIFT_CARD",
            "CUSTOM_CARD"
        )
    }

    @Test
    fun `addSheetGroups appends non-legacy region pack types without duplicating legacy tiles`() {
        val packTypes = listOf(
            resolvedType("global", "credit_card", "finance", "Credit Card"),
            resolvedType("in", "driving_license", "identity", "Driving License"),
            resolvedType("us", "ssn", "identity", "Social Security Number"),
            resolvedType("us", "global_entry", "travel", "Global Entry"),
            resolvedType("us", "wholesale_club", "rewards", "Wholesale Club"),
            resolvedType("de", "personalausweis", "identity", "Personalausweis")
        )

        val usGroups = addSheetGroups(setOf("global", "us"), packDocumentTypes = packTypes)
        val identityItems = usGroups.first { it.title == "Identity" }.items
        assertThat(identityItems.map { it.label }).containsExactly(
            "Driver License",
            "Social Security Number"
        )
        assertThat(identityItems.first { it.label == "Social Security Number" }.qualifiedTypeId)
            .isEqualTo("us:ssn")

        val travelItems = usGroups.first { it.title == "Travel" }.items
        assertThat(travelItems.map { it.qualifiedTypeId }).contains("us:global_entry")

        val rewardsItems = usGroups.first { it.title == "Gift & Rewards" }.items
        assertThat(rewardsItems.map { it.qualifiedTypeId }).contains("us:wholesale_club")

        // Disabled packs and duplicate legacy types must stay hidden
        val allTypes = usGroups.flatMap { it.items }.mapNotNull { it.qualifiedTypeId }
        assertThat(allTypes).doesNotContain("global:credit_card")
        assertThat(allTypes).doesNotContain("in:driving_license")
        assertThat(allTypes).doesNotContain("de:personalausweis")
    }

    private fun resolvedType(
        packId: String,
        typeId: String,
        category: String,
        displayName: String
    ) = com.impactflowlabs.cardkeeper.pack.ResolvedDocumentType(
        packId = packId,
        packVersion = "1.0.0",
        qualifiedTypeId = "$packId:$typeId",
        definition = com.impactflowlabs.cardkeeper.pack.DocumentTypeDefinition(
            typeId = typeId,
            category = category,
            displayName = displayName
        ),
        effectiveCaptureModes = listOf("photo", "manual"),
        effectiveSupportedScans = listOf("photo"),
        isDegraded = false,
        countryCode = packId.uppercase()
    )
}
