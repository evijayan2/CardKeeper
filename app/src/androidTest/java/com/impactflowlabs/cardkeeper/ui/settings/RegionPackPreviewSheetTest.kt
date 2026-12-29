package com.impactflowlabs.cardkeeper.ui.settings

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.google.common.truth.Truth.assertThat
import com.impactflowlabs.cardkeeper.pack.DocumentTypePreview
import com.impactflowlabs.cardkeeper.pack.FieldPreview
import com.impactflowlabs.cardkeeper.pack.PackIndexEntry
import com.impactflowlabs.cardkeeper.pack.RegionPackPreview
import org.junit.Rule
import org.junit.Test

class RegionPackPreviewSheetTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private val globalPack = PackIndexEntry(
        packId = "global",
        displayName = "Global Essentials",
        version = "1.0.0",
        file = "global.pack.json",
        sha256 = "sha256-0",
        countryCode = "XX"
    )
    private val indiaPack = PackIndexEntry(
        packId = "in",
        displayName = "India Pack",
        version = "1.0.0",
        file = "in.pack.json",
        sha256 = "sha256-1",
        countryCode = "IN"
    )
    private val usPack = PackIndexEntry(
        packId = "us",
        displayName = "United States Pack",
        version = "1.0.0",
        file = "us.pack.json",
        sha256 = "sha256-2",
        countryCode = "US"
    )

    @Test
    fun regionSettingsSection_optionA_onlyInactiveRegionalPacksTriggerPreview() {
        val previewed = mutableListOf<String>()
        composeTestRule.setContent {
            MaterialTheme {
                RegionSettingsSection(
                    packs = listOf(globalPack, indiaPack, usPack),
                    enabledPackIds = setOf("global", "in"),
                    onTogglePack = { _, _ -> },
                    onPreviewPack = { previewed.add(it) }
                )
            }
        }

        composeTestRule.onNodeWithText("Global Essentials").performClick()
        composeTestRule.onNodeWithText("India Pack").performClick()
        composeTestRule.onNodeWithText("United States Pack").performClick()

        assertThat(previewed).containsExactly("us")
        composeTestRule.onNodeWithText("Version 1.0.0 · Tap to preview").assertIsDisplayed()
    }

    @Test
    fun previewSheet_showsDocumentsModesProtectedFields_andDelegatesEnable() {
        var enabled = false
        var dismissed = false
        val preview = RegionPackPreview(
            packId = "us",
            displayName = "United States Pack",
            countryCode = "US",
            version = "1.0.0",
            documents = listOf(
                DocumentTypePreview(
                    qualifiedTypeId = "us:drivers_license",
                    displayName = "Driver's License",
                    category = "identity",
                    captureModes = listOf("mlkit_text"),
                    supportedScans = listOf("photo", "pdf417"),
                    fields = listOf(
                        FieldPreview("license_number", "License Number", sensitive = true, required = true),
                        FieldPreview("expiry_date", "Expiry Date", sensitive = false, required = false)
                    ),
                    isDegraded = false
                )
            )
        )

        composeTestRule.setContent {
            MaterialTheme {
                RegionPackPreviewSheet(
                    title = "United States Pack",
                    version = "1.0.0",
                    countryCode = "US",
                    preview = preview,
                    isLoading = false,
                    onEnable = { enabled = true },
                    onDismiss = { dismissed = true }
                )
            }
        }

        composeTestRule.onNodeWithText("Driver's License").assertIsDisplayed()
        composeTestRule.onNodeWithText("Capture: Photo · PDF417 · OCR").assertIsDisplayed()
        composeTestRule.onNodeWithText("Fields: License Number (protected), Expiry Date").assertIsDisplayed()
        composeTestRule.onNodeWithText("Enable United States Pack").performClick()
        composeTestRule.onNodeWithText("Close").performClick()

        assertThat(enabled).isTrue()
        assertThat(dismissed).isTrue()
    }

    @Test
    fun previewSheet_unavailablePack_disablesEnableAndShowsReason() {
        val preview = RegionPackPreview(
            packId = "us",
            displayName = "United States Pack",
            countryCode = "US",
            version = "1.0.0",
            documents = emptyList(),
            failureReason = "Checksum mismatch"
        )

        composeTestRule.setContent {
            MaterialTheme {
                RegionPackPreviewSheet(
                    title = "United States Pack",
                    version = "1.0.0",
                    countryCode = "US",
                    preview = preview,
                    isLoading = false,
                    onEnable = {},
                    onDismiss = {}
                )
            }
        }

        composeTestRule.onNodeWithText("Checksum mismatch").assertIsDisplayed()
        composeTestRule.onNodeWithText("Enable United States Pack").assertIsNotEnabled()
    }

    @Test
    fun previewSheet_requiresPro_showsUnlockCta() {
        val preview = RegionPackPreview(
            packId = "us",
            displayName = "United States Pack",
            countryCode = "US",
            version = "1.0.0",
            documents = listOf(
                DocumentTypePreview(
                    qualifiedTypeId = "us:drivers_license",
                    displayName = "Driver's License",
                    category = "identity",
                    captureModes = listOf("mlkit_text"),
                    supportedScans = listOf("photo", "pdf417"),
                    fields = listOf(
                        FieldPreview("license_number", "License Number", sensitive = true, required = true)
                    ),
                    isDegraded = false
                )
            )
        )

        composeTestRule.setContent {
            MaterialTheme {
                RegionPackPreviewSheet(
                    title = "United States Pack",
                    version = "1.0.0",
                    countryCode = "US",
                    preview = preview,
                    isLoading = false,
                    requiresPro = true,
                    onEnable = {},
                    onDismiss = {}
                )
            }
        }

        composeTestRule.onNodeWithText("Pro").assertIsDisplayed()
        composeTestRule.onNodeWithText("Unlock with Kards Pro").assertIsDisplayed()
    }

    @Test
    fun previewSheet_localizedTitleWithoutPackSuffix_usesCleanEnableLabel() {
        val preview = RegionPackPreview(
            packId = "in",
            displayName = "भारत",
            countryCode = "IN",
            version = "1.0.0",
            documents = listOf(
                DocumentTypePreview(
                    qualifiedTypeId = "in:aadhaar",
                    displayName = "आधार कार्ड",
                    category = "identity",
                    captureModes = listOf("mlkit_text"),
                    supportedScans = listOf("photo", "qr"),
                    fields = listOf(
                        FieldPreview("uid", "Aadhaar Number", sensitive = true, required = true)
                    ),
                    isDegraded = false
                )
            )
        )

        composeTestRule.setContent {
            MaterialTheme {
                RegionPackPreviewSheet(
                    title = "भारत",
                    version = "1.0.0",
                    countryCode = "IN",
                    preview = preview,
                    isLoading = false,
                    onEnable = {},
                    onDismiss = {}
                )
            }
        }

        composeTestRule.onNodeWithText("Enable").assertIsDisplayed()
    }

    @Test
    fun previewSheet_explicitEnableLabel_overridesDefaultFallback() {
        val preview = RegionPackPreview(
            packId = "in",
            displayName = "भारत",
            countryCode = "IN",
            version = "1.0.0",
            documents = listOf(
                DocumentTypePreview(
                    qualifiedTypeId = "in:aadhaar",
                    displayName = "आधार कार्ड",
                    category = "identity",
                    captureModes = listOf("mlkit_text"),
                    supportedScans = listOf("photo", "qr"),
                    fields = listOf(
                        FieldPreview("uid", "Aadhaar Number", sensitive = true, required = true)
                    ),
                    isDegraded = false
                )
            )
        )

        composeTestRule.setContent {
            MaterialTheme {
                RegionPackPreviewSheet(
                    title = "भारत",
                    version = "1.0.0",
                    countryCode = "IN",
                    preview = preview,
                    isLoading = false,
                    enableLabel = "Enable भारत",
                    onEnable = {},
                    onDismiss = {}
                )
            }
        }

        composeTestRule.onNodeWithText("Enable भारत").assertIsDisplayed()
    }
}
