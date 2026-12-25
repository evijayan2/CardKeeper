package com.impactflowlabs.cardkeeper.pack

import com.impactflowlabs.cardkeeper.pipeline.CURRENT_SCHEMA_VERSION
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class RegionPackTest {

    private val globalPackJson = """
        {
          "packId": "global",
          "displayName": "Global Essentials",
          "version": "1.0.0",
          "minSchemaVersion": 2,
          "countryCode": "XX",
          "languages": ["en"],
          "documentTypes": [
            {
              "typeId": "credit_card",
              "category": "finance",
              "displayName": "Credit Card",
              "cardColorToken": "midnight_blue",
              "captureModes": ["ocr", "photo", "manual"],
              "supportedScans": ["photo"],
              "fields": [
                {
                  "key": "card_number",
                  "label": "Card Number",
                  "sensitive": true,
                  "maskPattern": "•••• •••• •••• ####",
                  "required": true,
                  "displayOrder": 1,
                  "cardFaceSlot": "primary",
                  "inputType": "masked_id",
                  "quickCopy": true
                },
                {
                  "key": "holder_name",
                  "label": "Cardholder Name"
                }
              ],
              "extractions": {
                "card_number": {
                  "steps": [
                    { "op": "ocr", "scope": "full" },
                    { "op": "regex", "pattern": "\\b\\d{16}\\b" },
                    { "op": "validate", "rule": "luhn" }
                  ]
                }
              }
            }
          ]
        }
    """.trimIndent()

    private val indiaPackJson = """
        {
          "packId": "in",
          "displayName": "India Pack",
          "version": "1.0.0",
          "minSchemaVersion": 2,
          "requiredCapabilities": ["aadhaar_secure_qr"],
          "countryCode": "IN",
          "languages": ["en", "hi"],
          "labels": {
            "en": "India",
            "hi": "भारत"
          },
          "documentTypes": [
            {
              "typeId": "driving_license",
              "category": "identity",
              "displayName": "Driving Licence",
              "labels": {
                "en": "Driving Licence",
                "hi": "ड्राइविंग लाइसेंस",
                "en-IN": "Indian Driving Licence"
              },
              "captureModes": ["qr", "ocr", "photo", "manual"],
              "supportedScans": ["photo", "qr"],
              "fields": [
                {
                  "key": "dl_number",
                  "label": "Licence Number",
                  "labels": { "hi": "लाइसेंस संख्या" },
                  "sensitive": true
                }
              ]
            }
          ]
        }
    """.trimIndent()

    private val usPackJson = """
        {
          "packId": "us",
          "displayName": "United States Pack",
          "version": "1.0.0",
          "minSchemaVersion": 3,
          "countryCode": "US",
          "languages": ["en"],
          "documentTypes": [
            {
              "typeId": "drivers_license",
              "category": "identity",
              "displayName": "Driver's License",
              "captureModes": ["pdf417", "ocr", "photo", "manual"],
              "supportedScans": ["photo", "pdf417"],
              "requiredCapabilities": ["aamva_pdf417"],
              "fields": []
            }
          ]
        }
    """.trimIndent()

    @Test
    fun `PackIntegrityVerifier accepts valid raw, prefixed, and sidecar SHA-256 checksums`() {
        val bytes = globalPackJson.encodeToByteArray()
        val digest = sha256Hex(bytes)

        assertTrue(PackIntegrityVerifier.verify(bytes, digest))
        assertTrue(PackIntegrityVerifier.verify(bytes, "sha256-$digest"))
        assertTrue(PackIntegrityVerifier.verify(bytes, "sha256:$digest"))
        assertTrue(PackIntegrityVerifier.verify(bytes, "$digest  global.json"))
    }

    @Test
    fun `PackIntegrityVerifier rejects tampered payload or malformed checksum`() {
        val bytes = globalPackJson.encodeToByteArray()
        val digest = sha256Hex(bytes)
        val tampered = (globalPackJson + " ").encodeToByteArray()

        assertFalse(PackIntegrityVerifier.verify(tampered, digest))
        assertFalse(PackIntegrityVerifier.verify(bytes, "not-a-valid-sha256"))
        assertFailsWith<PackIntegrityException> {
            PackIntegrityVerifier.requireValid(tampered, digest, "global")
        }
    }

    @Test
    fun `loader namespaces multi-pack types and skips disabled packs`() {
        val globalBytes = globalPackJson.encodeToByteArray()
        val indiaBytes = indiaPackJson.encodeToByteArray()
        val index = PackIndex(
            packs = listOf(
                PackIndexEntry("global", "Global", "1.0.0", "global.json", sha256Hex(globalBytes), "XX"),
                PackIndexEntry("in", "India", "1.0.0", "in.json", sha256Hex(indiaBytes), "IN")
            )
        )
        val payloads = mapOf("global" to globalBytes, "in" to indiaBytes)

        val registry = RegionPackLoader(
            clientSchemaVersion = CURRENT_SCHEMA_VERSION,
            clientCapabilities = setOf("aadhaar_secure_qr")
        ).loadEnabledPacks(index, setOf("global")) { payloads.getValue(it.packId) }

        assertTrue(registry.failures.isEmpty())
        assertNotNull(registry.getDocumentType("global:credit_card"))
        assertNull(registry.getDocumentType("in:driving_license"))
        assertEquals(1, registry.getByCategory("finance").size)
    }

    @Test
    fun `loader isolates tampered pack without breaking healthy packs`() {
        val globalBytes = globalPackJson.encodeToByteArray()
        val indiaBytes = indiaPackJson.encodeToByteArray()
        val index = PackIndex(
            packs = listOf(
                PackIndexEntry("global", "Global", "1.0.0", "global.json", sha256Hex(globalBytes), "XX"),
                PackIndexEntry("in", "India", "1.0.0", "in.json", "0".repeat(64), "IN")
            )
        )
        val payloads = mapOf("global" to globalBytes, "in" to indiaBytes)

        val registry = RegionPackLoader().loadEnabledPacks(
            index,
            setOf("global", "in")
        ) { payloads.getValue(it.packId) }

        assertNotNull(registry.getDocumentType("global:credit_card"))
        assertNull(registry.getDocumentType("in:driving_license"))
        assertEquals(1, registry.failures.size)
        assertEquals("in", registry.failures.first().packId)
    }

    @Test
    fun `missing requiredCapabilities and newer minSchemaVersion degrade gracefully to photo and manual`() {
        val indiaBytes = indiaPackJson.encodeToByteArray()
        val usBytes = usPackJson.encodeToByteArray()
        val index = PackIndex(
            packs = listOf(
                PackIndexEntry("in", "India", "1.0.0", "in.json", sha256Hex(indiaBytes), "IN"),
                PackIndexEntry("us", "US", "1.0.0", "us.json", sha256Hex(usBytes), "US")
            )
        )
        val payloads = mapOf("in" to indiaBytes, "us" to usBytes)

        val registry = RegionPackLoader(
            clientSchemaVersion = 2,
            clientCapabilities = emptySet()
        ).loadEnabledPacks(index, setOf("in", "us")) { payloads.getValue(it.packId) }

        val indiaDl = registry.getDocumentType("in:driving_license")
        assertNotNull(indiaDl)
        assertTrue(indiaDl.isDegraded)
        assertEquals(listOf("photo", "manual"), indiaDl.effectiveCaptureModes)
        assertEquals(listOf("photo"), indiaDl.effectiveSupportedScans)
        assertTrue(indiaDl.degradationReason!!.contains("aadhaar_secure_qr"))

        val usDl = registry.getDocumentType("us:drivers_license")
        assertNotNull(usDl)
        assertTrue(usDl.isDegraded)
        assertEquals(listOf("photo", "manual"), usDl.effectiveCaptureModes)
        assertTrue(usDl.degradationReason!!.contains("schema v3"))
    }

    @Test
    fun `UI layout hints apply defaults and preserve explicit values`() {
        val manifest = RegionPackParser.parseManifest(globalPackJson)
        val card = manifest.documentTypes.first()
        assertEquals("midnight_blue", card.cardColorToken)

        val cardNumber = card.fields[0]
        assertEquals(1, cardNumber.displayOrder)
        assertEquals("primary", cardNumber.cardFaceSlot)
        assertEquals("masked_id", cardNumber.inputType)
        assertTrue(cardNumber.quickCopy)

        val holderName = card.fields[1]
        assertEquals(0, holderName.displayOrder)
        assertEquals("secondary", holderName.cardFaceSlot)
        assertEquals("text", holderName.inputType)
        assertFalse(holderName.quickCopy)
    }

    @Test
    fun `i18n label fallback resolves exact tag, base language, english, then default`() {
        val manifest = RegionPackParser.parseManifest(indiaPackJson)
        val dl = manifest.documentTypes.first()
        val field = dl.fields.first()

        assertEquals("Indian Driving Licence", dl.localizedDisplayName("en_IN"))
        assertEquals("ड्राइविंग लाइसेंस", dl.localizedDisplayName("hi-IN"))
        assertEquals("Driving Licence", dl.localizedDisplayName("fr-FR"))
        assertEquals("लाइसेंस संख्या", field.localizedLabel("hi"))
        assertEquals("Licence Number", field.localizedLabel("de-DE"))
    }

    @Test
    fun `invalid category outside the four fixed top-level categories is rejected`() {
        val badJson = globalPackJson.replace("\"finance\"", "\"medical\"")
        assertFailsWith<PackValidationException> {
            RegionPackParser.parseManifest(badJson)
        }
    }

    @Test
    fun `lazy extraction resolution parses pipeline only when requested`() {
        val bytes = globalPackJson.encodeToByteArray()
        val index = PackIndex(
            packs = listOf(
                PackIndexEntry("global", "Global", "1.0.0", "global.json", sha256Hex(bytes), "XX")
            )
        )
        val registry = RegionPackLoader().loadEnabledPacks(index, setOf("global")) { bytes }
        val spec = registry.resolveExtractions("global:credit_card")
        assertNotNull(spec)
        assertEquals(CURRENT_SCHEMA_VERSION, spec.schemaVersion)
        assertTrue(spec.extractions.containsKey("card_number"))
    }

    @Test
    fun `field scanAction defaults to null, accepts allowed modes, and rejects invalid values`() {
        val defaultDoc = RegionPackParser.parseDocumentType(
            "global",
            """
            {
              "typeId": "rewards_sample",
              "category": "rewards",
              "displayName": "Rewards Sample",
              "fields": [
                { "key": "name", "label": "Program Name" },
                { "key": "barcode_value", "label": "Member Number", "scanAction": "barcode" },
                { "key": "qr_value", "label": "QR Code", "scanAction": "qr" },
                { "key": "license_data", "label": "PDF417", "scanAction": "pdf417" }
              ]
            }
            """.trimIndent()
        )
        assertNull(defaultDoc.fields[0].scanAction)
        assertEquals("barcode", defaultDoc.fields[1].scanAction)
        assertEquals("qr", defaultDoc.fields[2].scanAction)
        assertEquals("pdf417", defaultDoc.fields[3].scanAction)

        assertFailsWith<PackValidationException> {
            RegionPackParser.parseDocumentType(
                "global",
                """
                {
                  "typeId": "bad_scan",
                  "category": "rewards",
                  "displayName": "Bad Scan",
                  "fields": [
                    { "key": "barcode_value", "label": "Code", "scanAction": "nfc" }
                  ]
                }
                """.trimIndent()
            )
        }
    }

    @Test
    fun `field inputType accepts multiline and rejects unsupported values`() {
        val doc = RegionPackParser.parseDocumentType(
            "global",
            """
            {
              "typeId": "note_sample",
              "category": "identity",
              "displayName": "Note Sample",
              "fields": [
                { "key": "notes", "label": "Notes", "inputType": "multiline" }
              ]
            }
            """.trimIndent()
        )
        assertEquals("multiline", doc.fields[0].inputType)

        assertFailsWith<PackValidationException> {
            RegionPackParser.parseDocumentType(
                "global",
                """
                {
                  "typeId": "bad_input",
                  "category": "identity",
                  "displayName": "Bad Input",
                  "fields": [
                    { "key": "notes", "label": "Notes", "inputType": "textarea" }
                  ]
                }
                """.trimIndent()
            )
        }
    }
}
