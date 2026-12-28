package com.impactflowlabs.cardkeeper.ui.home

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Face
import com.google.common.truth.Truth.assertThat
import com.impactflowlabs.cardkeeper.ui.common.addSheetGroups
import org.junit.jupiter.api.Test

class AddItemSheetTest {

    @Test
    fun `addSheetGroups always includes a dynamic custom card tile`() {
        val groups = addSheetGroups()

        assertThat(groups.map { it.title }).containsExactly("Custom Card").inOrder()
        val items = groups.single().items
        assertThat(items).hasSize(1)
        assertThat(items.single().qualifiedTypeId).isEqualTo("custom:card")
        assertThat(items.single().label).isEqualTo("Custom Card")
    }

    @Test
    fun `addSheetGroups groups schema-driven pack types by category with custom card last`() {
        val packTypes = listOf(
            resolvedType("in", "aadhaar", "identity", "Aadhaar Card"),
            resolvedType("global", "credit_card", "finance", "Credit Card"),
            resolvedType("global", "passport", "travel", "Passport"),
            resolvedType("us", "health_insurance", "finance", "Health Insurance"),
            resolvedType("global", "gift_card", "rewards", "Gift Card")
        )

        val groups = addSheetGroups(packDocumentTypes = packTypes)

        assertThat(groups.map { it.title }).containsExactly(
            "Finance",
            "Identity",
            "Travel",
            "Gift & Rewards",
            "Custom Card"
        ).inOrder()
        val allItems = groups.flatMap { it.items }
        assertThat(allItems).hasSize(6)
        assertThat(allItems.map { it.qualifiedTypeId }).containsNoDuplicates()
        allItems.forEach { item ->
            assertThat(item.label.trim()).isNotEmpty()
            assertThat(item.icon).isNotEqualTo(Icons.Filled.Face)
        }
        assertThat(groups.first { it.title == "Finance" }.items.map { it.qualifiedTypeId })
            .containsExactly("global:credit_card", "us:health_insurance")
        assertThat(allItems.last().qualifiedTypeId).isEqualTo("custom:card")
    }

    @Test
    fun `addSheetGroups hides disabled region pack types and enforces global`() {
        val packTypes = listOf(
            resolvedType("global", "credit_card", "finance", "Credit Card"),
            resolvedType("in", "aadhaar", "identity", "Aadhaar Card"),
            resolvedType("us", "ssn", "identity", "Social Security Number"),
            resolvedType("de", "personalausweis", "identity", "Personalausweis")
        )

        val globalOnly = addSheetGroups(setOf("global"), packDocumentTypes = packTypes)
        assertThat(globalOnly.flatMap { it.items }.map { it.qualifiedTypeId })
            .containsExactly("global:credit_card", "custom:card").inOrder()

        val emptyPackSelection = addSheetGroups(emptySet(), packDocumentTypes = packTypes)
        assertThat(emptyPackSelection.flatMap { it.items }.map { it.qualifiedTypeId })
            .containsExactly("global:credit_card", "custom:card").inOrder()

        val usEnabled = addSheetGroups(setOf("global", "us"), packDocumentTypes = packTypes)
        assertThat(usEnabled.flatMap { it.items }.map { it.qualifiedTypeId })
            .containsExactly("global:credit_card", "us:ssn", "custom:card").inOrder()
    }

    @Test
    fun `addSheetGroups deduplicates repeated qualified type ids`() {
        val creditCard = resolvedType("global", "credit_card", "finance", "Credit Card")
        val groups = addSheetGroups(
            packDocumentTypes = listOf(creditCard, creditCard)
        )

        assertThat(groups.flatMap { it.items }.map { it.qualifiedTypeId })
            .containsExactly("global:credit_card", "custom:card").inOrder()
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
