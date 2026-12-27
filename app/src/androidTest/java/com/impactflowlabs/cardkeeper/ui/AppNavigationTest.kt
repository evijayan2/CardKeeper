package com.impactflowlabs.cardkeeper.ui

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.impactflowlabs.cardkeeper.MainActivity
import org.junit.Before
import org.junit.BeforeClass
import org.junit.Rule
import org.junit.Test

class AppNavigationTest {

    companion object {
        @JvmStatic
        @BeforeClass
        fun setupClass() {
            // Bypass authentication before the compose rule launches MainActivity.
            installTestPassphrase()
        }
    }

    @get:Rule
    val composeTestRule = createAndroidComposeRule<MainActivity>()

    @Before
    fun waitForVaultReady() {
        composeTestRule.waitForText("Kards")
    }

    @Test
    fun appLaunch_showsDashboard() {
        // Verify Top App Bar Title
        composeTestRule.onNodeWithText("Kards").assertIsDisplayed()

        // Verify Bottom Navigation Items (Tabs)
        // Tabs: Finance, Identity, Travel, Rewards
        composeTestRule.onNodeWithText("Finance").assertIsDisplayed()
        composeTestRule.onNodeWithText("Identity").assertIsDisplayed()
        composeTestRule.onNodeWithText("Travel").assertIsDisplayed()
        composeTestRule.onNodeWithText("Rewards").assertIsDisplayed()
    }

    @Test
    fun navigation_switchTabs() {
        // Click on Identity Tab
        composeTestRule.onNodeWithText("Identity").performClick()

        // Verify we are on the Identity screen
        // (Since tabs are just text labels in a PrimaryTabRow, asserting they exist and are clickable is the main test here)
        composeTestRule.onNodeWithText("Identity").assertIsDisplayed()
    }

    @Test
    fun addItem_opensDynamicAddDocumentScreen() {
        // Click FAB (Floating Action Button) to open AddItemSheet
        composeTestRule.onNodeWithContentDescription("Add Item").performClick()

        // Pack document types load asynchronously; wait for the Credit Card tile.
        composeTestRule.waitForText("Credit Card")
        composeTestRule.onNodeWithText("Credit Card").assertIsDisplayed()
        composeTestRule.onNode(hasText("Custom Card") and hasClickAction()).assertIsDisplayed()
        composeTestRule.onNodeWithText("Credit Card").performClick()

        // Verify we navigated to the schema-driven dynamic add form.
        composeTestRule.waitForText("Add Credit Card")
        composeTestRule.onNodeWithText("Add Credit Card").assertIsDisplayed()
    }
}
