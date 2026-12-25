package com.impactflowlabs.cardkeeper.pack

import android.content.Context
import android.content.SharedPreferences
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.mutablePreferencesOf
import com.google.common.truth.Truth.assertThat
import com.impactflowlabs.cardkeeper.data.repository.UserPreferencesRepository
import com.impactflowlabs.cardkeeper.ui.settings.aggregatePackHealthStatus
import com.impactflowlabs.cardkeeper.ui.settings.formatQualifiedTypeLabel
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

class RegionPacksWiringTest {

    @BeforeEach
    fun resetCaches() {
        SharedPrefsRegionPackPreferences.resetCacheForTests()
        PackHealthStore.resetCacheForTests()
    }

    @Test
    fun `aggregatePackHealthStatus prioritizes NEEDS_UPDATE over VERIFIED and UNTESTED`() {
        val untested = PackHealthEntry(qualifiedTypeId = "in:voter_id")
        val verified = PackHealthEntry(
            qualifiedTypeId = "in:pan",
            scanAttempts = 1,
            scanSuccesses = 1,
            lastMatchedAt = 100L
        )
        val needsUpdate = PackHealthEntry(
            qualifiedTypeId = "in:aadhaar",
            scanAttempts = 3,
            consecutiveFailures = 3,
            lastFailedSteps = listOf("regex")
        )

        assertThat(aggregatePackHealthStatus(emptyList())).isEqualTo(PackHealthStatus.UNTESTED)
        assertThat(aggregatePackHealthStatus(listOf(untested))).isEqualTo(PackHealthStatus.UNTESTED)
        assertThat(aggregatePackHealthStatus(listOf(untested, verified))).isEqualTo(PackHealthStatus.VERIFIED)
        assertThat(aggregatePackHealthStatus(listOf(untested, verified, needsUpdate)))
            .isEqualTo(PackHealthStatus.NEEDS_UPDATE)
    }

    @Test
    fun `formatQualifiedTypeLabel strips pack prefix and title-cases words`() {
        assertThat(formatQualifiedTypeLabel("in:aadhaar")).isEqualTo("Aadhaar")
        assertThat(formatQualifiedTypeLabel("us:drivers_license")).isEqualTo("Drivers License")
        assertThat(formatQualifiedTypeLabel("global:credit_card")).isEqualTo("Credit Card")
    }

    @Test
    fun `applyInitialRegionSelection enables suggested pack once and stays idempotent`() {
        val fake = FakeSharedPrefs()
        val context = mockContext(fake.prefs)
        val regionPrefs = SharedPrefsRegionPackPreferences(context)

        assertThat(regionPrefs.isOnboardingCompleted()).isFalse()
        regionPrefs.applyInitialRegionSelection("in")

        assertThat(regionPrefs.isOnboardingCompleted()).isTrue()
        assertThat(regionPrefs.getEnabledPackIds()).containsExactly("global", "in")

        // Subsequent calls must not overwrite user choices
        regionPrefs.applyInitialRegionSelection("us")
        assertThat(regionPrefs.getEnabledPackIds()).containsExactly("global", "in")
    }

    @Test
    fun `applyInitialRegionSelection keeps global enabled when suggestion is null`() {
        val fake = FakeSharedPrefs()
        val context = mockContext(fake.prefs)
        val regionPrefs = SharedPrefsRegionPackPreferences(context)

        regionPrefs.applyInitialRegionSelection(null)

        assertThat(regionPrefs.isOnboardingCompleted()).isTrue()
        assertThat(regionPrefs.getEnabledPackIds()).containsExactly("global")
    }

    @Test
    fun `PackHealthStore recordOutcome tracks success, failures, and sanitized steps`() {
        val fake = FakeSharedPrefs()
        val context = mockContext(fake.prefs)
        val store = PackHealthStore(context)

        store.recordOutcome("in:pan", success = false, failedStepNames = listOf("regex", "BAD PII VALUE 1234"))
        store.recordOutcome("in:pan", success = false, failedStepNames = listOf("validate"))
        store.recordOutcome("in:pan", success = false, failedStepNames = listOf("validate"))

        val failedEntry = store.loadTracker().getEntry("in:pan")
        assertThat(failedEntry.status).isEqualTo(PackHealthStatus.NEEDS_UPDATE)
        assertThat(failedEntry.consecutiveFailures).isEqualTo(3)
        assertThat(failedEntry.lastFailedSteps).containsExactly("validate")

        store.recordOutcome("in:pan", success = true, nowEpochMs = 42_000L)
        val recoveredEntry = store.loadTracker().getEntry("in:pan")
        assertThat(recoveredEntry.status).isEqualTo(PackHealthStatus.VERIFIED)
        assertThat(recoveredEntry.consecutiveFailures).isEqualTo(0)
        assertThat(recoveredEntry.lastMatchedAt).isEqualTo(42_000L)
        assertThat(recoveredEntry.lastFailedSteps).isEmpty()
    }

    @Test
    fun `SharedPrefsRegionPackPreferences migrates legacy prefs into DataStore`() = runTest {
        val fakePrefs = FakeSharedPrefs()
        fakePrefs.editor.putStringSet(KEY_ENABLED_PACKS, setOf("global", "in"))
        fakePrefs.editor.putBoolean(KEY_ONBOARDING_COMPLETED, true)

        val repo = UserPreferencesRepository(InMemoryPreferencesDataStore())
        val store = SharedPrefsRegionPackPreferences(mockContext(fakePrefs.prefs), repo)

        assertThat(store.getEnabledPackIds()).containsExactly("global", "in")
        assertThat(store.isOnboardingCompleted()).isTrue()
        assertThat(repo.enabledRegionPacks.first()).containsExactly("global", "in")
        assertThat(repo.regionOnboardingCompleted.first()).isTrue()
    }

    @Test
    fun `PackHealthStore migrates legacy SharedPreferences JSON into DataStore`() = runTest {
        val legacyJson = """{"in:aadhaar":{"qualifiedTypeId":"in:aadhaar","scanAttempts":1,"scanSuccesses":1,"consecutiveFailures":0,"lastMatchedAt":5000,"lastFailedSteps":[]}}"""
        val fakePrefs = FakeSharedPrefs()
        fakePrefs.editor.putString("health_entries_json", legacyJson)

        val repo = UserPreferencesRepository(InMemoryPreferencesDataStore())
        val store = PackHealthStore(mockContext(fakePrefs.prefs), repo)

        val entry = store.loadTracker().getEntry("in:aadhaar")
        assertThat(entry.status).isEqualTo(PackHealthStatus.VERIFIED)
        assertThat(entry.lastMatchedAt).isEqualTo(5000L)
        assertThat(repo.packHealthEntriesJson.first()).isEqualTo(legacyJson)
    }

    private class InMemoryPreferencesDataStore : DataStore<Preferences> {
        private val state = MutableStateFlow<Preferences>(mutablePreferencesOf())
        override val data: Flow<Preferences> = state

        override suspend fun updateData(transform: suspend (t: Preferences) -> Preferences): Preferences {
            val updated: Preferences = transform(state.value)
            state.value = if (updated is MutablePreferences) updated.toPreferences() else updated
            return state.value
        }
    }

    private fun mockContext(prefs: SharedPreferences): Context {
        val context = mockk<Context>(relaxed = true)
        every { context.applicationContext } returns context
        every { context.getSharedPreferences(any(), any()) } returns prefs
        return context
    }

    private class FakeSharedPrefs {
        private val strings = mutableMapOf<String, String>()
        private val stringSets = mutableMapOf<String, Set<String>>()
        private val booleans = mutableMapOf<String, Boolean>()

        val editor: SharedPreferences.Editor = mockk(relaxed = true) {
            every { putString(any(), any()) } answers {
                val key = firstArg<String>()
                val value = secondArg<String?>()
                if (value == null) strings.remove(key) else strings[key] = value
                this@mockk
            }
            every { putStringSet(any(), any()) } answers {
                val key = firstArg<String>()
                val value = secondArg<Set<String>?>()
                if (value == null) stringSets.remove(key) else stringSets[key] = value.toSet()
                this@mockk
            }
            every { putBoolean(any(), any()) } answers {
                booleans[firstArg()] = secondArg()
                this@mockk
            }
            every { apply() } returns Unit
            every { commit() } returns true
        }

        val prefs: SharedPreferences = mockk(relaxed = true) {
            every { contains(any()) } answers {
                val key = firstArg<String>()
                key in strings || key in stringSets || key in booleans
            }
            every { getString(any(), any()) } answers { strings[firstArg()] ?: secondArg() }
            every { getStringSet(any(), any()) } answers { stringSets[firstArg()] ?: secondArg() }
            every { getBoolean(any(), any()) } answers { booleans[firstArg()] ?: secondArg() }
            every { edit() } returns editor
        }
    }
}
