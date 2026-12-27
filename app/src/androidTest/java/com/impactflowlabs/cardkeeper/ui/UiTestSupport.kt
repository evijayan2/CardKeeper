package com.impactflowlabs.cardkeeper.ui

import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.onAllNodesWithText
import com.impactflowlabs.cardkeeper.CardKeeperApplication
import com.impactflowlabs.cardkeeper.util.KeyManager

internal const val TEST_VAULT_PASSPHRASE = "test_passphrase_for_ui_test"

/**
 * Injects the in-memory vault passphrase so MainActivity can start without a biometric prompt.
 * UI tests must run against clean test app data (for example on a fresh emulator install).
 */
internal fun installTestPassphrase() {
    val field = KeyManager::class.java.getDeclaredField("cachedPassphrase")
    field.isAccessible = true
    field.set(KeyManager, TEST_VAULT_PASSPHRASE.toByteArray())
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
