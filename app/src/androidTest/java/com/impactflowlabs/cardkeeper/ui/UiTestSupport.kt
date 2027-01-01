package com.impactflowlabs.cardkeeper.ui

import android.content.Context
import android.os.Build
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.test.core.app.ApplicationProvider
import com.impactflowlabs.cardkeeper.CardKeeperApplication
import com.impactflowlabs.cardkeeper.data.repository.clearLegacyTables
import com.impactflowlabs.cardkeeper.pack.PackHealthStore
import com.impactflowlabs.cardkeeper.pack.SharedPrefsRegionPackPreferences
import com.impactflowlabs.cardkeeper.util.KeyManager
import com.impactflowlabs.cardkeeper.util.installTestPassphrase
import com.impactflowlabs.cardkeeper.worker.ExpiryIndexStore
import kotlinx.coroutines.runBlocking

internal const val TEST_VAULT_PASSPHRASE = "test_passphrase_for_ui_test"

private const val VAULT_DATABASE_NAME = "cardkeeper_database"
private const val CARD_IMAGES_DIR = "card_images"
private val VAULT_SHARED_PREFS = listOf(
    "secure_prefs",
    "app_meta",
    "kards_expiry_index",
    "kards_region_packs",
    "kards_pack_health"
)

private val testVaultLock = Any()

@Volatile
private var testVaultPrepared = false

/**
 * Resets Kards vault state for the instrumentation process and again before each test class.
 * The first call removes any existing encrypted database (even one created with a different
 * passphrase), vault SharedPreferences and DataStore preferences, cached images, and in-memory
 * caches. Later calls clear rows through the repositories, because an open SQLCipher connection
 * keeps working on the old files after the files are deleted, then clear the persisted
 * preferences and image files as well. The test vault passphrase is injected so MainActivity
 * can start without a biometric prompt.
 *
 * Call from @BeforeClass before any Activity launch or repository access.
 */
internal fun prepareTestVault() {
    synchronized(testVaultLock) {
        val app = ApplicationProvider.getApplicationContext<CardKeeperApplication>()
        if (!testVaultPrepared) {
            check(isRunningOnEmulator()) {
                "Refusing to reset the vault: Kards UI tests run only on an emulator."
            }
            val context = app.applicationContext
            KeyManager.lock()
            deleteVaultDatabase(context)
            clearVaultSharedPrefs(context)
            deleteVaultImages(context)
            clearUserPreferences(app)
            testVaultPrepared = true
        }
        installTestPassphrase()
        clearVaultStateForTests(app)
    }
}

/** True only for Android emulator builds, so the destructive vault reset never runs on a phone. */
private fun isRunningOnEmulator(): Boolean {
    val hardware = Build.HARDWARE
    val product = Build.PRODUCT
    val model = Build.MODEL
    return hardware.contains("goldfish", ignoreCase = true) ||
        hardware.contains("ranchu", ignoreCase = true) ||
        product.contains("sdk_gphone", ignoreCase = true) ||
        product.contains("sdk_google", ignoreCase = true) ||
        product.contains("emulator", ignoreCase = true) ||
        model.contains("Android SDK built for", ignoreCase = true) ||
        model.contains("Emulator", ignoreCase = true) ||
        Build.MANUFACTURER.contains("Genymotion", ignoreCase = true) ||
        (Build.FINGERPRINT.startsWith("generic") && product.contains("sdk", ignoreCase = true))
}

private fun deleteVaultDatabase(context: Context) {
    context.deleteDatabase(VAULT_DATABASE_NAME)
    context.getDatabasePath(VAULT_DATABASE_NAME).parentFile?.listFiles()
        ?.filter { it.name.startsWith(VAULT_DATABASE_NAME) }
        ?.forEach { it.delete() }
}

private fun clearVaultSharedPrefs(context: Context) {
    VAULT_SHARED_PREFS.forEach { name ->
        context.getSharedPreferences(name, Context.MODE_PRIVATE).edit().clear().commit()
    }
}

private fun deleteVaultImages(context: Context) {
    context.getDir(CARD_IMAGES_DIR, Context.MODE_PRIVATE)
        .listFiles()
        ?.forEach { it.deleteRecursively() }
}

private fun clearUserPreferences(app: CardKeeperApplication) {
    runBlocking {
        // Removes stale theme, auto-lock, region-pack, onboarding, and pack-health values.
        app.container.userPreferencesRepository.clearAll()
    }
}

/**
 * Clears every vault table, organization metadata, the expiry index, persisted vault
 * preferences, and cached image files through the live repositories so each UI test class
 * starts from the same state, whatever ran before it.
 */
internal fun clearVaultStateForTests(app: CardKeeperApplication) {
    clearAllDocumentRecords(app)
    val container = app.container
    runBlocking {
        container.clearLegacyTables()
        container.organizationRepository.replaceAssignments(emptyList())
        container.userPreferencesRepository.clearAll()
    }
    val context = app.applicationContext
    clearVaultSharedPrefs(context)
    deleteVaultImages(context)
    SharedPrefsRegionPackPreferences.resetCacheForTests()
    PackHealthStore.resetCacheForTests()
}

/**
 * Injects the in-memory vault passphrase so MainActivity can start without a biometric prompt.
 * Called by [prepareTestVault] after the previous vault state is reset.
 */
internal fun installTestPassphrase() {
    KeyManager.installTestPassphrase(TEST_VAULT_PASSPHRASE)
}

/** Deletes every document record and expiry index entry for a clean per-test vault state. */
internal fun clearAllDocumentRecords(app: CardKeeperApplication) {
    val repository = app.container.documentRecordRepository
    repository.getAll().forEach { record -> repository.deleteById(record.id) }
    ExpiryIndexStore(app).clear()
}

/**
 * Returns true when at least one node matches. The Compose hierarchy can be briefly absent
 * while an activity starts, recreates, or switches screens on a slow emulator, so that case
 * waits instead of failing the test.
 */
private fun ComposeTestRule.hasAnyNode(matcher: SemanticsMatcher): Boolean {
    return try {
        onAllNodes(matcher).fetchSemanticsNodes().isNotEmpty()
    } catch (error: IllegalStateException) {
        if (error.message?.contains("No compose hierarchies found") != true) throw error
        false
    }
}

internal fun ComposeTestRule.waitForText(text: String, timeoutMillis: Long = 10_000) {
    waitUntil(timeoutMillis) {
        hasAnyNode(hasText(text))
    }
}

internal fun ComposeTestRule.waitForNode(
    matcher: SemanticsMatcher,
    timeoutMillis: Long = 10_000
) {
    waitUntil(timeoutMillis) {
        hasAnyNode(matcher)
    }
}
