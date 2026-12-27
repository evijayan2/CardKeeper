package com.impactflowlabs.cardkeeper.ui.monetization

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.google.common.truth.Truth.assertThat
import com.impactflowlabs.cardkeeper.monetization.EntitlementState
import com.impactflowlabs.cardkeeper.monetization.ProTrigger
import com.impactflowlabs.cardkeeper.ui.export.ExportRegionOption
import com.impactflowlabs.cardkeeper.ui.export.RegionExportPickerDialog
import org.junit.Rule
import org.junit.Test

class ProUpgradeBottomSheetTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun bottomSheet_showsTriggerCopyPriceAndOneTimeGuarantee_andRestores() {
        var restored = false
        var bought = false
        composeTestRule.setContent {
            MaterialTheme {
                ProUpgradeBottomSheet(
                    trigger = ProTrigger.SECOND_REGION_PACK,
                    proState = EntitlementState(
                        priceText = "$4.99",
                        storeAvailable = true,
                        canBuy = true
                    ),
                    onBuy = { bought = true },
                    onRestore = { restored = true },
                    onDismiss = {}
                )
            }
        }

        composeTestRule.onNodeWithText("Unlock more regions with Kards Pro").assertIsDisplayed()
        composeTestRule.onNodeWithText("One-Time Purchase — No Subscription").assertIsDisplayed()
        composeTestRule.onNodeWithText("$4.99 · one-time purchase").assertIsDisplayed()
        composeTestRule.onNodeWithText("Restore Purchases").performClick()
        composeTestRule.onNodeWithText("Unlock Kards Pro").performClick()
        assertThat(restored).isTrue()
        assertThat(bought).isTrue()
    }

    @Test
    fun bottomSheet_showsPendingBannerAndDisablesBuyOffline() {
        composeTestRule.setContent {
            MaterialTheme {
                ProUpgradeBottomSheet(
                    trigger = ProTrigger.CARD_LIMIT,
                    proState = EntitlementState(
                        isPending = true,
                        storeAvailable = false,
                        canBuy = false,
                        priceText = "$4.99"
                    ),
                    onBuy = {},
                    onRestore = {},
                    onDismiss = {}
                )
            }
        }

        composeTestRule.onNodeWithText("Save unlimited cards with Kards Pro").assertIsDisplayed()
        composeTestRule.onNodeWithText(
            "Payment pending — Pro will unlock automatically once Google Play confirms."
        ).assertIsDisplayed()
        composeTestRule.onNodeWithText("Unlock Kards Pro").assertIsNotEnabled()
    }

    @Test
    fun regionPicker_freeUserDefaultMultiRegion_showsUnlockProAndOpensPaywall() {
        var upsell = false
        var confirmed: Set<String>? = null
        composeTestRule.setContent {
            MaterialTheme {
                RegionExportPickerDialog(
                    regions = listOf(
                        ExportRegionOption("global", "Global", 2),
                        ExportRegionOption("in", "India", 1)
                    ),
                    isProUser = false,
                    onDismiss = {},
                    onRequestProUpgrade = { upsell = true },
                    onConfirm = { confirmed = it }
                )
            }
        }

        composeTestRule.onNodeWithText("Unlock Kards Pro").assertIsDisplayed().performClick()
        assertThat(upsell).isTrue()
        assertThat(confirmed).isNull()
    }

    @Test
    fun regionPicker_freeUserWithOneRegion_continuesToPasswordDialog() {
        var upsell = false
        var confirmed: Set<String>? = null
        composeTestRule.setContent {
            MaterialTheme {
                RegionExportPickerDialog(
                    regions = listOf(
                        ExportRegionOption("global", "Global", 2),
                        ExportRegionOption("in", "India", 1)
                    ),
                    isProUser = false,
                    onDismiss = {},
                    onRequestProUpgrade = { upsell = true },
                    onConfirm = { confirmed = it }
                )
            }
        }

        composeTestRule.onNodeWithText("India").performClick()
        composeTestRule.onNodeWithText("Continue").performClick()
        assertThat(upsell).isFalse()
        assertThat(confirmed).containsExactly("global")
    }

    @Test
    fun regionPicker_proUserCanConfirmMultipleRegions() {
        var confirmed: Set<String>? = null
        composeTestRule.setContent {
            MaterialTheme {
                RegionExportPickerDialog(
                    regions = listOf(
                        ExportRegionOption("global", "Global", 2),
                        ExportRegionOption("in", "India", 1)
                    ),
                    isProUser = true,
                    onDismiss = {},
                    onRequestProUpgrade = {},
                    onConfirm = { confirmed = it }
                )
            }
        }

        composeTestRule.onNodeWithText("Continue").performClick()
        assertThat(confirmed).containsExactly("global", "in")
    }
}
