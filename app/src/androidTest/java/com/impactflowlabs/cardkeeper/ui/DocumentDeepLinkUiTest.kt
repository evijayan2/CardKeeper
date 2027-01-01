package com.impactflowlabs.cardkeeper.ui

import android.content.Intent
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.common.truth.Truth.assertThat
import com.impactflowlabs.cardkeeper.CardKeeperApplication
import com.impactflowlabs.cardkeeper.MainActivity
import com.impactflowlabs.cardkeeper.data.model.DocumentRecord
import com.impactflowlabs.cardkeeper.data.repository.DocumentRecordRepository
import com.impactflowlabs.cardkeeper.util.installTestPassphrase
import org.junit.After
import org.junit.Before
import org.junit.BeforeClass
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Emulator UI coverage for the notification document deep link:
 * MainActivity receives "record_id" and the nav host opens view_document/{recordId}.
 */
@RunWith(AndroidJUnit4::class)
class DocumentDeepLinkUiTest {

    @get:Rule
    val composeTestRule = createEmptyComposeRule()

    private lateinit var app: CardKeeperApplication
    private lateinit var repository: DocumentRecordRepository

    @Before
    fun setUp() {
        app = ApplicationProvider.getApplicationContext()
        repository = app.container.documentRecordRepository
        clearAllDocumentRecords(app)
        app.pendingRecordId = null
        installTestPassphrase()
        repository.upsert(
            DocumentRecord(
                id = RECORD_ID,
                qualifiedTypeId = "global:credit_card",
                packId = "global",
                category = "finance",
                displayTitle = "Deep Link Card",
                fieldsJson = """{"card_number":"4111111111111111","cardholder_name":"Test Holder","issuer":"Test Bank","network":"Visa"}""",
                createdAt = 1L,
                updatedAt = 1L
            )
        )
    }

    @After
    fun tearDown() {
        runCatching { clearAllDocumentRecords(app) }
        app.pendingRecordId = null
    }

    @Test
    fun coldStartWithRecordIdOpensDocumentDetail() {
        val intent = Intent(app, MainActivity::class.java)
            .putExtra(EXTRA_RECORD_ID, RECORD_ID)

        ActivityScenario.launch<MainActivity>(intent).use {
            assertDetailOpened()
        }
    }

    @Test
    fun warmStartWithRecordIdOpensDocumentDetail() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            composeTestRule.waitForText("Kards")

            scenario.onActivity { activity ->
                activity.onNewIntent(
                    Intent(activity, MainActivity::class.java)
                        .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
                        .putExtra(EXTRA_RECORD_ID, RECORD_ID)
                )
            }

            assertDetailOpened()
        }
    }

    @Test
    fun unknownRecordIdShowsNotFound() {
        val intent = Intent(app, MainActivity::class.java)
            .putExtra(EXTRA_RECORD_ID, "doc:missing-record")

        ActivityScenario.launch<MainActivity>(intent).use {
            composeTestRule.waitForText("Document not found.")
            composeTestRule.onNodeWithText("Document not found.").assertIsDisplayed()
            composeTestRule.waitUntil(5_000) { app.pendingRecordId == null }
        }
    }

    private fun assertDetailOpened() {
        // Edit and Delete actions only exist on a loaded document detail screen.
        composeTestRule.waitForNode(hasContentDescription("Edit"))
        composeTestRule.onNodeWithContentDescription("Edit").assertIsDisplayed()
        composeTestRule.onNodeWithContentDescription("Delete").assertIsDisplayed()
        composeTestRule.onNodeWithText("Document not found.").assertDoesNotExist()
        composeTestRule.waitUntil(5_000) { app.pendingRecordId == null }
        assertThat(app.pendingRecordId).isNull()
    }

    companion object {
        private const val EXTRA_RECORD_ID = "record_id"
        private const val RECORD_ID = "doc:deep-link-record"

        @JvmStatic
        @BeforeClass
        fun prepareVault() {
            prepareTestVault()
        }
    }
}
