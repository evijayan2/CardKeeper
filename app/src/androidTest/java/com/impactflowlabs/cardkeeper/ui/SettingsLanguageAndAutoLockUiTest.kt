package com.impactflowlabs.cardkeeper.ui

import android.app.LocaleManager
import android.os.Build
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.core.os.LocaleListCompat
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.google.common.truth.Truth.assertThat
import com.impactflowlabs.cardkeeper.CardKeeperApplication
import com.impactflowlabs.cardkeeper.MainActivity
import com.impactflowlabs.cardkeeper.data.repository.UserPreferencesRepository
import com.impactflowlabs.cardkeeper.util.AppLanguage
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.BeforeClass
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Emulator UI coverage for the Settings Appearance/Security sections:
 * - the language dropdown lists every tag from locales_config via AppLanguage.supportedTags()
 * - selecting a language applies the per-app locale
 * - selecting an auto-lock timeout persists it
 */
@RunWith(AndroidJUnit4::class)
class SettingsLanguageAndAutoLockUiTest {

    @get:Rule
    val composeTestRule = createEmptyComposeRule()

    private lateinit var app: CardKeeperApplication
    private lateinit var preferences: UserPreferencesRepository

    @Before
    fun setUp() {
        app = ApplicationProvider.getApplicationContext()
        preferences = app.container.userPreferencesRepository
        resetAppLocale()
        runBlocking { preferences.saveAutoLockTimeout(DEFAULT_TIMEOUT_MINUTES) }
    }

    @After
    fun tearDown() {
        resetAppLocale()
        runBlocking { preferences.saveAutoLockTimeout(DEFAULT_TIMEOUT_MINUTES) }
    }

    @Test
    fun languageDropdownListsEveryLocaleFromConfig() {
        val supported = AppLanguage.supportedTags(app)
        assertThat(supported).containsAtLeast("system", "en", "hi", "ta")

        openSettings {
            composeTestRule.onNodeWithTag(LANGUAGE_DROPDOWN_TAG).performScrollTo().performClick()
            supported.forEach { tag ->
                composeTestRule.waitForNode(hasTestTag("language_option_$tag"))
                composeTestRule.onNodeWithTag("language_option_$tag").assertIsDisplayed()
            }
            composeTestRule.onNodeWithTag("language_option_en").assertIsDisplayed()
        }
    }

    @Test
    fun selectingLanguageAppliesPerAppLocale() {
        openSettings {
            composeTestRule.onNodeWithTag(LANGUAGE_DROPDOWN_TAG).performScrollTo().performClick()
            composeTestRule.waitForNode(hasTestTag("language_option_hi"))
            composeTestRule.onNodeWithTag("language_option_hi").performClick()

            composeTestRule.waitUntil(5_000) {
                AppCompatDelegate.getApplicationLocales().toLanguageTags().startsWith("hi")
            }
            assertThat(AppCompatDelegate.getApplicationLocales().toLanguageTags()).startsWith("hi")
        }
    }

    @Test
    fun autoLockTimeoutSelectionPersists() {
        openSettings {
            composeTestRule.onNodeWithText("5 Minutes").performScrollTo().performClick()
            waitForTimeout(5)
            composeTestRule.onNodeWithText("5 Minutes").assertIsSelected()

            composeTestRule.onNodeWithText("Never").performScrollTo().performClick()
            waitForTimeout(-1)
            composeTestRule.onNodeWithText("Never").assertIsSelected()
        }
    }

    private fun openSettings(block: () -> Unit) {
        ActivityScenario.launch(MainActivity::class.java).use {
            composeTestRule.waitForText("Kards")
            composeTestRule.onNodeWithContentDescription("Settings").performClick()
            composeTestRule.waitForText("Settings")
            block()
        }
    }

    private fun waitForTimeout(expected: Int) {
        composeTestRule.waitUntil(5_000) {
            runBlocking { preferences.autoLockTimeout.first() } == expected
        }
    }

    private fun resetAppLocale() {
        InstrumentationRegistry.getInstrumentation().runOnMainSync {
            AppCompatDelegate.setApplicationLocales(LocaleListCompat.getEmptyLocaleList())
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                // Android 13+ stores the per-app locale in the framework; clear it there too.
                app.getSystemService(LocaleManager::class.java)
                    ?.applicationLocales = android.os.LocaleList.getEmptyLocaleList()
            }
        }
    }

    companion object {
        private const val LANGUAGE_DROPDOWN_TAG = "settings_language_dropdown"
        private const val DEFAULT_TIMEOUT_MINUTES = 1

        @JvmStatic
        @BeforeClass
        fun prepareVault() {
            prepareTestVault()
        }
    }
}
