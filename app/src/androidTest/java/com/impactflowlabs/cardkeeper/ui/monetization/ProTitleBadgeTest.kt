package com.impactflowlabs.cardkeeper.ui.monetization

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import com.impactflowlabs.cardkeeper.ui.home.KardsAppTitle
import org.junit.Rule
import org.junit.Test

class ProTitleBadgeTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun kardsAppTitle_freeUser_showsKardsOnly() {
        composeTestRule.setContent {
            MaterialTheme {
                KardsAppTitle(isPro = false)
            }
        }

        composeTestRule.onNodeWithText("Kards").assertIsDisplayed()
        composeTestRule.onNodeWithText("Pro").assertDoesNotExist()
    }

    @Test
    fun kardsAppTitle_proUser_showsKardsWithSmallProBadge() {
        composeTestRule.setContent {
            MaterialTheme {
                KardsAppTitle(isPro = true)
            }
        }

        composeTestRule.onNodeWithText("Kards").assertIsDisplayed()
        composeTestRule.onNodeWithText("Pro").assertIsDisplayed()
    }
}
