package com.impactflowlabs.cardkeeper.ui

import android.content.Context
import android.os.SystemClock
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.assertIsDisplayed
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry
import androidx.test.runner.lifecycle.Stage
import com.google.common.truth.Truth.assertThat
import com.impactflowlabs.cardkeeper.CardKeeperApplication
import com.impactflowlabs.cardkeeper.MainActivity
import com.impactflowlabs.cardkeeper.data.repository.UserPreferencesRepository
import com.impactflowlabs.cardkeeper.util.AutoLockTracker
import com.impactflowlabs.cardkeeper.util.KeyManager
import com.impactflowlabs.cardkeeper.util.installTestPassphrase
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.BeforeClass
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Emulator UI coverage for the Security & Auto-Lock fixes:
 * - "Immediately" must not lock right after unlock (no lock loop)
 * - "Immediately" locks on return from background
 * - a saved background timestamp locks a recreated activity for positive timeouts
 * - a quick return under the timeout stays unlocked
 */
@RunWith(AndroidJUnit4::class)
class AutoLockBehaviorUiTest {

    @get:Rule
    val composeTestRule = createEmptyComposeRule()

    private lateinit var app: CardKeeperApplication
    private lateinit var preferences: UserPreferencesRepository

    @Before
    fun setUp() {
        app = ApplicationProvider.getApplicationContext()
        preferences = app.container.userPreferencesRepository
        AutoLockTracker.clear(app)
        installTestPassphrase()
    }

    @After
    fun tearDown() {
        finishResumedActivities()
        AutoLockTracker.clear(app)
        runBlocking { preferences.saveAutoLockTimeout(DEFAULT_TIMEOUT_MINUTES) }
        installTestPassphrase()
    }

    @Test
    fun immediatelyTimeoutDoesNotLockRightAfterFreshUnlock() {
        runBlocking { preferences.saveAutoLockTimeout(0) }

        ActivityScenario.launch(MainActivity::class.java).use {
            composeTestRule.waitForText("Kards")
            composeTestRule.onNodeWithText("Kards").assertIsDisplayed()
            assertThat(KeyManager.isUnlocked()).isTrue()
        }
    }

    @Test
    fun immediatelyTimeoutLocksWhenAppReturnsFromBackground() {
        runBlocking { preferences.saveAutoLockTimeout(0) }

        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            composeTestRule.waitForText("Kards")
            assertThat(KeyManager.isUnlocked()).isTrue()

            scenario.moveToState(Lifecycle.State.CREATED)
            scenario.moveToState(Lifecycle.State.RESUMED)

            composeTestRule.waitUntil(5_000) { !KeyManager.isUnlocked() }
            assertThat(KeyManager.isUnlocked()).isFalse()
        }
    }

    @Test
    fun oneMinuteTimeoutStaysUnlockedOnQuickReturn() {
        runBlocking { preferences.saveAutoLockTimeout(1) }

        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            composeTestRule.waitForText("Kards")

            scenario.moveToState(Lifecycle.State.CREATED)
            scenario.moveToState(Lifecycle.State.RESUMED)

            composeTestRule.waitForText("Kards")
            assertThat(KeyManager.isUnlocked()).isTrue()
        }
    }

    @Test
    fun savedBackgroundTimestampLocksRecreatedActivityAfterTimeout() {
        runBlocking { preferences.saveAutoLockTimeout(1) }
        val expiredBackground = SystemClock.elapsedRealtime() - 2 * 60_000L
        app.getSharedPreferences(APP_META_PREFS, Context.MODE_PRIVATE)
            .edit()
            .putLong(LAST_BACKGROUND_KEY, expiredBackground)
            .apply()

        ActivityScenario.launch(MainActivity::class.java).use {
            composeTestRule.waitUntil(5_000) { !KeyManager.isUnlocked() }
            assertThat(KeyManager.isUnlocked()).isFalse()
        }
    }

    private fun finishResumedActivities() {
        runCatching {
            InstrumentationRegistry.getInstrumentation().runOnMainSync {
                ActivityLifecycleMonitorRegistry.getInstance()
                    .getActivitiesInStage(Stage.RESUMED)
                    .forEach { activity -> activity.finish() }
            }
        }
    }

    companion object {
        private const val DEFAULT_TIMEOUT_MINUTES = 1
        private const val APP_META_PREFS = "app_meta"
        private const val LAST_BACKGROUND_KEY = "last_background_at_elapsed"

        @JvmStatic
        @BeforeClass
        fun prepareVault() {
            prepareTestVault()
        }
    }
}
