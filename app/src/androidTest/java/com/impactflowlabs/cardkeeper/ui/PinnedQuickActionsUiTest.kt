package com.impactflowlabs.cardkeeper.ui

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.common.truth.Truth.assertThat
import com.impactflowlabs.cardkeeper.CardKeeperApplication
import com.impactflowlabs.cardkeeper.MainActivity
import com.impactflowlabs.cardkeeper.data.model.DocumentRecord
import com.impactflowlabs.cardkeeper.data.repository.DocumentRecordRepository
import com.impactflowlabs.cardkeeper.ui.viewmodel.PIN_LIMIT_MESSAGE
import org.junit.After
import org.junit.Before
import org.junit.BeforeClass
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * KARDS-307 emulator coverage: pin a card into the Active Trip strip, unpin it from the
 * strip, and confirm that a fifth pin is refused with the limit message.
 */
@RunWith(AndroidJUnit4::class)
class PinnedQuickActionsUiTest {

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
    fun pinFromCardActionsAddsCardToActiveTripStripAndUnpinRemovesIt() {
        seedRecord(id = "doc:pin-1", title = "Pinned One")

        launchMainActivity {
            composeTestRule.onNodeWithContentDescription("Actions for Pinned One").performClick()
            composeTestRule.waitForText("Pin to Active Trip")
            composeTestRule.onNodeWithText("Pin to Active Trip").performClick()

            composeTestRule.waitForText("Pinned / Active Trip")
            waitForPinned("doc:pin-1", pinned = true)
            composeTestRule.waitUntil(5_000) {
                composeTestRule.onAllNodesWithText("Pinned One").fetchSemanticsNodes().size >= 2
            }

            composeTestRule.onNodeWithContentDescription("Unpin Pinned One").performClick()

            waitForPinned("doc:pin-1", pinned = false)
            composeTestRule.waitUntil(5_000) {
                composeTestRule.onAllNodesWithText("Pinned / Active Trip").fetchSemanticsNodes().isEmpty()
            }
            composeTestRule.onNodeWithText("Pinned One").assertIsDisplayed()
        }
    }

    @Test
    fun fifthPinIsRefusedWithLimitMessage() {
        (1..4).forEach { index ->
            seedRecord(id = "doc:pinned-$index", title = "Pinned $index", isPinned = true)
        }
        seedRecord(id = "doc:candidate-5", title = "Candidate Five")

        launchMainActivity {
            composeTestRule.waitForText("Pinned / Active Trip")
            composeTestRule.onNodeWithContentDescription("Actions for Candidate Five").performClick()
            composeTestRule.waitForText("Pin to Active Trip")
            composeTestRule.onNodeWithText("Pin to Active Trip").performClick()

            composeTestRule.waitForText(PIN_LIMIT_MESSAGE)
            composeTestRule.onNodeWithText(PIN_LIMIT_MESSAGE).assertIsDisplayed()
            assertThat(record("doc:candidate-5")?.isPinned).isFalse()

            composeTestRule.waitUntil(5_000) {
                composeTestRule.onAllNodesWithText("Pinned / Active Trip").fetchSemanticsNodes().isNotEmpty()
            }
        }
    }

    private fun launchMainActivity(block: () -> Unit) {
        ActivityScenario.launch(MainActivity::class.java).use {
            composeTestRule.waitForText("Kards")
            block()
        }
    }

    private fun record(id: String): DocumentRecord? =
        repository.getAll().firstOrNull { it.id == id }

    private fun waitForPinned(id: String, pinned: Boolean) {
        composeTestRule.waitUntil(5_000) { record(id)?.isPinned == pinned }
    }

    private fun seedRecord(id: String, title: String, isPinned: Boolean = false) {
        val now = 1_700_000_000_000L
        repository.upsert(
            DocumentRecord(
                id = id,
                qualifiedTypeId = "global:credit_card",
                packId = "global",
                category = "finance",
                displayTitle = title,
                fieldsJson = """{"card_number":"4111111111111111"}""",
                isPinned = isPinned,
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
    }
}
