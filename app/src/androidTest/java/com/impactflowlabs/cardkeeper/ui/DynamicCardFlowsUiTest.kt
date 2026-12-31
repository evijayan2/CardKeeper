package com.impactflowlabs.cardkeeper.ui

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.common.truth.Truth.assertThat
import com.impactflowlabs.cardkeeper.CardKeeperApplication
import com.impactflowlabs.cardkeeper.MainActivity
import com.impactflowlabs.cardkeeper.data.model.DocumentRecord
import com.impactflowlabs.cardkeeper.data.model.isStandaloneRecord
import com.impactflowlabs.cardkeeper.data.repository.DocumentRecordRepository
import org.junit.After
import org.junit.Before
import org.junit.BeforeClass
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Emulator UI coverage for KARDS-304 / KARDS-217:
 * normal and custom cards saved from Home must become standalone new-format records, and the
 * export region picker must count only those standalone records.
 */
@RunWith(AndroidJUnit4::class)
class DynamicCardFlowsUiTest {

    @get:Rule
    val composeTestRule = createEmptyComposeRule()

    private lateinit var app: CardKeeperApplication
    private lateinit var repository: DocumentRecordRepository

    @Before
    fun setUp() {
        app = ApplicationProvider.getApplicationContext()
        repository = app.container.documentRecordRepository
        clearAllDocumentRecords(app)
    }

    @After
    fun tearDown() {
        runCatching { clearAllDocumentRecords(app) }
    }

    @Test
    fun normalCard_addFromHome_savesStandaloneDynamicRecord() {
        launchMainActivity {
            addNormalCard()

            composeTestRule.onNodeWithText(NORMAL_CARD_ISSUER).assertIsDisplayed()
            val record = repository.getAll().single { it.displayTitle == NORMAL_CARD_DISPLAY_TITLE }
            assertThat(record.id.startsWith("legacy:")).isFalse()
            assertThat(record.qualifiedTypeId).isEqualTo("global:credit_card")
            assertThat(record.packId).isEqualTo("global")
            assertThat(record.category).isEqualTo("finance")
            assertThat(record.fieldsMap()["card_number"]).isEqualTo(NORMAL_CARD_NUMBER)
            assertThat(record.fieldsMap()["cardholder_name"]).isEqualTo(NORMAL_CARDHOLDER_NAME)
        }
    }

    @Test
    fun customCard_addFromHome_normalizesCategoryAndShowsOnRewardsTab() {
        launchMainActivity {
            addCustomCard()

            composeTestRule.onNodeWithText(CUSTOM_CARD_TITLE).assertIsDisplayed()
            val record = repository.getAll().single { it.displayTitle == CUSTOM_CARD_DISPLAY_TITLE }
            assertThat(record.id.startsWith("legacy:")).isFalse()
            assertThat(record.qualifiedTypeId).isEqualTo("custom:card")
            assertThat(record.packId).isEqualTo("global")
            assertThat(record.category).isEqualTo("rewards")
            assertThat(record.fieldsMap()["category"]).isEqualTo(CUSTOM_CARD_CATEGORY)
        }
    }

    @Test
    fun exportPicker_reflectsUiAddedCardsAndCountsStandaloneRegionsOnly() {
        launchMainActivity {
            addNormalCard()
            addCustomCard()
            seedRegionalExportRecords()
            openExportRegionPicker()

            assertRegionCount("Global Essentials", "2 cards")
            // Regions with no saved cards are not offered in the picker.
            composeTestRule.onNodeWithText("India").assertDoesNotExist()
            assertRegionCount("United States Pack", "3 cards")
            composeTestRule.onNodeWithText("4 cards").assertDoesNotExist()

            val records = repository.getAll()
            assertThat(records).hasSize(7)
            val standalone = records.filter { it.isStandaloneRecord() }
            assertThat(standalone).hasSize(5)
            assertThat(standalone.groupingBy { it.packId }.eachCount())
                .containsExactly("global", 2, "us", 3)
        }
    }

    private fun launchMainActivity(block: () -> Unit) {
        ActivityScenario.launch(MainActivity::class.java).use {
            composeTestRule.waitForText("Kards")
            block()
        }
    }

    private fun addNormalCard() {
        composeTestRule.waitForNode(hasContentDescription("Add Item"))
        composeTestRule.onNodeWithContentDescription("Add Item").performClick()
        composeTestRule.waitForNode(hasText("Credit Card") and hasClickAction())
        composeTestRule.onNode(hasText("Credit Card") and hasClickAction()).performClick()
        composeTestRule.waitForText("Add Credit Card")

        composeTestRule.onNodeWithText("Card Number *").performScrollTo()
            .performTextInput(NORMAL_CARD_NUMBER)
        composeTestRule.onNodeWithText("Cardholder Name *").performScrollTo()
            .performTextInput(NORMAL_CARDHOLDER_NAME)
        composeTestRule.onNodeWithText("Issuer *").performScrollTo()
            .performTextInput(NORMAL_CARD_ISSUER)
        composeTestRule.onNodeWithText("Network *").performScrollTo()
            .performTextInput(NORMAL_CARD_NETWORK)
        composeTestRule.onNodeWithText("Save").performClick()
        composeTestRule.waitForNode(hasContentDescription("Add Item"))
        composeTestRule.waitForText(NORMAL_CARD_ISSUER)
    }

    private fun addCustomCard() {
        composeTestRule.waitForNode(hasContentDescription("Add Item"))
        composeTestRule.onNodeWithContentDescription("Add Item").performClick()
        val customHeaderTag = "add_sheet_group_header_Custom Card"
        composeTestRule.waitForNode(hasTestTag(customHeaderTag))
        composeTestRule.onNodeWithTag(customHeaderTag).performScrollTo().performClick()
        val customTile = hasText("Custom Card") and hasClickAction() and
            !hasTestTag(customHeaderTag)
        composeTestRule.waitForNode(customTile)
        composeTestRule.onNode(customTile).performScrollTo().performClick()
        composeTestRule.waitForText("Add Custom Card")

        composeTestRule.onNodeWithText("Title *").performScrollTo()
            .performTextInput(CUSTOM_CARD_TITLE)
        composeTestRule.onNodeWithText("Category").performScrollTo()
            .performTextInput(CUSTOM_CARD_CATEGORY)
        composeTestRule.onNodeWithText("Save").performClick()
        composeTestRule.waitForNode(hasContentDescription("Add Item"))
        composeTestRule.waitForText(CUSTOM_CARD_TITLE)
    }

    private fun openExportRegionPicker() {
        composeTestRule.onNodeWithContentDescription("Settings").performClick()
        composeTestRule.waitForText("Export Encrypted Backup")
        // Export regions load in the background. Retry the click if it lands before they load.
        repeat(10) {
            composeTestRule.onNodeWithText("Export Encrypted Backup")
                .performScrollTo()
                .performClick()
            composeTestRule.waitForIdle()
            if (isTextShown("Export Selected Regions")) return
            if (isTextShown("Set Backup Password")) {
                composeTestRule.onNodeWithText("Cancel").performClick()
                composeTestRule.waitForIdle()
            }
        }
        composeTestRule.waitForText("Export Selected Regions")
    }

    private fun isTextShown(text: String): Boolean =
        composeTestRule.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()

    private fun assertRegionCount(label: String, count: String) {
        composeTestRule.onNode(hasText(label) and hasText(count)).assertIsDisplayed()
    }

    private fun seedRegionalExportRecords() {
        seedRecord("doc:ui-export-us-1", packId = "us", title = "UI Export US 1")
        seedRecord("doc:ui-export-us-2", packId = "us", title = "UI Export US 2")
        seedRecord("doc:ui-export-us-3", packId = "us", title = "UI Export US 3")
        seedRecord("legacy:financial:9001", packId = "global", title = "Legacy Mirror Global")
        seedRecord("legacy:financial:9002", packId = "us", title = "Legacy Mirror US")
    }

    private fun seedRecord(id: String, packId: String, title: String) {
        val now = 1_700_000_000_000L
        repository.upsert(
            DocumentRecord(
                id = id,
                qualifiedTypeId = "$packId:test_record",
                packId = packId,
                category = "finance",
                displayTitle = title,
                fieldsJson = "{}",
                createdAt = now,
                updatedAt = now
            )
        )
    }

    companion object {
        @JvmStatic
        @BeforeClass
        fun prepareVault() {
            prepareTestVault()
        }

        private const val NORMAL_CARD_NUMBER = "QA-EMU-NORMAL-0001"
        private const val NORMAL_CARDHOLDER_NAME = "QA Emu Normal"
        private const val NORMAL_CARD_ISSUER = "QA Bank"
        private const val NORMAL_CARD_NETWORK = "Visa"
        private const val NORMAL_CARD_DISPLAY_TITLE = "Credit Card (QA Emu Normal)"
        private const val CUSTOM_CARD_TITLE = "QA Emu Custom Card"
        private const val CUSTOM_CARD_CATEGORY = "Rewards"
        private const val CUSTOM_CARD_DISPLAY_TITLE = "Custom Card (QA Emu Custom Card)"
    }
}
