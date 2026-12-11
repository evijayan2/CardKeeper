package com.impactflowlabs.cardkeeper.data.repository

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import androidx.datastore.core.IOException

private const val USER_PREFERENCES_NAME = "user_preferences"

class UserPreferencesRepository(private val dataStore: DataStore<Preferences>) {

    private object PreferencesKeys {
        val THEME_MODE = stringPreferencesKey("theme_mode") // "LIGHT", "DARK", "SYSTEM"
        val DATE_FORMAT = stringPreferencesKey("date_format") // "DEFAULT", "SYSTEM", "CUSTOM"
        val NOTIFICATIONS_ENABLED = booleanPreferencesKey("notifications_enabled")
        val REMINDER_1_DAYS = intPreferencesKey("reminder_1_days")
        val REMINDER_2_DAYS = intPreferencesKey("reminder_2_days")
        val REMINDER_3_DAYS = intPreferencesKey("reminder_3_days")
        val AUTO_LOCK_TIMEOUT = intPreferencesKey("auto_lock_timeout")
    }

    val themeMode: Flow<String> = dataStore.data
        .catch { exception ->
            if (exception is IOException) {
                emit(emptyPreferences())
            } else {
                throw exception
            }
        }
        .map { preferences ->
            preferences[PreferencesKeys.THEME_MODE] ?: "SYSTEM"
        }

    val dateFormat: Flow<String> = dataStore.data
        .catch { exception ->
             if (exception is IOException) {
                emit(emptyPreferences())
            } else {
                throw exception
            }
        }
        .map { preferences ->
            preferences[PreferencesKeys.DATE_FORMAT] ?: "DEFAULT"
        }

    val notificationsEnabled: Flow<Boolean> = dataStore.data
        .catch { exception ->
             if (exception is IOException) {
                emit(emptyPreferences())
            } else {
                throw exception
            }
        }
        .map { preferences ->
            preferences[PreferencesKeys.NOTIFICATIONS_ENABLED] ?: true
        }

    val reminder1Days: Flow<Int> = dataStore.data
        .catch { exception ->
            if (exception is IOException) {
                emit(emptyPreferences())
            } else {
                throw exception
            }
        }
        .map { preferences ->
            preferences[PreferencesKeys.REMINDER_1_DAYS] ?: 21
        }

    val reminder2Days: Flow<Int> = dataStore.data
        .catch { exception ->
            if (exception is IOException) {
                emit(emptyPreferences())
            } else {
                throw exception
            }
        }
        .map { preferences ->
            preferences[PreferencesKeys.REMINDER_2_DAYS] ?: 11
        }

    val reminder3Days: Flow<Int> = dataStore.data
        .catch { exception ->
            if (exception is IOException) {
                emit(emptyPreferences())
            } else {
                throw exception
            }
        }
        .map { preferences ->
            preferences[PreferencesKeys.REMINDER_3_DAYS] ?: 1
        }

    val autoLockTimeout: Flow<Int> = dataStore.data
        .catch { exception ->
            if (exception is IOException) {
                emit(emptyPreferences())
            } else {
                throw exception
            }
        }
        .map { preferences ->
            preferences[PreferencesKeys.AUTO_LOCK_TIMEOUT] ?: 1 // Default 1 minute
        }

    suspend fun saveThemeMode(mode: String) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.THEME_MODE] = mode
        }
    }

    suspend fun saveDateFormat(format: String) {
         dataStore.edit { preferences ->
            preferences[PreferencesKeys.DATE_FORMAT] = format
        }
    }
    
    suspend fun saveNotificationsEnabled(enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.NOTIFICATIONS_ENABLED] = enabled
        }
    }

    suspend fun saveReminder1Days(days: Int) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.REMINDER_1_DAYS] = days
        }
    }

    suspend fun saveReminder2Days(days: Int) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.REMINDER_2_DAYS] = days
        }
    }

    suspend fun saveReminder3Days(days: Int) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.REMINDER_3_DAYS] = days
        }
    }

    suspend fun saveAutoLockTimeout(timeout: Int) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.AUTO_LOCK_TIMEOUT] = timeout
        }
    }
}
