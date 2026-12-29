package com.impactflowlabs.cardkeeper.capture

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class EmvCardParserTest {

    // Synthetic test PAN that passes Luhn (standard Stripe/Visa test card number).
    private val syntheticVisaPan = "4242424242424242"

    @Test
    fun parseBerTlvHandlesConstructedMultiByteTagsAndTruncatedInput() {
        // 77 (constructed) -> 5A 08 <4242...> + 5F24 03 281231
        val tlvHex = "77105A0842424242424242425F2403281231"
        val nodes = EmvTlvParser.parse(EmvTlvParser.hexToBytes(tlvHex)!!)
        assertEquals(1, nodes.size)
        assertTrue(nodes.first().isConstructed)
        assertEquals("77", nodes.first().tag)
        assertEquals("5A", EmvTlvParser.findFirst(nodes, "5A")?.tag)
        assertEquals("281231", EmvTlvParser.bytesToHex(EmvTlvParser.findFirst(nodes, "5F24")!!.value))

        // Truncated length must not throw.
        val truncated = EmvTlvParser.hexToBytes("5A084242")!!
        assertTrue(EmvTlvParser.parse(truncated).isEmpty())
    }

    @Test
    fun parsePdolAndBuildCommandDataPopulatesExpectedLengths() {
        val pdolBytes = EmvTlvParser.hexToBytes("9F66049F02069F3704")!!
        val entries = EmvTlvParser.parsePdol(pdolBytes)
        assertEquals(3, entries.size)
        assertEquals(EmvDolEntry("9F66", 4), entries[0])
        assertEquals(EmvDolEntry("9F02", 6), entries[1])
        assertEquals(EmvDolEntry("9F37", 4), entries[2])

        val un = byteArrayOf(0x01, 0x02, 0x03, 0x04)
        val built = EmvTlvParser.buildPdolData(entries, un)
        assertEquals(14, built.size)
        // Amount (9F02) must stay zero.
        assertTrue(built.copyOfRange(4, 10).all { it == 0.toByte() })
        // Unpredictable number (9F37) placed at end.
        assertEquals("01020304", EmvTlvParser.bytesToHex(built.copyOfRange(10, 14)))
    }

    @Test
    fun parsePdolAndBuildPdolDataStayWithinGpoBounds() {
        val pdol = ByteArray(3000) { 0x9F.toByte() }.also { bytes ->
            for (i in 0 until bytes.size step 3) {
                bytes[i] = 0x9F.toByte()
                if (i + 1 < bytes.size) bytes[i + 1] = 0x66
                if (i + 2 < bytes.size) bytes[i + 2] = 4
            }
        }
        val entries = EmvTlvParser.parsePdol(pdol)
        assertTrue(entries.size <= 64)
        assertTrue(entries.sumOf { it.length } <= EmvTlvParser.MAX_PDOL_DATA_LENGTH)

        val hugeEntries = List(20) { EmvDolEntry("9F66", 64) }
        val built = EmvTlvParser.buildPdolData(hugeEntries, byteArrayOf(1, 2, 3, 4))
        assertEquals(EmvTlvParser.MAX_PDOL_DATA_LENGTH, built.size)
    }

    @Test
    fun parsePdolBreaksOnFirstOverflowSoLaterSmallEntryIsNotAppended() {
        // 4 entries of 60 bytes = 240 bytes; next entry of 20 bytes overflows 252; trailing 4-byte entry must NOT be parsed.
        val hex = "9F663C".repeat(4) + "9F0214" + "9F3704"
        val entries = EmvTlvParser.parsePdol(EmvTlvParser.hexToBytes(hex)!!)
        assertEquals(4, entries.size)
        assertEquals(240, entries.sumOf { it.length })
        assertTrue(entries.none { it.tag == "9F37" })
    }

    @Test
    fun parseAflFiltersInvalidEntriesAndCapsRange() {
        // Entry 1: SFI 1 (0x08), records 1..2, 0 offline
        // Entry 2: Invalid SFI 0 (0x00)
        // Entry 3: SFI 2 (0x10), records 1..30 (should cap to 16 records: 1..16)
        val afl = EmvTlvParser.hexToBytes("080102000001020010011E00")!!
        val entries = EmvTlvParser.parseAfl(afl)
        assertEquals(2, entries.size)
        assertEquals(EmvAflEntry(1, 1, 2, 0), entries[0])
        assertEquals(EmvAflEntry(2, 1, 16, 0), entries[1])
    }

    @Test
    fun parseResponsesExtractsPanExpiryHolderAndSchemeFromTrack2AndTlv() {
        // 57: Track 2 with syntheticVisaPan + D + 2908 + service code + padding
        // 5F20: "DOE/JANE" -> "JANE DOE"
        val tlvHex = "70" +
            "1D" +
            "57104242424242424242D29082010000000F" +
            "5F2008444F452F4A414E45"
        val bytes = EmvTlvParser.hexToBytes(tlvHex)!!
        val parsed = EmvCardParser.parseResponses(listOf(bytes), selectedAidHex = "A0000000031010")
        assertEquals(syntheticVisaPan, parsed.cardNumber)
        assertEquals("08/29", parsed.expiryDate)
        assertEquals("JANE DOE", parsed.cardholderName)
        assertEquals("Visa", parsed.cardScheme)
    }

    @Test
    fun parseResponsesRejectsInvalidLuhnAndFiltersPlaceholderNames() {
        // Invalid Luhn PAN (all 4s -> fails Luhn)
        val invalidPanBytes = EmvTlvParser.hexToBytes("5A084444444444444444")!!
        val parsed = EmvCardParser.parseResponses(listOf(invalidPanBytes))
        assertNull(parsed.cardNumber)

        // Placeholder and slash-only cardholder names must return null.
        assertNull(EmvCardParser.parseCardholderName("/".encodeToByteArray()))
        assertNull(EmvCardParser.parseCardholderName("CARDHOLDER".encodeToByteArray()))
        assertNull(EmvCardParser.parseCardholderName("CARDHOLDER/VISA".encodeToByteArray()))
        assertNull(EmvCardParser.parseCardholderName("VISA/CARDHOLDER".encodeToByteArray()))
        assertNull(EmvCardParser.parseCardholderName("VISA CARDHOLDER".encodeToByteArray()))
        assertNull(EmvCardParser.parseCardholderName("CARD HOLDER/VISA".encodeToByteArray()))
        assertNull(EmvCardParser.parseCardholderName("  VALUED MEMBER  ".encodeToByteArray()))
        assertNull(EmvCardParser.parseExpiryTag5F24(EmvTlvParser.hexToBytes("291301")!!))
    }

    @Test
    fun mergeNfcFieldsOverwritesNonBlankAndNeverOverwritesWithBlankOrPlaceholder() {
        val existing = mapOf(
            "card_number" to "4111111111111111",
            "expiry_date" to "01/27",
            "cardholder_name" to "OCR NAME",
            "cvv" to "712",
            "issuer" to "Chase Bank",
            "customer_service_number" to "800-555-0199"
        )
        val nfc = mapOf(
            "card_number" to syntheticVisaPan, // valid non-blank -> overwrite
            "expiry_date" to "   ",             // blank -> DO NOT overwrite
            "cardholder_name" to "CARDHOLDER",  // placeholder -> DO NOT overwrite
            "card_scheme" to "Visa",            // new non-blank -> add
            "issuer" to null                    // null -> DO NOT overwrite
        )

        val result = EmvCardParser.mergeNfcFields(existing, nfc)
        assertEquals(syntheticVisaPan, result.merged["card_number"])
        assertEquals("01/27", result.merged["expiry_date"])
        assertEquals("OCR NAME", result.merged["cardholder_name"])
        assertEquals("Visa", result.merged["card_scheme"])
        assertEquals("712", result.merged["cvv"])
        assertEquals("Chase Bank", result.merged["issuer"])
        assertEquals("800-555-0199", result.merged["customer_service_number"])
        assertEquals(setOf("card_number", "card_scheme"), result.updatedKeys)
        assertEquals(1, result.replacedCount)
        assertEquals(1, result.addedCount)
    }

    @Test
    fun mergeNfcFieldsIgnoresInvalidPanAndIdenticalValues() {
        val existing = mapOf(
            "card_number" to syntheticVisaPan,
            "expiry_date" to "08/29"
        )
        val result = EmvCardParser.mergeNfcFields(
            existing = existing,
            nfcFields = mapOf(
                "card_number" to "1234567890123456", // invalid Luhn
                "expiry_date" to "08/29"             // unchanged
            )
        )
        assertEquals(syntheticVisaPan, result.merged["card_number"])
        assertEquals("08/29", result.merged["expiry_date"])
        assertEquals(0, result.totalUpdated)
        assertEquals(0, result.replacedCount)
        assertEquals(0, result.addedCount)
    }

    @Test
    fun parseResponsesFallsBackToTrack1Tag56WhenTag5F20Missing() {
        val track1 = "B${syntheticVisaPan}^DOE/JANE   ^2908201000000".encodeToByteArray()
        val tag56 = byteArrayOf(0x56, track1.size.toByte()) + track1
        val parsed = EmvCardParser.parseResponses(listOf(tag56), selectedAidHex = "A0000000041010")
        assertEquals("JANE DOE", parsed.cardholderName)

        // Malformed, empty, slash-only, and placeholder Track 1 names must return null.
        assertNull(EmvCardParser.parseTrack1CardholderName("B${syntheticVisaPan}".encodeToByteArray()))
        assertNull(EmvCardParser.parseTrack1CardholderName("B${syntheticVisaPan}^DOE/JANE".encodeToByteArray()))
        assertNull(EmvCardParser.parseTrack1CardholderName("B${syntheticVisaPan}^^2908201".encodeToByteArray()))
        assertNull(EmvCardParser.parseTrack1CardholderName("B${syntheticVisaPan}^  /  ^2908201".encodeToByteArray()))
        assertNull(EmvCardParser.parseTrack1CardholderName("B${syntheticVisaPan}^CARDHOLDER/VISA^2908201".encodeToByteArray()))

        // Valid 5F20 takes precedence over Track 1 tag 56.
        val tag5F20 = EmvTlvParser.hexToBytes("5F2009534D4954482F4A4F45")!! // "SMITH/JOE"
        val withBoth = EmvCardParser.parseResponses(listOf(tag5F20, tag56))
        assertEquals("JOE SMITH", withBoth.cardholderName)
    }

    @Test
    fun resolveSchemeFromAidAndPanFallback() {
        assertEquals("Visa", EmvCardParser.resolveSchemeFromAid("A0000000031010"))
        assertEquals("Mastercard", EmvCardParser.resolveSchemeFromAid("A0000000041010"))
        assertEquals("Amex", EmvCardParser.resolveSchemeFromAid("A00000002501"))
        assertEquals("RuPay", EmvCardParser.resolveSchemeFromAid("A0000005241010"))
        assertEquals("Discover", EmvCardParser.resolveSchemeFromAid("A0000001523010"))
        assertEquals("JCB", EmvCardParser.resolveSchemeFromAid("A0000000651010"))
        assertEquals("UnionPay", EmvCardParser.resolveSchemeFromAid("A0000003330101"))

        assertEquals("Visa", EmvCardParser.resolveSchemeFromPan(syntheticVisaPan))
        assertEquals("Mastercard", EmvCardParser.resolveSchemeFromPan("5555555555554444"))
        assertEquals("Amex", EmvCardParser.resolveSchemeFromPan("378282246310005"))
    }

    @Test
    fun applicationLabelDetectsDebitAndCreditFundingType() {
        val label = "VISA DEBIT".encodeToByteArray()
        val labelTlv = byteArrayOf(0x50, label.size.toByte()) + label
        val parsed = EmvCardParser.parseResponses(listOf(labelTlv))
        assertEquals("Debit", parsed.toFieldMap()["card_funding_type"])

        assertEquals("Credit", EmvCardData(applicationLabel = "VISA CREDIT").toFieldMap()["card_funding_type"])
        assertEquals("Debit", EmvCardParser.resolveFundingType("DEBIT MASTERCARD"))
        assertNull(EmvCardParser.resolveFundingType("VISA"))
        assertNull(EmvCardParser.resolveFundingType(null))
    }

    @Test
    fun captureEngineExtractsNormalizedFields() {
        val engine = NfcEmvCaptureEngine()
        val payloadHex = "5A084242424242424242,5F2403281231"
        val res = engine.extract(
            CaptureRequest(
                preferredEngine = CAPTURE_ENGINE_NFC_EMV,
                rawPayload = payloadHex,
                barcodeFormat = "A0000000031010"
            )
        )
        assertTrue(res.isSuccess)
        assertEquals(CAPTURE_ENGINE_NFC_EMV, res.engine)
        assertEquals(syntheticVisaPan, res.fields["card_number"])
        assertEquals("12/28", res.fields["expiry_date"])
        assertEquals("Visa", res.fields["card_scheme"])
        assertFalse(res.fields.containsKey("cvv"))
    }
}
