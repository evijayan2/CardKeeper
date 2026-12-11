package com.impactflowlabs.cardkeeper.ui.settings

import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import org.junit.Rule
import org.junit.Test

class SettingsAboutUiTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun aboutRow_opensAndDismissesDialog_withVersion() {
        composeTestRule.setContent {
            val showDialog = remember { mutableStateOf(false) }
            if (showDialog.value) {
                AboutDialog(
                    appVersion = "1.0.0-alpha.25",
                    onDismiss = { showDialog.value = false }
                )
            }
            AboutSection(
                appVersion = "1.0.0-alpha.25",
                onClick = { showDialog.value = true }
            )
        }

        // REQ-01
        composeTestRule.onNodeWithText("About").assertIsDisplayed()
        composeTestRule.onNodeWithText("About Kards").assertIsDisplayed()
        composeTestRule.onNodeWithText("Developed by ImpactFlow Labs LLC").assertIsDisplayed()
        composeTestRule.onNodeWithText("v1.0.0-alpha.25").assertIsDisplayed()

        // REQ-02
        composeTestRule.onNodeWithText("About Kards").performClick()
        composeTestRule.onNodeWithText("Kards").assertIsDisplayed()
        composeTestRule.onNodeWithText("Version 1.0.0-alpha.25").assertIsDisplayed()
        composeTestRule.onNodeWithText("Offline-first encrypted personal document vault.").assertIsDisplayed()

        // REQ-03
        composeTestRule.onNodeWithText("Close").performClick()
        composeTestRule.onNodeWithText("Offline-first encrypted personal document vault.").assertDoesNotExist()
    }

    @Test
    fun aboutDialog_blankVersion_showsFallback() {
        composeTestRule.setContent {
            AboutDialog(
                appVersion = "",
                onDismiss = {}
            )
        }

        // REQ-04
        composeTestRule.onNodeWithText("Version —").assertIsDisplayed()
    }
}
