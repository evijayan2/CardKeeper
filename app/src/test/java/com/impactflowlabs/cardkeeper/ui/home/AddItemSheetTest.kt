package com.impactflowlabs.cardkeeper.ui.home

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Face
import com.google.common.truth.Truth.assertThat
import com.impactflowlabs.cardkeeper.ui.common.addSheetAutoSelectItem
import com.impactflowlabs.cardkeeper.ui.common.addSheetGroups
import com.impactflowlabs.cardkeeper.ui.common.addSheetPackChoices
import com.impactflowlabs.cardkeeper.ui.common.countryFlagEmoji
import com.impactflowlabs.cardkeeper.ui.common.defaultAddSheetPackId
import com.impactflowlabs.cardkeeper.ui.common.filterAddSheetGroups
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

    @Test
    fun `addSheetPackChoices lists enabled country packs sorted and skips global`() {
        val packTypes = listOf(
            resolvedType("global", "credit_card", "finance", "Credit Card"),
            resolvedType("us", "ssn", "identity", "Social Security Number"),
            resolvedType("in", "aadhaar", "identity", "Aadhaar Card"),
            resolvedType("de", "personalausweis", "identity", "Personalausweis")
        )

        val enabled = addSheetPackChoices(setOf("global", "in", "us"), packTypes)
        assertThat(enabled.map { it.packId }).containsExactly("in", "us").inOrder()
        assertThat(enabled.map { it.code }).containsExactly("IN", "US").inOrder()

        assertThat(addSheetPackChoices(setOf("global"), packTypes)).isEmpty()
        assertThat(addSheetPackChoices(null, packTypes).map { it.packId })
            .containsExactly("de", "in", "us").inOrder()
    }

    @Test
    fun `defaultAddSheetPackId picks the device country pack or falls back to global`() {
        val choices = addSheetPackChoices(
            setOf("global", "in", "us"),
            listOf(
                resolvedType("in", "aadhaar", "identity", "Aadhaar Card"),
                resolvedType("us", "ssn", "identity", "Social Security Number")
            )
        )

        assertThat(defaultAddSheetPackId(choices, "en-IN")).isEqualTo("in")
        assertThat(defaultAddSheetPackId(choices, "en-US")).isEqualTo("us")
        assertThat(defaultAddSheetPackId(choices, "de-DE")).isEqualTo("global")
        assertThat(defaultAddSheetPackId(emptyList(), "en-IN")).isNull()
    }

    @Test
    fun `addSheetGroups filters to the selected country pack and always keeps global`() {
        val packTypes = listOf(
            resolvedType("global", "credit_card", "finance", "Credit Card"),
            resolvedType("global", "passport", "identity", "Passport"),
            resolvedType("in", "aadhaar", "identity", "Aadhaar Card"),
            resolvedType("us", "ssn", "identity", "Social Security Number")
        )
        val enabled = setOf("global", "in", "us")

        val india = addSheetGroups(enabled, packTypes, selectedPackId = "in")
        assertThat(india.flatMap { it.items }.map { it.qualifiedTypeId })
            .containsExactly("global:credit_card", "global:passport", "in:aadhaar", "custom:card")
            .inOrder()
        assertThat(india.flatMap { it.items }.first { it.type == "in:aadhaar" }.countryCode)
            .isEqualTo("IN")

        val globalOnly = addSheetGroups(enabled, packTypes, selectedPackId = "global")
        assertThat(globalOnly.flatMap { it.items }.map { it.qualifiedTypeId })
            .containsExactly("global:credit_card", "global:passport", "custom:card").inOrder()

        val all = addSheetGroups(enabled, packTypes, selectedPackId = null)
        assertThat(all.flatMap { it.items }.map { it.qualifiedTypeId })
            .containsExactly(
                "global:credit_card",
                "global:passport",
                "in:aadhaar",
                "us:ssn",
                "custom:card"
            ).inOrder()
    }

    @Test
    fun `filterAddSheetGroups matches labels, type ids, and group titles`() {
        val groups = addSheetGroups(
            packDocumentTypes = listOf(
                resolvedType("global", "credit_card", "finance", "Credit Card"),
                resolvedType("global", "passport", "travel", "Passport"),
                resolvedType("us", "ssn", "identity", "Social Security Number"),
                resolvedType("us", "global_entry", "travel", "Global Entry")
            )
        )

        assertThat(filterAddSheetGroups(groups, "  ")).isEqualTo(groups)

        val byType = filterAddSheetGroups(groups, "ssn")
        assertThat(byType.flatMap { it.items }.map { it.qualifiedTypeId })
            .containsExactly("us:ssn")

        val byLabel = filterAddSheetGroups(groups, "pass")
        assertThat(byLabel.flatMap { it.items }.map { it.qualifiedTypeId })
            .containsExactly("global:passport")

        val byGroup = filterAddSheetGroups(groups, "travel")
        assertThat(byGroup.single().title).isEqualTo("Travel")
        assertThat(byGroup.flatMap { it.items }.map { it.qualifiedTypeId })
            .containsExactly("global:passport", "us:global_entry").inOrder()

        assertThat(filterAddSheetGroups(groups, "zzz")).isEmpty()
    }

    @Test
    fun `addSheetAutoSelectItem returns only a unique match for a non-blank query`() {
        val groups = addSheetGroups(
            packDocumentTypes = listOf(
                resolvedType("global", "credit_card", "finance", "Credit Card"),
                resolvedType("global", "passport", "travel", "Passport"),
                resolvedType("us", "global_entry", "travel", "Global Entry")
            )
        )

        assertThat(addSheetAutoSelectItem(groups, "")).isNull()
        assertThat(addSheetAutoSelectItem(groups, "passport")?.qualifiedTypeId)
            .isEqualTo("global:passport")
        assertThat(addSheetAutoSelectItem(groups, "credit")?.qualifiedTypeId)
            .isEqualTo("global:credit_card")
        // Matches several items: do not auto-select.
        assertThat(addSheetAutoSelectItem(groups, "card")).isNull()
        assertThat(addSheetAutoSelectItem(groups, "zzz")).isNull()
    }

    @Test
    fun `countryFlagEmoji maps alpha-2 codes and rejects bad input`() {
        assertThat(countryFlagEmoji("IN")).isEqualTo("\uD83C\uDDEE\uD83C\uDDF3")
        assertThat(countryFlagEmoji("us")).isEqualTo("\uD83C\uDDFA\uD83C\uDDF8")
        assertThat(countryFlagEmoji("")).isEmpty()
        assertThat(countryFlagEmoji("XX1")).isEmpty()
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
