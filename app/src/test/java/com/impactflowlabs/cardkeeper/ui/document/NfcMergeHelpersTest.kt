package com.impactflowlabs.cardkeeper.ui.document

import com.google.common.truth.Truth.assertThat
import com.impactflowlabs.cardkeeper.capture.NfcMergeResult
import com.impactflowlabs.cardkeeper.scanning.nfc.NfcFailureReason
import org.junit.jupiter.api.Test

class NfcMergeHelpersTest {

    @Test
    fun `formatNfcMergeMessage summarizes replacements without PII`() {
        val merge = NfcMergeResult(
            merged = mapOf("card_number" to "4242424242424242", "card_scheme" to "Visa"),
            updatedKeys = setOf("card_number", "card_scheme"),
            replacedCount = 1,
            addedCount = 1
        )
        val msg = formatNfcMergeMessage(merge, needsCvvReminder = true)
        assertThat(msg).contains("Updated 2 field(s) from NFC (1 replaced).")
        assertThat(msg).contains("CVV")
        assertThat(msg).doesNotContain("4242")
        assertThat(msg).doesNotContain("Visa")
    }

    @Test
    fun `formatNfcMergeMessage handles added-only and unchanged results`() {
        val addedOnly = NfcMergeResult(
            merged = mapOf("expiry_date" to "12/28"),
            updatedKeys = setOf("expiry_date"),
            replacedCount = 0,
            addedCount = 1
        )
        assertThat(formatNfcMergeMessage(addedOnly, needsCvvReminder = false))
            .isEqualTo("Filled 1 field(s) from NFC.")

        val unchanged = NfcMergeResult(
            merged = emptyMap(),
            updatedKeys = emptySet(),
            replacedCount = 0,
            addedCount = 0
        )
        assertThat(formatNfcMergeMessage(unchanged, needsCvvReminder = false))
            .isEqualTo("NFC values already match the form.")
    }

    @Test
    fun `nfcFailureMessage returns non-empty user message for every reason`() {
        for (reason in NfcFailureReason.entries) {
            assertThat(nfcFailureMessage(reason)).isNotEmpty()
        }
        assertThat(nfcFailureMessage(NfcFailureReason.PERMISSION_DENIED)).contains("permission")
        assertThat(nfcFailureMessage(NfcFailureReason.UNAVAILABLE)).contains("unavailable")
    }
}
