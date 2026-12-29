package com.impactflowlabs.cardkeeper.ui

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ApplicationProvider
import com.impactflowlabs.cardkeeper.CardKeeperApplication
import com.impactflowlabs.cardkeeper.MainActivity
import com.impactflowlabs.cardkeeper.data.model.DocumentRecord
import org.junit.Before
import org.junit.BeforeClass
import org.junit.Rule
import org.junit.Test

/** KARDS-308 end-to-end: metadata/tag matches render, and sensitive numbers never match. */
class SearchUiTest {

    companion object {
        @JvmStatic
        @BeforeClass
        fun setupClass() {
            prepareTestVault()
        }
    }

    @get:Rule
    val composeTestRule = createAndroidComposeRule<MainActivity>()

    private val app: CardKeeperApplication
        get() = ApplicationProvider.getApplicationContext<CardKeeperApplication>()

    @Before
    fun seedVault() {
        clearAllDocumentRecords(app)
        val repository = app.container.documentRecordRepository
        repository.upsert(
            DocumentRecord(
                id = "doc:search-card",
                qualifiedTypeId = "global:credit_card",
                packId = "global",
                category = "finance",
                displayTitle = "Sapphire Reserve",
                fieldsJson = """{"issuer":"Chase","card_number":"4111111111111111"}""",
                folderName = "Travel",
                tagsJson = """["trip","travel"]""",
                createdAt = 1L,
                updatedAt = 1L
            )
        )
        repository.upsert(
            DocumentRecord(
                id = "doc:search-aadhaar",
                qualifiedTypeId = "in:aadhaar",
                packId = "in",
                category = "identity",
                displayTitle = "Aadhaar Card",
                fieldsJson = """{"aadhaar_number":"999988887777"}""",
                schemaSnapshotJson = """{"typeId":"aadhaar","category":"identity","displayName":"Aadhaar Card","searchAliases":["aadhar"]}""",
                createdAt = 2L,
                updatedAt = 2L
            )
        )
        composeTestRule.waitForText("Kards")
    }

    @Test
    fun metadataTagAndSensitiveQueriesBehaveAsExpected() {
        composeTestRule.onNodeWithContentDescription("Search").performClick()
        composeTestRule.waitForText("Search cards, docs, accounts...")
        val field = composeTestRule.onNode(hasSetTextAction())

        field.performTextReplacement("chase")
        composeTestRule.waitForText("Sapphire Reserve")
        composeTestRule.onNodeWithText("Sapphire Reserve").assertIsDisplayed()
        composeTestRule.onNodeWithText("Credit Card • Travel").assertIsDisplayed()

        field.performTextReplacement("trip")
        composeTestRule.waitForText("Sapphire Reserve")

        field.performTextReplacement("4111111111111111")
        composeTestRule.waitForText("No cards or documents match '4111111111111111'.")
        composeTestRule.onNodeWithText("Sapphire Reserve").assertDoesNotExist()

        field.performTextReplacement("aadhar")
        composeTestRule.waitForText("Aadhaar Card")
    }
}
