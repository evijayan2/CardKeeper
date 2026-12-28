package com.impactflowlabs.cardkeeper.ui.polish

import com.google.common.truth.Truth.assertThat
import com.impactflowlabs.cardkeeper.data.model.SearchResult
import com.impactflowlabs.cardkeeper.ui.auth.WELCOME_PRIVACY_POINTS
import com.impactflowlabs.cardkeeper.ui.scanner.isCameraPermissionPermanentlyDenied
import com.impactflowlabs.cardkeeper.ui.search.formatCategoryBadgeLabel
import com.impactflowlabs.cardkeeper.ui.search.matchesCategoryFilter
import org.junit.jupiter.api.Test

class Story4PolishTest {

    @Test
    fun `isCameraPermissionPermanentlyDenied handles temporary, permanent, and missing-activity states`() {
        assertThat(
                isCameraPermissionPermanentlyDenied(
                        hasPermission = true,
                        hasRequestedPermission = true,
                        shouldShowRationale = false
                )
        ).isFalse()

        assertThat(
                isCameraPermissionPermanentlyDenied(
                        hasPermission = false,
                        hasRequestedPermission = false,
                        shouldShowRationale = false
                )
        ).isFalse()

        assertThat(
                isCameraPermissionPermanentlyDenied(
                        hasPermission = false,
                        hasRequestedPermission = true,
                        shouldShowRationale = true
                )
        ).isFalse()

        assertThat(
                isCameraPermissionPermanentlyDenied(
                        hasPermission = false,
                        hasRequestedPermission = true,
                        shouldShowRationale = false
                )
        ).isTrue()

        // Missing Activity context falls back safely to non-permanent denial
        assertThat(
                isCameraPermissionPermanentlyDenied(
                        hasPermission = false,
                        hasRequestedPermission = true,
                        shouldShowRationale = null
                )
        ).isFalse()
    }

    @Test
    fun `formatCategoryBadgeLabel maps raw enum and legacy strings to human-readable labels`() {
        assertThat(formatCategoryBadgeLabel("Finance", "CREDIT_CARD")).isEqualTo("Credit Card")
        assertThat(formatCategoryBadgeLabel("Finance", "DEBIT_CARD")).isEqualTo("Debit Card")
        assertThat(formatCategoryBadgeLabel("Finance", "BANK_ACCOUNT")).isEqualTo("Bank Account")
        assertThat(formatCategoryBadgeLabel("Identity", "DRIVER_LICENSE")).isEqualTo("Driver License")
        assertThat(formatCategoryBadgeLabel("Identity", "INSURANCE_MEDICAL"))
                .isEqualTo("Medical Insurance")
        assertThat(formatCategoryBadgeLabel("Identity", "MEDICAL_INSURANCE"))
                .isEqualTo("Medical Insurance")
        assertThat(formatCategoryBadgeLabel("Aadhar", null)).isEqualTo("Aadhaar Card")
        assertThat(formatCategoryBadgeLabel("Pan Card", null)).isEqualTo("PAN Card")
        assertThat(formatCategoryBadgeLabel("Passport", "PASSPORT")).isEqualTo("Passport")
        assertThat(formatCategoryBadgeLabel("Green Card", "GREEN_CARD")).isEqualTo("Green Card")
        assertThat(formatCategoryBadgeLabel("Gift Card", "GIFT_CARD")).isEqualTo("Gift Card")
        assertThat(formatCategoryBadgeLabel("Rewards", "REWARDS_CARD")).isEqualTo("Rewards Card")
        assertThat(formatCategoryBadgeLabel("Rewards", "REWARD_CARD")).isEqualTo("Rewards Card")
        assertThat(formatCategoryBadgeLabel("Rewards", null)).isEqualTo("Rewards")
        assertThat(formatCategoryBadgeLabel("Finance", null)).isEqualTo("Finance")
        assertThat(formatCategoryBadgeLabel("", null)).isEqualTo("Document")
        assertThat(formatCategoryBadgeLabel("   ", "   ")).isEqualTo("Document")
        assertThat(formatCategoryBadgeLabel("CUSTOM_DOC_TYPE", null)).isEqualTo("Custom Doc Type")
    }

    @Test
    fun `matchesCategoryFilter filters search results by quick category chip`() {
        val creditCard =
                SearchResult(
                        id = "doc:1",
                        title = "Chase Sapphire",
                        subtitle = "Visa",
                        type = "Finance",
                        originalType = "CREDIT_CARD"
                )
        val driverLicense =
                SearchResult(
                        id = "doc:2",
                        title = "DRIVER LICENSE",
                        subtitle = "Priya",
                        type = "Identity",
                        originalType = "DRIVER_LICENSE"
                )
        val aadhaar =
                SearchResult(
                        id = "doc:3",
                        title = "Aadhaar Card",
                        subtitle = "Priya",
                        type = "Aadhar",
                        originalType = "AADHAR"
                )
        val passport =
                SearchResult(
                        id = "doc:4",
                        title = "Passport",
                        subtitle = "Marcus",
                        type = "Passport",
                        originalType = "PASSPORT"
                )
        val giftCard =
                SearchResult(
                        id = "doc:5",
                        title = "Starbucks",
                        subtitle = "GC",
                        type = "Gift Card",
                        originalType = "GIFT_CARD"
                )

        assertThat(matchesCategoryFilter(creditCard, null)).isTrue()
        assertThat(matchesCategoryFilter(creditCard, "")).isTrue()

        assertThat(matchesCategoryFilter(creditCard, "Finance")).isTrue()
        assertThat(matchesCategoryFilter(passport, "Finance")).isFalse()

        assertThat(matchesCategoryFilter(driverLicense, "Identity")).isTrue()
        assertThat(matchesCategoryFilter(aadhaar, "Identity")).isTrue()
        assertThat(matchesCategoryFilter(creditCard, "Identity")).isFalse()

        assertThat(matchesCategoryFilter(passport, "Travel")).isTrue()
        assertThat(matchesCategoryFilter(giftCard, "Travel")).isFalse()

        val rewardsCard =
                SearchResult(
                        id = "doc:6",
                        title = "Target Circle",
                        subtitle = "Rewards",
                        type = "Rewards",
                        originalType = "REWARDS_CARD"
                )

        assertThat(matchesCategoryFilter(giftCard, "Rewards")).isTrue()
        assertThat(matchesCategoryFilter(rewardsCard, "Rewards")).isTrue()
        assertThat(matchesCategoryFilter(driverLicense, "Rewards")).isFalse()
    }

    @Test
    fun `WELCOME_PRIVACY_POINTS exposes the 3-point local-privacy summary`() {
        assertThat(WELCOME_PRIVACY_POINTS)
                .containsExactly("On-device only", "Hardware-encrypted", "Zero cloud")
                .inOrder()
    }
}
