package com.impactflowlabs.cardkeeper.ui

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.common.truth.Truth.assertThat
import com.impactflowlabs.cardkeeper.CardKeeperApplication
import com.impactflowlabs.cardkeeper.MainActivity
import com.impactflowlabs.cardkeeper.di.AppContainer
import com.impactflowlabs.cardkeeper.util.LegacyDocumentMigrationManager
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Emulator UI coverage for the startup migration retry path introduced with KARDS-217 / KARDS-304.
 * The first migration attempt fails, the retry screen must block the vault UI, and Try again
 * must run the real migration and load Home.
 */
@RunWith(AndroidJUnit4::class)
class StartupRetryUiTest {

    @get:Rule
    val composeTestRule = createEmptyComposeRule()

    private lateinit var app: CardKeeperApplication
    private lateinit var originalContainer: AppContainer

    @Before
    fun setUp() {
        app = ApplicationProvider.getApplicationContext()
        installTestPassphrase()
        originalContainer = app.container
        // Fail fast in setup when test app data was created with a different vault passphrase.
        originalContainer.documentRecordRepository.countAll()
    }

    @After
    fun tearDown() {
        app.container = originalContainer
    }

    @Test
    fun migrationFailure_showsRetryScreen_andTryAgainLoadsHome() {
        val failingContainer = FailingOnceContainer(originalContainer)
        app.container = failingContainer

        ActivityScenario.launch(MainActivity::class.java).use {
            composeTestRule.waitForText(STARTUP_ERROR_MESSAGE)
            composeTestRule.onNodeWithText(STARTUP_ERROR_MESSAGE).assertIsDisplayed()
            composeTestRule.onNodeWithText("Try again").assertIsDisplayed()
            composeTestRule.onNodeWithContentDescription("Add Item").assertDoesNotExist()

            composeTestRule.onNodeWithText("Try again").performClick()
            composeTestRule.waitForText("Kards")

            composeTestRule.onNodeWithText("Kards").assertIsDisplayed()
            composeTestRule.onNodeWithContentDescription("Add Item").assertIsDisplayed()
            composeTestRule.onNodeWithText(STARTUP_ERROR_MESSAGE).assertDoesNotExist()
            assertThat(failingContainer.migrationFailures).isEqualTo(1)
        }
    }

    /**
     * Delegates everything to the real container; fails the first legacy-migration access once,
     * after the image migration step has already completed.
     */
    private class FailingOnceContainer(
        private val delegate: AppContainer
    ) : AppContainer by delegate {
        var migrationFailures: Int = 0
            private set
        private var shouldFail = true

        override val legacyDocumentMigrationManager: LegacyDocumentMigrationManager
            get() {
                if (shouldFail) {
                    shouldFail = false
                    migrationFailures += 1
                    throw IllegalStateException("Simulated startup migration failure")
                }
                return delegate.legacyDocumentMigrationManager
            }
    }

    private companion object {
        const val STARTUP_ERROR_MESSAGE =
            "Kards could not prepare your vault. Your data is still safe. Try again."
    }
}
