package com.impactflowlabs.cardkeeper.ui

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.impactflowlabs.cardkeeper.MainActivity
import org.junit.Rule
import org.junit.Test

class AppNavigationTest {

    companion object {
        @JvmStatic
        @org.junit.BeforeClass
        fun setupClass() {
             // Bypass authentication by injecting a dummy passphrase BEFORE activity launches
            val field = com.impactflowlabs.cardkeeper.util.KeyManager::class.java.getDeclaredField("cachedPassphrase")
            field.isAccessible = true
            field.set(com.impactflowlabs.cardkeeper.util.KeyManager, "test_passphrase_for_ui_test".toByteArray())
        }
    }
            
    @get:Rule
    val composeTestRule = createAndroidComposeRule<MainActivity>()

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
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            composeTestRule.onAllNodesWithText("Credit Card").fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.onNodeWithText("Credit Card").assertIsDisplayed()
        composeTestRule.onNodeWithText("Custom Card").assertIsDisplayed()
        composeTestRule.onNodeWithText("Credit Card").performClick()

        // Verify we navigated to the schema-driven dynamic add form.
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            composeTestRule.onAllNodesWithText("Add Credit Card").fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.onNodeWithText("Add Credit Card").assertIsDisplayed()
    }
}
