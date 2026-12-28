package com.impactflowlabs.cardkeeper.ui

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import com.google.common.truth.Truth.assertThat
import com.impactflowlabs.cardkeeper.pack.DocumentFieldDefinition
import com.impactflowlabs.cardkeeper.pack.DocumentTypeDefinition
import com.impactflowlabs.cardkeeper.pack.ResolvedDocumentType
import com.impactflowlabs.cardkeeper.ui.document.DynamicDocumentForm
import com.impactflowlabs.cardkeeper.ui.theme.CardKeeperTheme
import org.junit.Rule
import org.junit.Test

class NfcScanButtonUiTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun sampleType(supportedScans: List<String>) = ResolvedDocumentType(
        packId = "global",
        packVersion = "1.0.0",
        qualifiedTypeId = "global:credit_card",
        definition = DocumentTypeDefinition(
            typeId = "credit_card",
            category = "finance",
            displayName = "Credit Card",
            supportedScans = supportedScans,
            fields = listOf(
                DocumentFieldDefinition(
                    key = "card_number",
                    label = "Card Number",
                    sensitive = true,
                    required = true
                )
            )
        ),
        effectiveCaptureModes = listOf("nfc_emv", "mlkit_text", "photo", "manual"),
        effectiveSupportedScans = supportedScans,
        isDegraded = false,
        countryCode = "XX"
    )

    @Test
    fun nfcButtonStaysVisibleAndDisabledWhenUnsupported() {
        var clicked = false
        composeRule.setContent {
            CardKeeperTheme {
                DynamicDocumentForm(
                    docType = sampleType(listOf("photo", "nfc")),
                    fieldValues = emptyMap(),
                    onFieldChange = { _, _ -> },
                    onScanFront = {},
                    onScanBack = {},
                    onSave = {},
                    onScanNfc = { clicked = true },
                    nfcSupported = false
                )
            }
        }

        composeRule.onNodeWithTag("nfc_scan_button")
            .assertIsDisplayed()
            .assertIsNotEnabled()
        composeRule.onNodeWithTag("nfc_unsupported_hint")
            .assertIsDisplayed()
        assertThat(clicked).isFalse()
    }

    @Test
    fun nfcButtonEnabledAndClickableWhenSupported() {
        var clicked = false
        composeRule.setContent {
            CardKeeperTheme {
                DynamicDocumentForm(
                    docType = sampleType(listOf("photo", "nfc")),
                    fieldValues = emptyMap(),
                    onFieldChange = { _, _ -> },
                    onScanFront = {},
                    onScanBack = {},
                    onSave = {},
                    onScanNfc = { clicked = true },
                    nfcSupported = true
                )
            }
        }

        composeRule.onNodeWithTag("nfc_scan_button")
            .assertIsDisplayed()
            .assertIsEnabled()
            .performClick()
        assertThat(clicked).isTrue()
    }

    @Test
    fun nfcButtonHiddenWhenTypeDoesNotDeclareNfcScan() {
        composeRule.setContent {
            CardKeeperTheme {
                DynamicDocumentForm(
                    docType = sampleType(listOf("photo")),
                    fieldValues = emptyMap(),
                    onFieldChange = { _, _ -> },
                    onScanFront = {},
                    onScanBack = {},
                    onSave = {},
                    onScanNfc = {},
                    nfcSupported = true
                )
            }
        }

        composeRule.onNodeWithTag("nfc_scan_button").assertDoesNotExist()
    }
}
