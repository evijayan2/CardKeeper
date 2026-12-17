package com.impactflowlabs.cardkeeper.ui.home

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Face
import com.google.common.truth.Truth.assertThat
import com.impactflowlabs.cardkeeper.ui.common.addSheetGroups
import org.junit.jupiter.api.Test

class AddItemSheetTest {

    @Test
    fun `addSheetGroups returns the 5 expected groups in order`() {
        val groups = addSheetGroups()
        assertThat(groups.map { it.title }).containsExactly(
            "Finance",
            "Identity",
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
}
