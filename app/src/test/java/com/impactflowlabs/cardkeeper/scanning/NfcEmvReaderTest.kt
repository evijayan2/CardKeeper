package com.impactflowlabs.cardkeeper.scanning

import com.google.common.truth.Truth.assertThat
import com.impactflowlabs.cardkeeper.scanning.nfc.NfcEmvReader
import org.junit.jupiter.api.Test

/** NFC candidate AID selection must keep every fallback scheme, including RuPay and JCB. */
class NfcEmvReaderTest {

    @Test
    fun `fallback candidate AIDs include all eight schemes`() {
        val aids = NfcEmvReader.resolveCandidateAids(emptyList())

        assertThat(aids).containsExactly(
            "A0000000031010",
            "A0000000032010",
            "A0000000041010",
            "A0000000043060",
            "A00000002501",
            "A0000001523010",
            "A0000005241010",
            "A0000000651010"
        )
    }

    @Test
    fun `ppse candidate AIDs are uppercased deduplicated and capped`() {
        val aids = NfcEmvReader.resolveCandidateAids(
            listOf("a0000000001", "A0000000001") + (2..12).map { "A00000000$it" }
        )

        assertThat(aids).hasSize(8)
        assertThat(aids).contains("A0000000001")
    }
}
