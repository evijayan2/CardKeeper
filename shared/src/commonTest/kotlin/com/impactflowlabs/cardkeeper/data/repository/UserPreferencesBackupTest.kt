package com.impactflowlabs.cardkeeper.data.repository

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.mutablePreferencesOf
import com.impactflowlabs.cardkeeper.data.model.BackupPreferences
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

class UserPreferencesBackupTest {

    private class InMemoryDataStore(
        initial: Preferences = mutablePreferencesOf()
    ) : DataStore<Preferences> {
        private val state = MutableStateFlow(initial)
        override val data: Flow<Preferences> = state

        override suspend fun updateData(transform: suspend (t: Preferences) -> Preferences): Preferences {
            val updated = transform(state.value)
            state.value = updated
            return updated
        }
    }

    @Test
    fun exportPreferences_returnsEffectiveDefaultsWhenUnset() = runTest {
        val repo = UserPreferencesRepository(InMemoryDataStore())

        val snapshot = repo.exportPreferences()

        assertEquals(
            BackupPreferences(
                themeMode = "SYSTEM",
                dateFormat = "DEFAULT",
                notificationsEnabled = true,
                reminder1Days = 21,
                reminder2Days = 11,
                reminder3Days = 1,
                autoLockTimeout = 1
            ),
            snapshot
        )
    }

    @Test
    fun restorePreferences_updatesAllValidFieldsAtomically() = runTest {
        val repo = UserPreferencesRepository(InMemoryDataStore())
        repo.saveReminder1Days(30)

        repo.restorePreferences(
            BackupPreferences(
                themeMode = "DARK",
                dateFormat = "CUSTOM",
                notificationsEnabled = false,
                reminder1Days = 20,
                reminder2Days = 10,
                reminder3Days = 2,
                autoLockTimeout = 5
            )
        )

        assertEquals("DARK", repo.themeMode.first())
        assertEquals("CUSTOM", repo.dateFormat.first())
        assertEquals(false, repo.notificationsEnabled.first())
        assertEquals(20, repo.reminder1Days.first())
        assertEquals(10, repo.reminder2Days.first())
        assertEquals(2, repo.reminder3Days.first())
        assertEquals(5, repo.autoLockTimeout.first())
    }

    @Test
    fun restorePreferences_ignoresNullAndInvalidValues() = runTest {
        val repo = UserPreferencesRepository(InMemoryDataStore())
        repo.saveReminder1Days(20)
        repo.saveThemeMode("LIGHT")
        repo.saveDateFormat("SYSTEM")
        repo.saveAutoLockTimeout(15)

        repo.restorePreferences(
            BackupPreferences(
                themeMode = "INVALID",
                dateFormat = "BAD",
                notificationsEnabled = null,
                reminder1Days = -5,
                reminder2Days = null,
                reminder3Days = 0,
                autoLockTimeout = 999
            )
        )

        assertEquals("LIGHT", repo.themeMode.first())
        assertEquals("SYSTEM", repo.dateFormat.first())
        assertEquals(true, repo.notificationsEnabled.first())
        assertEquals(20, repo.reminder1Days.first())
        assertEquals(11, repo.reminder2Days.first())
        assertEquals(0, repo.reminder3Days.first())
        assertEquals(15, repo.autoLockTimeout.first())
    }

    @Test
    fun notificationPromptShown_defaultsFalseAndPersistsTrue() = runTest {
        val repo = UserPreferencesRepository(InMemoryDataStore())

        assertEquals(false, repo.notificationPromptShown.first())

        repo.saveNotificationPromptShown()

        assertEquals(true, repo.notificationPromptShown.first())
        assertEquals(true, repo.notificationsEnabled.first())
    }

    @Test
    fun notificationPromptSkip_persistsDisabledAndShown() = runTest {
        val repo = UserPreferencesRepository(InMemoryDataStore())

        repo.saveNotificationPromptShown()
        repo.saveNotificationsEnabled(false)

        assertEquals(true, repo.notificationPromptShown.first())
        assertEquals(false, repo.notificationsEnabled.first())
    }
}
