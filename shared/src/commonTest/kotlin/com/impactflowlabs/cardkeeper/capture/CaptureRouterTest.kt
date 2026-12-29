package com.impactflowlabs.cardkeeper.capture

import com.impactflowlabs.cardkeeper.pack.DocumentTypeDefinition
import com.impactflowlabs.cardkeeper.pack.ResolvedDocumentType
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class CaptureRouterTest {

    // Synthetic AAMVA PDF417 payload (zero real PII)
    private val syntheticAamva = """
        @
        ANSI 636014080002DL00410288ZC03290015DLDAQD12345678
        DCSDOE
        DACJANE
        DADMARIE
        DBB05151990
        DBA05152030
        DBD05152022
        DAG123 MAIN ST
        DAIANYTOWN
        DAJCA
        DAK900010000
        DCA C
        DBC2
        DCGUSA
    """.trimIndent()

    private fun buildSyntheticTd3Passport(): String {
        val docRaw = "L898902C3"
        val docCheck = IcaoMrzParser.computeCheckDigit(docRaw)
        val dobRaw = "900515"
        val dobCheck = IcaoMrzParser.computeCheckDigit(dobRaw)
        val expRaw = "300514"
        val expCheck = IcaoMrzParser.computeCheckDigit(expRaw)
        val line1 = "P<USADOE<<JANE<MARIE<<<<<<<<<<<<<<<<<<<<<<<<"
        val line2 = "${docRaw}${docCheck}USA${dobRaw}${dobCheck}F${expRaw}${expCheck}<<<<<<<<<<<<<<<0"
        return "$line1\n$line2"
    }

    private fun buildSyntheticGreenCardMrz(): String {
        val docRaw = "SRC000000"
        val docCheck = IcaoMrzParser.computeCheckDigit(docRaw)
        val dobRaw = "900515"
        val dobCheck = IcaoMrzParser.computeCheckDigit(dobRaw)
        val expRaw = "320515"
        val expCheck = IcaoMrzParser.computeCheckDigit(expRaw)
        val line1 = "C1USA${docRaw}${docCheck}000000000000000"
        val line2 = "${dobRaw}${dobCheck}F${expRaw}${expCheck}IND<<<<<<<<<<<0"
        val line3 = "DOE<<JANE<MARIE<<<<<<<<<<<<<<<"
        return "$line1\n$line2\n$line3"
    }

    private fun buildSyntheticGlobalEntryMrz(): String {
        val docRaw = "123456789"
        val docCheck = IcaoMrzParser.computeCheckDigit(docRaw)
        val dobRaw = "850614"
        val dobCheck = IcaoMrzParser.computeCheckDigit(dobRaw)
        val expRaw = "300515"
        val expCheck = IcaoMrzParser.computeCheckDigit(expRaw)
        val line1 = "IGUSA${docRaw}${docCheck}".padEnd(30, '<')
        val line2 = "${dobRaw}${dobCheck}M${expRaw}${expCheck}USA<<<<<<<<<<<0"
        val line3 = "THOMAS<<GRANT".padEnd(30, '<')
        return "$line1\n$line2\n$line3"
    }

    @Test
    fun `AamvaPdf417Parser extracts standard tags cleanly`() {
        val parsed = AamvaPdf417Parser.parse(syntheticAamva)
        assertEquals("D12345678", parsed.docNumber)
        assertEquals("JANE", parsed.firstName)
        assertEquals("MARIE", parsed.middleName)
        assertEquals("DOE", parsed.lastName)
        assertEquals("05/15/1990", parsed.dob)
        assertEquals("05/15/2030", parsed.expiryDate)
        assertEquals("CA", parsed.state)
        assertEquals("F", parsed.sex)
        assertEquals("C", parsed.licenseClass)
        assertTrue(parsed.formattedAddress.contains("123 MAIN ST"))
    }

    @Test
    fun `IcaoMrzParser validates TD3 Passport check digits`() {
        val parsed = IcaoMrzParser.parseTd3Passport(buildSyntheticTd3Passport())
        assertNotNull(parsed)
        assertEquals("USA", parsed.countryCode)
        assertEquals("DOE", parsed.surname)
        assertEquals("JANE MARIE", parsed.givenNames)
        assertEquals("L898902C3", parsed.passportNumber)
        assertEquals("1990-05-15", parsed.dobIso)
        assertEquals("2030-05-14", parsed.expiryIso)
        assertTrue(parsed.allChecksValid)

        val corrupted = buildSyntheticTd3Passport().replace("L898902C3", "L898902C4")
        val parsedBad = IcaoMrzParser.parseTd3Passport(corrupted)
        assertNotNull(parsedBad)
        assertFalse(parsedBad.documentCheckValid)
        assertFalse(parsedBad.allChecksValid)
    }

    @Test
    fun `IcaoMrzParser reads OCI booklet MRV-A MRZ starting with V`() {
        val docRaw = "A1234567<".take(9)
        val docCheck = IcaoMrzParser.computeCheckDigit(docRaw.padEnd(9, '<'))
        val dobRaw = "900515"
        val dobCheck = IcaoMrzParser.computeCheckDigit(dobRaw)
        val line1 = "V<INDSHARMA<<ASHA".padEnd(44, '<')
        val line2 = "${docRaw.padEnd(9, '<')}${docCheck}USA${dobRaw}${dobCheck}F<<<<<<".padEnd(44, '<')

        val parsed = IcaoMrzParser.parseTd3Passport("$line1\n$line2")
        assertNotNull(parsed)
        assertEquals("IND", parsed.countryCode)
        assertEquals("SHARMA", parsed.surname)
        assertEquals("ASHA", parsed.givenNames)
        assertEquals("A1234567", parsed.passportNumber)
        assertEquals("USA", parsed.nationality)
        assertEquals("1990-05-15", parsed.dobIso)
        assertEquals("F", parsed.sex)
        assertEquals("", parsed.expiryIso)
    }

    @Test
    fun `IcaoMrzParser validates Green Card TD1 MRZ check digits`() {
        val parsed = IcaoMrzParser.parseGreenCardTd1(buildSyntheticGreenCardMrz())
        assertNotNull(parsed)
        assertEquals("C1", parsed.mrz.documentCode)
        assertEquals("SRC000000", parsed.mrz.documentNumber)
        assertEquals("DOE", parsed.mrz.lastName)
        assertEquals("JANE MARIE", parsed.mrz.firstName)
        assertTrue(parsed.allChecksValid)
    }

    @Test
    fun `IcaoMrzParser reads Global Entry TD1 MRZ and maps shared fields`() {
        val parsed = IcaoMrzParser.parseTd1Card(buildSyntheticGlobalEntryMrz())
        assertNotNull(parsed)
        assertEquals("IG", parsed.mrz.documentCode)
        assertEquals("123456789", parsed.mrz.documentNumber)
        assertEquals("THOMAS", parsed.mrz.lastName)
        assertEquals("GRANT", parsed.mrz.firstName)
        assertTrue(parsed.allChecksValid)
        val fields = parsed.toFieldMap()
        assertEquals("123456789", fields["card_number"])
        assertEquals("GRANT THOMAS", fields["holder_name"])
        assertEquals("1985-06-14", fields["dob"])
        assertEquals("2030-05-15", fields["expiry_date"])
        assertNull(IcaoMrzParser.parseGreenCardTd1(buildSyntheticGlobalEntryMrz()))
    }

    @Test
    fun `SmartScanClassifier routes all structured and OCR card types across active packs`() {
        val aadhaarDigits = "1234567890".repeat(55)
        assertEquals(
            SmartScanMatch("in:aadhaar", CAPTURE_ENGINE_AADHAAR_SECURE_QR),
            SmartScanClassifier.classify(rawPayload = aadhaarDigits, activePackIds = setOf("in"))
        )
        assertNull(
            SmartScanClassifier.classify(rawPayload = aadhaarDigits, activePackIds = setOf("us"))
        )

        assertEquals(
            SmartScanMatch("us:drivers_license", CAPTURE_ENGINE_AAMVA_PDF417),
            SmartScanClassifier.classify(rawPayload = syntheticAamva, barcodeFormat = "PDF417", activePackIds = setOf("us"))
        )

        assertEquals(
            SmartScanMatch("global:passport", CAPTURE_ENGINE_ICAO_MRZ),
            SmartScanClassifier.classify(ocrText = buildSyntheticTd3Passport(), activePackIds = setOf("global"))
        )

        assertEquals(
            SmartScanMatch("us:green_card", CAPTURE_ENGINE_ICAO_MRZ),
            SmartScanClassifier.classify(ocrText = buildSyntheticGreenCardMrz(), activePackIds = setOf("us"))
        )

        assertEquals(
            SmartScanMatch("us:global_entry", CAPTURE_ENGINE_ICAO_MRZ),
            SmartScanClassifier.classify(ocrText = buildSyntheticGlobalEntryMrz(), activePackIds = setOf("us"))
        )

        assertEquals(
            SmartScanMatch("in:pan_card", CAPTURE_ENGINE_MLKIT_TEXT),
            SmartScanClassifier.classify(ocrText = "INCOME TAX DEPT ABCDE1234F", activePackIds = setOf("in"))
        )

        assertEquals(
            SmartScanMatch("global:credit_card", CAPTURE_ENGINE_MLKIT_TEXT),
            SmartScanClassifier.classify(ocrText = "4532 0151 1283 0366", activePackIds = setOf("global"))
        )

        assertEquals(
            SmartScanMatch(null, CAPTURE_ENGINE_BARCODE_PASSTHROUGH),
            SmartScanClassifier.classify(rawPayload = "990011223344", barcodeFormat = "EAN_13")
        )
    }

    @Test
    fun `DocumentCaptureRouter dispatches AAMVA, MRZ, and barcode passthrough engines`() {
        val router = DocumentCaptureRouter(
            listOf(
                AamvaPdf417CaptureEngine(),
                IcaoMrzCaptureEngine(),
                BarcodePassthroughEngine()
            )
        )

        val dlType = ResolvedDocumentType(
            packId = "us",
            packVersion = "1.0.0",
            qualifiedTypeId = "us:drivers_license",
            definition = DocumentTypeDefinition(
                typeId = "drivers_license",
                category = "identity",
                displayName = "Driver's License",
                captureModes = listOf(CAPTURE_ENGINE_AAMVA_PDF417, "photo", "manual")
            ),
            effectiveCaptureModes = listOf(CAPTURE_ENGINE_AAMVA_PDF417, "photo", "manual"),
            effectiveSupportedScans = listOf("photo", "pdf417"),
            isDegraded = false
        )

        val dlResult = router.route(dlType, CaptureRequest(rawPayload = syntheticAamva, barcodeFormat = "PDF417"))
        assertTrue(dlResult.isSuccess)
        assertEquals(CAPTURE_ENGINE_AAMVA_PDF417, dlResult.engine)
        assertEquals("D12345678", dlResult.fields["doc_number"])

        val smart = router.smartScan(ocrText = buildSyntheticTd3Passport(), activePackIds = setOf("global"))
        assertNotNull(smart)
        assertEquals("global:passport", smart.first.qualifiedTypeId)
        assertEquals(true, smart.second.checkDigitsValid)
    }

    @Test
    fun `ParsedTd1CardMrz emits full_name and date_of_birth for EAD cards`() {
        val parsed = IcaoMrzParser.parseTd1Card(buildSyntheticGreenCardMrz())
        assertNotNull(parsed)
        val fields = parsed.toFieldMap()
        assertEquals("JANE MARIE DOE", fields["full_name"])
        assertEquals("JANE MARIE DOE", fields["holder_name"])
        assertEquals("1990-05-15", fields["date_of_birth"])
        assertEquals("1990-05-15", fields["dob"])
    }
}
