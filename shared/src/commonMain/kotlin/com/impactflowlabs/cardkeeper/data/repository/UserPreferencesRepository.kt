package com.impactflowlabs.cardkeeper.data.repository

import androidx.datastore.core.DataStore
import androidx.datastore.core.IOException
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import com.impactflowlabs.cardkeeper.data.model.BackupPreferences
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private const val USER_PREFERENCES_NAME = "user_preferences"

class UserPreferencesRepository(private val dataStore: DataStore<Preferences>) {

    private object PreferencesKeys {
        val THEME_MODE = stringPreferencesKey("theme_mode") // "LIGHT", "DARK", "SYSTEM"
        val DATE_FORMAT = stringPreferencesKey("date_format") // "DEFAULT", "SYSTEM", "CUSTOM"
        val NOTIFICATIONS_ENABLED = booleanPreferencesKey("notifications_enabled")
        val NOTIFICATION_PROMPT_SHOWN = booleanPreferencesKey("notification_prompt_shown")
        val REMINDER_1_DAYS = intPreferencesKey("reminder_1_days")
        val REMINDER_2_DAYS = intPreferencesKey("reminder_2_days")
        val REMINDER_3_DAYS = intPreferencesKey("reminder_3_days")
        val AUTO_LOCK_TIMEOUT = intPreferencesKey("auto_lock_timeout")
        val ENABLED_REGION_PACKS = stringSetPreferencesKey("enabled_region_packs")
        val REGION_ONBOARDING_COMPLETED = booleanPreferencesKey("region_onboarding_completed")
        val PACK_HEALTH_ENTRIES_JSON = stringPreferencesKey("pack_health_entries_json")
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

    /** Whether the one-time post-onboarding notification permission prompt was shown. */
    val notificationPromptShown: Flow<Boolean> = dataStore.data
        .catch { exception ->
            if (exception is IOException) {
                emit(emptyPreferences())
            } else {
                throw exception
            }
        }
        .map { preferences ->
            preferences[PreferencesKeys.NOTIFICATION_PROMPT_SHOWN] ?: false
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

    /** Active reminder schedule (days before expiry) from the Settings "1st / 2nd / 3rd" fields. */
    val reminderDays: Flow<List<Int>> = combine(reminder1Days, reminder2Days, reminder3Days) { first, second, third ->
        listOf(first, second, third)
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

    suspend fun saveNotificationPromptShown(shown: Boolean = true) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.NOTIFICATION_PROMPT_SHOWN] = shown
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

    /** Removes every stored preference. Used by test-reset and wipe flows. */
    suspend fun clearAll() {
        dataStore.edit { preferences -> preferences.clear() }
    }

    /** Active Region Pack IDs (`"global"` is always included). */
    val enabledRegionPacks: Flow<Set<String>> = dataStore.data
        .catch { exception ->
            if (exception is IOException) {
                emit(emptyPreferences())
            } else {
                throw exception
            }
        }
        .map { preferences ->
            (preferences[PreferencesKeys.ENABLED_REGION_PACKS] ?: setOf("global")) + "global"
        }

    /** Whether first-launch SIM/locale region pack onboarding has completed. */
    val regionOnboardingCompleted: Flow<Boolean> = dataStore.data
        .catch { exception ->
            if (exception is IOException) {
                emit(emptyPreferences())
            } else {
                throw exception
            }
        }
        .map { preferences ->
            preferences[PreferencesKeys.REGION_ONBOARDING_COMPLETED] ?: false
        }

    /** Raw serialized zero-PII `PackHealthEntry` map stored in DataStore. */
    val packHealthEntriesJson: Flow<String?> = dataStore.data
        .catch { exception ->
            if (exception is IOException) {
                emit(emptyPreferences())
            } else {
                throw exception
            }
        }
        .map { preferences ->
            preferences[PreferencesKeys.PACK_HEALTH_ENTRIES_JSON]
        }

    /** Enables or disables [packId] while keeping `"global"` immutably active. */
    suspend fun setRegionPackEnabled(packId: String, enabled: Boolean) {
        dataStore.edit { preferences ->
            val current = (preferences[PreferencesKeys.ENABLED_REGION_PACKS] ?: setOf("global")) + "global"
            val updated = current.toMutableSet()
            if (enabled) {
                updated.add(packId)
            } else if (packId != "global") {
                updated.remove(packId)
            }
            preferences[PreferencesKeys.ENABLED_REGION_PACKS] = updated
        }
    }

    /**
     * Persists first-launch region pack selection idempotently (always retaining `"global"`).
     */
    suspend fun applyInitialRegionSelection(suggestedPackId: String?) {
        dataStore.edit { preferences ->
            if (preferences[PreferencesKeys.REGION_ONBOARDING_COMPLETED] == true) return@edit
            val current = (preferences[PreferencesKeys.ENABLED_REGION_PACKS] ?: setOf("global")) + "global"
            val updated = current.toMutableSet()
            updated.add("global")
            if (!suggestedPackId.isNullOrBlank() && suggestedPackId != "global") {
                updated.add(suggestedPackId)
            }
            preferences[PreferencesKeys.ENABLED_REGION_PACKS] = updated
            preferences[PreferencesKeys.REGION_ONBOARDING_COMPLETED] = true
        }
    }

    /** One-time migration helper copying legacy SharedPreferences values only when unset. */
    suspend fun seedRegionPacksIfUnset(packIds: Set<String>, onboardingCompleted: Boolean) {
        dataStore.edit { preferences ->
            if (preferences[PreferencesKeys.ENABLED_REGION_PACKS] == null) {
                preferences[PreferencesKeys.ENABLED_REGION_PACKS] = packIds + "global"
            }
            if (preferences[PreferencesKeys.REGION_ONBOARDING_COMPLETED] == null) {
                preferences[PreferencesKeys.REGION_ONBOARDING_COMPLETED] = onboardingCompleted
            }
        }
    }

    /** Persists the zero-PII serialized Pack Health map into DataStore. */
    suspend fun savePackHealthEntriesJson(json: String) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.PACK_HEALTH_ENTRIES_JSON] = json
        }
    }

    /** One-time migration helper copying legacy SharedPreferences Pack Health JSON only when unset. */
    suspend fun seedPackHealthIfUnset(json: String) {
        dataStore.edit { preferences ->
            if (preferences[PreferencesKeys.PACK_HEALTH_ENTRIES_JSON] == null) {
                preferences[PreferencesKeys.PACK_HEALTH_ENTRIES_JSON] = json
            }
        }
    }

    /** Snapshots effective app settings (excluding device-local pack state) for encrypted backups. */
    suspend fun exportPreferences(): BackupPreferences {
        val preferences = dataStore.data
            .catch { exception ->
                if (exception is IOException) emit(emptyPreferences()) else throw exception
            }
            .first()
        return BackupPreferences(
            themeMode = preferences[PreferencesKeys.THEME_MODE] ?: "SYSTEM",
            dateFormat = preferences[PreferencesKeys.DATE_FORMAT] ?: "DEFAULT",
            notificationsEnabled = preferences[PreferencesKeys.NOTIFICATIONS_ENABLED] ?: true,
            reminder1Days = preferences[PreferencesKeys.REMINDER_1_DAYS] ?: 21,
            reminder2Days = preferences[PreferencesKeys.REMINDER_2_DAYS] ?: 11,
            reminder3Days = preferences[PreferencesKeys.REMINDER_3_DAYS] ?: 1,
            autoLockTimeout = preferences[PreferencesKeys.AUTO_LOCK_TIMEOUT] ?: 1
        )
    }

    /** Restores validated settings from a backup archive atomically; ignores null or invalid fields. */
    suspend fun restorePreferences(backup: BackupPreferences) {
        dataStore.edit { preferences ->
            backup.themeMode?.takeIf { it in VALID_THEME_MODES }?.let {
                preferences[PreferencesKeys.THEME_MODE] = it
            }
            backup.dateFormat?.takeIf { it in VALID_DATE_FORMATS }?.let {
                preferences[PreferencesKeys.DATE_FORMAT] = it
            }
            backup.notificationsEnabled?.let {
                preferences[PreferencesKeys.NOTIFICATIONS_ENABLED] = it
            }
            backup.reminder1Days?.takeIf { it >= 0 }?.let {
                preferences[PreferencesKeys.REMINDER_1_DAYS] = it
            }
            backup.reminder2Days?.takeIf { it >= 0 }?.let {
                preferences[PreferencesKeys.REMINDER_2_DAYS] = it
            }
            backup.reminder3Days?.takeIf { it >= 0 }?.let {
                preferences[PreferencesKeys.REMINDER_3_DAYS] = it
            }
            backup.autoLockTimeout?.takeIf { it in VALID_AUTO_LOCK_TIMEOUTS }?.let {
                preferences[PreferencesKeys.AUTO_LOCK_TIMEOUT] = it
            }
        }
    }

    private companion object {
        val VALID_THEME_MODES = setOf("SYSTEM", "LIGHT", "DARK")
        val VALID_DATE_FORMATS = setOf("DEFAULT", "SYSTEM", "CUSTOM")
        val VALID_AUTO_LOCK_TIMEOUTS = setOf(-1, 0, 1, 5, 15)
    }
}
