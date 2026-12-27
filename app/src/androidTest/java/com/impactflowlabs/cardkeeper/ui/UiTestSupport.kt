package com.impactflowlabs.cardkeeper.ui

import android.content.Context
import android.os.Build
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.test.core.app.ApplicationProvider
import com.impactflowlabs.cardkeeper.CardKeeperApplication
import com.impactflowlabs.cardkeeper.pack.PackHealthStore
import com.impactflowlabs.cardkeeper.pack.SharedPrefsRegionPackPreferences
import com.impactflowlabs.cardkeeper.util.KeyManager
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
 * Resets Kards vault state once per instrumentation process, so UI tests no longer need a
 * `pm clear` before each run. Removes any existing encrypted database (even one created with a
 * different passphrase), vault SharedPreferences and DataStore preferences, cached images, and
 * in-memory caches, then injects the test vault passphrase.
 *
 * Call from @BeforeClass before any Activity launch or repository access.
 */
internal fun prepareTestVault() {
    synchronized(testVaultLock) {
        if (!testVaultPrepared) {
            check(isRunningOnEmulator()) {
                "Refusing to reset the vault: Kards UI tests run only on an emulator."
            }
            val app = ApplicationProvider.getApplicationContext<CardKeeperApplication>()
            val context = app.applicationContext
            KeyManager.lock()
            deleteVaultDatabase(context)
            VAULT_SHARED_PREFS.forEach { name ->
                context.getSharedPreferences(name, Context.MODE_PRIVATE).edit().clear().commit()
            }
            deleteVaultImages(context)
            clearUserPreferences(app)
            SharedPrefsRegionPackPreferences.resetCacheForTests()
            PackHealthStore.resetCacheForTests()
            testVaultPrepared = true
        }
        installTestPassphrase()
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
 * Injects the in-memory vault passphrase so MainActivity can start without a biometric prompt.
 * Called by [prepareTestVault] after the previous vault state is reset.
 */
internal fun installTestPassphrase() {
    KeyManager.setTestPassphrase(TEST_VAULT_PASSPHRASE)
}

/** Deletes every document record so each UI test starts from a deterministic vault state. */
internal fun clearAllDocumentRecords(app: CardKeeperApplication) {
    val repository = app.container.documentRecordRepository
    repository.getAll().forEach { record -> repository.deleteById(record.id) }
}

internal fun ComposeTestRule.waitForText(text: String, timeoutMillis: Long = 10_000) {
    waitUntil(timeoutMillis) {
        onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()
    }
}

internal fun ComposeTestRule.waitForNode(
    matcher: SemanticsMatcher,
    timeoutMillis: Long = 10_000
) {
    waitUntil(timeoutMillis) {
        onAllNodes(matcher).fetchSemanticsNodes().isNotEmpty()
    }
}
