package com.impactflowlabs.cardkeeper.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import com.google.common.truth.Truth.assertThat
import com.impactflowlabs.cardkeeper.ui.export.ExportOptionsDialog
import com.impactflowlabs.cardkeeper.ui.export.ExportableImage
import com.impactflowlabs.cardkeeper.ui.export.PdfExportRequest
import org.junit.Rule
import org.junit.Test

class ExportOptionsDialogTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private val sampleImages = listOf(
        ExportableImage(id = "front", label = "Front", encryptedPath = "front.enc"),
        ExportableImage(id = "back", label = "Back", encryptedPath = "back.enc")
    )

    @Test
    fun proUser_selectAllClearAndIndividualSelection_controlExportEnablement() {
        var confirmed: PdfExportRequest? = null

        composeTestRule.setContent {
            MaterialTheme {
                ExportOptionsDialog(
                    itemTitle = "Passport",
                    availableImages = sampleImages,
                    isProUser = true,
                    onDismiss = {},
                    onConfirmExport = { confirmed = it }
                )
            }
        }

        // Password protection defaults ON, so Export PDF is disabled until a valid password is entered.
        composeTestRule.onNodeWithText("Export PDF").assertIsNotEnabled()

        // Toggle password protection off so selection alone gates export enablement.
        val passwordSwitch = composeTestRule.onAllNodes(isToggleable())[2]
        passwordSwitch.assertIsOn()
        passwordSwitch.performClick()
        passwordSwitch.assertIsOff()

        // All images start selected -> Export PDF enabled and button reads "Clear".
        composeTestRule.onNodeWithText("Export PDF").assertIsEnabled()
        composeTestRule.onNodeWithText("Clear").performClick()

        // No images selected -> Export PDF disabled and button reads "Select All".
        composeTestRule.onNodeWithText("Export PDF").assertIsNotEnabled()
        composeTestRule.onNodeWithText("Select All").assertIsDisplayed()

        // Select only the second image ("Back").
        composeTestRule.onAllNodes(isToggleable())[1].performClick()
        composeTestRule.onNodeWithText("Export PDF").assertIsEnabled()
        composeTestRule.onNodeWithText("Export PDF").performClick()

        assertThat(confirmed).isNotNull()
        assertThat(confirmed!!.passwordProtect).isFalse()
        assertThat(confirmed!!.selectedImages.map { it.id }).containsExactly("back")
    }

    @Test
    fun passwordProtection_enforcesMinimumLengthAndVisibilityToggle() {
        var confirmed: PdfExportRequest? = null

        composeTestRule.setContent {
            MaterialTheme {
                ExportOptionsDialog(
                    itemTitle = "Passport",
                    availableImages = sampleImages,
                    isProUser = true,
                    onDismiss = {},
                    onConfirmExport = { confirmed = it }
                )
            }
        }

        // Toggle password visibility icon.
        composeTestRule.onNodeWithContentDescription("Show password").performClick()
        composeTestRule.onNodeWithContentDescription("Hide password").assertIsDisplayed()

        // Short password (< 6 chars) keeps Export PDF disabled.
        composeTestRule.onNodeWithText("Export Password").performTextInput("12345")
        composeTestRule.onNodeWithText("Export PDF").assertIsNotEnabled()

        // Adding a 6th character enables Export PDF and emits password.
        composeTestRule.onNodeWithText("Export Password").performTextInput("6")
        composeTestRule.onNodeWithText("Export PDF").assertIsEnabled()
        composeTestRule.onNodeWithText("Export PDF").performClick()

        assertThat(confirmed).isNotNull()
        assertThat(confirmed!!.passwordProtect).isTrue()
        assertThat(confirmed!!.userPassword).isEqualTo("123456")
        assertThat(confirmed!!.selectedImages.map { it.id }).containsExactly("front", "back")
    }

    @Test
    fun freeUser_disablesSelectiveCheckboxesAndShowsUpsell() {
        var upsellClicked = false

        composeTestRule.setContent {
            MaterialTheme {
                ExportOptionsDialog(
                    itemTitle = "Passport",
                    availableImages = sampleImages,
                    isProUser = false,
                    onDismiss = {},
                    onConfirmExport = {},
                    onRequestProUpsell = { upsellClicked = true }
                )
            }
        }

        composeTestRule.onNodeWithText("Pages to Include (Pro)").assertIsDisplayed()
        composeTestRule.onAllNodes(isToggleable())[0].assertIsNotEnabled()
        composeTestRule.onAllNodes(isToggleable())[1].assertIsNotEnabled()
        composeTestRule.onNodeWithText("Unlock selective page export with Kards Pro").performClick()
        assertThat(upsellClicked).isTrue()
    }
}
