package com.impactflowlabs.cardkeeper.ui

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.common.truth.Truth.assertThat
import com.impactflowlabs.cardkeeper.CardKeeperApplication
import com.impactflowlabs.cardkeeper.MainActivity
import com.impactflowlabs.cardkeeper.billing.BillingGateway
import com.impactflowlabs.cardkeeper.billing.BillingGatewayResult
import com.impactflowlabs.cardkeeper.billing.BillingPurchase
import com.impactflowlabs.cardkeeper.billing.EntitlementCache
import com.impactflowlabs.cardkeeper.billing.EntitlementCacheStore
import com.impactflowlabs.cardkeeper.billing.GatewayPurchaseState
import com.impactflowlabs.cardkeeper.data.model.DocumentRecord
import com.impactflowlabs.cardkeeper.data.repository.DocumentRecordRepository
import com.impactflowlabs.cardkeeper.monetization.KARDS_PRO_SKU
import com.impactflowlabs.cardkeeper.ui.viewmodel.PIN_LIMIT_MESSAGE
import com.impactflowlabs.cardkeeper.ui.viewmodel.PRO_PIN_LIMIT_MESSAGE
import org.junit.After
import org.junit.Before
import org.junit.BeforeClass
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * KARDS-307 emulator coverage: pin a card into the Active Trip strip, unpin it from the
 * strip, confirm that Free users are capped at 4 pins, and confirm that Pro users can pin
 * up to 10 cards with the 11th refused (Option A).
 */
@RunWith(AndroidJUnit4::class)
class PinnedQuickActionsUiTest {

    @get:Rule
    val composeTestRule = createEmptyComposeRule()

    private lateinit var app: CardKeeperApplication
    private lateinit var repository: DocumentRecordRepository

    @Before
    fun setUp() {
        app = ApplicationProvider.getApplicationContext()
        repository = app.container.documentRecordRepository
        clearAllDocumentRecords(app)
    }

    @After
    fun tearDown() {
        runCatching { clearAllDocumentRecords(app) }
        runCatching { revokePro() }
    }

    @Test
    fun pinFromCardActionsAddsCardToActiveTripStripAndUnpinRemovesIt() {
        seedRecord(id = "doc:pin-1", title = "Pinned One")

        launchMainActivity {
            composeTestRule.onNodeWithContentDescription("Actions for Pinned One").performClick()
            composeTestRule.waitForText("Pin to Active Trip")
            composeTestRule.onNodeWithText("Pin to Active Trip").performClick()

            composeTestRule.waitForText("Active Trip")
            waitForPinned("doc:pin-1", pinned = true)
            composeTestRule.waitUntil(5_000) {
                composeTestRule.onAllNodesWithText("Pinned One").fetchSemanticsNodes().size >= 2
            }

            composeTestRule.onNodeWithContentDescription("Unpin Pinned One").performClick()

            waitForPinned("doc:pin-1", pinned = false)
            composeTestRule.waitUntil(5_000) {
                composeTestRule.onAllNodesWithText("Active Trip").fetchSemanticsNodes().isEmpty()
            }
            composeTestRule.onNodeWithText("Pinned One").assertIsDisplayed()
        }
    }

    @Test
    fun fifthPinIsRefusedWithLimitMessage() {
        (1..4).forEach { index ->
            seedRecord(id = "doc:pinned-$index", title = "Pinned $index", isPinned = true)
        }
        seedRecord(id = "doc:candidate-5", title = "Candidate Five")

        launchMainActivity {
            composeTestRule.waitForText("Active Trip")
            composeTestRule.onNodeWithContentDescription("Actions for Candidate Five").performClick()
            composeTestRule.waitForText("Pin to Active Trip")
            composeTestRule.onNodeWithText("Pin to Active Trip").performClick()

            composeTestRule.waitForText(PIN_LIMIT_MESSAGE)
            composeTestRule.onNodeWithText(PIN_LIMIT_MESSAGE).assertIsDisplayed()
            assertThat(record("doc:candidate-5")?.isPinned).isFalse()

            composeTestRule.waitUntil(5_000) {
                composeTestRule.onAllNodesWithText("Active Trip").fetchSemanticsNodes().isNotEmpty()
            }
        }
    }

    @Test
    fun proUserCanPinUpToTenCardsAndEleventhPinIsRefused() {
        (1..9).forEach { index ->
            val num = index.toString().padStart(2, '0')
            seedRecord(id = "doc:pro-pinned-$num", title = "Pro Pinned $num", isPinned = true)
        }
        // Prefix with AA* so both candidates sort to the top of the list without scrolling.
        seedRecord(id = "doc:pro-candidate-10", title = "AAA Candidate Ten")
        seedRecord(id = "doc:pro-candidate-11", title = "AAB Candidate Eleven")
        grantPro()

        launchMainActivity {
            composeTestRule.waitForText("Active Trip")
            composeTestRule.waitForText("Pro")

            composeTestRule.onNodeWithContentDescription("Actions for AAA Candidate Ten").performClick()
            composeTestRule.waitForText("Pin to Active Trip")
            composeTestRule.onNodeWithText("Pin to Active Trip").performClick()
            waitForPinned("doc:pro-candidate-10", pinned = true)

            composeTestRule.onNodeWithContentDescription("Actions for AAB Candidate Eleven").performClick()
            composeTestRule.waitForText("Pin to Active Trip")
            composeTestRule.onNodeWithText("Pin to Active Trip").performClick()

            composeTestRule.waitForText(PRO_PIN_LIMIT_MESSAGE)
            composeTestRule.onNodeWithText(PRO_PIN_LIMIT_MESSAGE).assertIsDisplayed()
            assertThat(record("doc:pro-candidate-11")?.isPinned).isFalse()
            assertThat(repository.getAll().count { it.isPinned }).isEqualTo(10)
        }
    }

    /** Grants Pro through the billing gateway update callback, as Play would deliver it. */
    private fun grantPro() {
        val billing = app.container.billingRepository
        val gatewayField = billing.javaClass.getDeclaredField("gateway").apply { isAccessible = true }
        val gateway = gatewayField.get(billing) as BillingGateway
        gateway.onPurchasesUpdated?.invoke(
            BillingGatewayResult.Success(
                listOf(
                    BillingPurchase(
                        products = listOf(KARDS_PRO_SKU),
                        purchaseToken = "synthetic-pin-test-token",
                        purchaseState = GatewayPurchaseState.PURCHASED,
                        isAcknowledged = true
                    )
                )
            )
        )
        val deadline = System.currentTimeMillis() + 4_000
        while (!billing.isPro.value && System.currentTimeMillis() < deadline) {
            Thread.sleep(50)
        }
        assertThat(billing.isPro.value).isTrue()
    }

    /** Clears any Pro state granted by a test so it cannot leak into later tests. */
    private fun revokePro() {
        val billing = app.container.billingRepository
        val cacheStoreField = billing.javaClass.getDeclaredField("cacheStore").apply { isAccessible = true }
        (cacheStoreField.get(billing) as EntitlementCacheStore).delete()
        val cacheField = billing.javaClass.getDeclaredField("cache").apply { isAccessible = true }
        cacheField.set(billing, EntitlementCache())
        billing.javaClass.getDeclaredMethod("publish").apply { isAccessible = true }.invoke(billing)
    }

    private fun launchMainActivity(block: () -> Unit) {
        ActivityScenario.launch(MainActivity::class.java).use {
            composeTestRule.waitForText("Kards")
            block()
        }
    }

    private fun record(id: String): DocumentRecord? =
        repository.getAll().firstOrNull { it.id == id }

    private fun waitForPinned(id: String, pinned: Boolean) {
        composeTestRule.waitUntil(5_000) { record(id)?.isPinned == pinned }
    }

    private fun seedRecord(id: String, title: String, isPinned: Boolean = false) {
        val now = 1_700_000_000_000L
        repository.upsert(
            DocumentRecord(
                id = id,
                qualifiedTypeId = "global:credit_card",
                packId = "global",
                category = "finance",
                displayTitle = title,
                fieldsJson = """{"card_number":"4111111111111111","issuer":"$title"}""",
                isPinned = isPinned,
                createdAt = now,
                updatedAt = now
            )
        )
    }

    companion object {
        @JvmStatic
        @BeforeClass
        fun prepareVault() {
            prepareTestVault()
        }
    }
}
