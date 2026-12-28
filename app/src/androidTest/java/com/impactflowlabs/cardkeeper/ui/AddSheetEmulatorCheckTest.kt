package com.impactflowlabs.cardkeeper.ui

import android.graphics.Bitmap
import android.os.SystemClock
import android.util.Log
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.semantics.getOrNull
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.platform.app.InstrumentationRegistry
import com.impactflowlabs.cardkeeper.CardKeeperApplication
import com.impactflowlabs.cardkeeper.MainActivity
import com.impactflowlabs.cardkeeper.billing.BillingGateway
import com.impactflowlabs.cardkeeper.billing.BillingGatewayResult
import com.impactflowlabs.cardkeeper.billing.BillingPurchase
import com.impactflowlabs.cardkeeper.billing.GatewayPurchaseState
import com.impactflowlabs.cardkeeper.monetization.KARDS_PRO_SKU
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.BeforeClass
import org.junit.Rule
import org.junit.Test
import java.io.File
import java.io.FileOutputStream

/** Temporary emulator check for Add / Scan sheet search and auto-select timing. */
class AddSheetEmulatorCheckTest {

    companion object {
        @JvmStatic
        @BeforeClass
        fun setupClass() {
            prepareTestVault()
        }
    }

    @get:Rule
    val composeTestRule = createEmptyComposeRule()

    private lateinit var app: CardKeeperApplication

    @Test
    fun searchFiltersAndAutoSelectsUniqueMatchAfterDelay() {
        app = ApplicationProvider.getApplicationContext()
        runBlocking {
            val prefs = app.container.userPreferencesRepository
            prefs.applyInitialRegionSelection("us")
            prefs.setRegionPackEnabled("us", true)
            prefs.setRegionPackEnabled("in", true)
        }

        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                activity.window.clearFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE)
            }
            grantPro(app)
            composeTestRule.waitForText("Kards", 15_000)
            composeTestRule.onNodeWithContentDescription("Add Item").performClick()
            composeTestRule.waitForText("Scan Document", 10_000)
            composeTestRule.waitUntil(5_000) {
                composeTestRule.onAllNodesWithTag("add_sheet_search").fetchSemanticsNodes().isNotEmpty()
            }
            settle(500)
            capture("add-sheet-open")

            val search = composeTestRule.onNodeWithTag("add_sheet_search")

            // Multiple matches: filter only, no auto-select.
            search.performTextReplacement("card")
            composeTestRule.waitForText("Credit Card", 5_000)
            settle(900)
            assertTrue(
                "Sheet must stay open for multiple matches",
                composeTestRule.onAllNodesWithTag("add_sheet_search").fetchSemanticsNodes().isNotEmpty()
            )
            assertTrue(
                "Filtered sheet should hide non-matching items",
                composeTestRule.onAllNodesWithText("Passport").fetchSemanticsNodes().isEmpty()
            )
            capture("add-sheet-search-card")

            // Unique match from a disabled region filter: auto-select after ~500 ms.
            val start = SystemClock.uptimeMillis()
            search.performTextReplacement("aadhaar")
            Thread.sleep(180)
            val elapsedAtCheck = SystemClock.uptimeMillis() - start
            val stillOpen = composeTestRule.onAllNodesWithTag("add_sheet_search").fetchSemanticsNodes().isNotEmpty()
            Log.i("AddSheetCheck", "after ${elapsedAtCheck}ms sheetStillOpen=$stillOpen")
            assertTrue("Auto-select fired too early (at ${elapsedAtCheck}ms)", stillOpen)

            // Do not poll or wait for idle here: let the app run and the real delay finish.
            Thread.sleep(2_000)
            val elapsed = SystemClock.uptimeMillis() - start
            val stillThere = composeTestRule
                .onAllNodesWithTag("add_sheet_search")
                .fetchSemanticsNodes()
                .isNotEmpty()
            Log.i("AddSheetCheck", "after sleep elapsed=${elapsed}ms sheetPresent=$stillThere")
            assertTrue("Sheet should close after auto-select, took ${elapsed}ms", !stillThere)
            assertTrue("Auto-select took ${elapsed}ms, expected >= 450ms", elapsed >= 450)
            composeTestRule.waitForText("Add Aadhaar Card", 5_000)
            settle(300)
            capture("add-sheet-after-autoselect")
        }
    }

    private fun settle(extraMs: Long = 450) {
        runCatching { composeTestRule.waitForIdle() }
        Thread.sleep(extraMs)
    }

    private fun capture(name: String) {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val shot: Bitmap = instrumentation.uiAutomation.takeScreenshot()
            ?: error("Screenshot failed for $name")
        val dir = File(app.getExternalFilesDir(null), "add_sheet_check").apply { mkdirs() }
        val out = File(dir, "$name.png")
        FileOutputStream(out).use { stream -> shot.compress(Bitmap.CompressFormat.PNG, 100, stream) }
        Log.i("AddSheetCheck", "Saved ${out.absolutePath}")
    }

    private fun grantPro(app: CardKeeperApplication) {
        val repo = app.container.billingRepository
        val gatewayField = repo.javaClass.getDeclaredField("gateway").apply { isAccessible = true }
        val gateway = gatewayField.get(repo) as BillingGateway
        gateway.onPurchasesUpdated?.invoke(
            BillingGatewayResult.Success(
                listOf(
                    BillingPurchase(
                        products = listOf(KARDS_PRO_SKU),
                        purchaseToken = "synthetic-check-token",
                        purchaseState = GatewayPurchaseState.PURCHASED,
                        isAcknowledged = true
                    )
                )
            )
        )
        val deadline = System.currentTimeMillis() + 4_000
        while (!repo.isPro.value && System.currentTimeMillis() < deadline) {
            Thread.sleep(50)
        }
    }
}
