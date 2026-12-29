package com.impactflowlabs.cardkeeper.pack

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class RegionPackPreviewTest {

    private val globalEntry = PackIndexEntry(
        packId = "global",
        displayName = "Global Essentials",
        version = "1.0.0",
        file = "global.pack.json",
        sha256 = "sha256-000",
        countryCode = "XX"
    )

    private val usEntry = PackIndexEntry(
        packId = "us",
        displayName = "United States Pack",
        version = "1.2.0",
        file = "us.pack.json",
        sha256 = "sha256-111",
        countryCode = "US"
    )

    private val inEntry = PackIndexEntry(
        packId = "in",
        displayName = "India Pack",
        version = "1.0.0",
        file = "in.pack.json",
        sha256 = "sha256-222",
        countryCode = "IN",
        languages = listOf("en", "hi"),
        labels = mapOf("en" to "India", "hi" to "भारत")
    )

    @Test
    fun `buildRegionPackPreview returns null for global pack`() {
        val registry = RegionPackRegistry(emptyMap(), emptyMap())
        assertNull(buildRegionPackPreview(globalEntry, registry))
    }

    @Test
    fun `buildRegionPackPreview excludes global documents and preserves field order`() {
        val globalDoc = ResolvedDocumentType(
            packId = "global",
            packVersion = "1.0.0",
            qualifiedTypeId = "global:credit_card",
            definition = DocumentTypeDefinition(
                typeId = "credit_card",
                category = "finance",
                displayName = "Credit Card"
            ),
            effectiveCaptureModes = listOf("ocr"),
            effectiveSupportedScans = listOf("photo"),
            isDegraded = false
        )
        val usLicense = ResolvedDocumentType(
            packId = "us",
            packVersion = "1.2.0",
            qualifiedTypeId = "us:drivers_license",
            definition = DocumentTypeDefinition(
                typeId = "drivers_license",
                category = "identity",
                displayName = "Driver's License",
                fields = listOf(
                    DocumentFieldDefinition(
                        key = "expiry_date",
                        label = "Expiry Date",
                        displayOrder = 2,
                        required = false
                    ),
                    DocumentFieldDefinition(
                        key = "license_number",
                        label = "License Number",
                        sensitive = true,
                        displayOrder = 1,
                        required = true
                    )
                )
            ),
            effectiveCaptureModes = listOf("aamva_pdf417", "ocr"),
            effectiveSupportedScans = listOf("photo", "pdf417"),
            isDegraded = false
        )
        val registry = RegionPackRegistry(
            packs = emptyMap(),
            documentTypes = linkedMapOf(
                globalDoc.qualifiedTypeId to globalDoc,
                usLicense.qualifiedTypeId to usLicense
            )
        )

        val preview = assertNotNull(buildRegionPackPreview(usEntry, registry))
        assertEquals("us", preview.packId)
        assertEquals("United States Pack", preview.displayName)
        assertEquals("US", preview.countryCode)
        assertEquals("1.2.0", preview.version)
        assertNull(preview.failureReason)
        assertFalse(preview.isUnavailable)
        assertEquals(1, preview.documents.size)

        val doc = preview.documents.single()
        assertEquals("us:drivers_license", doc.qualifiedTypeId)
        assertEquals("Driver's License", doc.displayName)
        assertEquals("Photo · PDF417 · OCR", doc.modeSummary())
        assertEquals(listOf("License Number", "Expiry Date"), doc.fields.map { it.label })
        assertTrue(doc.fields.first().sensitive)
        assertTrue(doc.fields.first().required)
        assertFalse(doc.fields.last().sensitive)
    }

    @Test
    fun `buildRegionPackPreview surfaces degraded document metadata and localized labels`() {
        val aadhaar = ResolvedDocumentType(
            packId = "in",
            packVersion = "1.0.0",
            qualifiedTypeId = "in:aadhaar",
            definition = DocumentTypeDefinition(
                typeId = "aadhaar",
                category = "identity",
                displayName = "Aadhaar Card",
                labels = mapOf("hi" to "आधार कार्ड"),
                fields = listOf(
                    DocumentFieldDefinition(
                        key = "uid",
                        label = "Aadhaar Number",
                        labels = mapOf("hi" to "आधार संख्या"),
                        sensitive = true,
                        displayOrder = 1
                    )
                )
            ),
            effectiveCaptureModes = listOf("photo"),
            effectiveSupportedScans = listOf("photo", "qr"),
            isDegraded = true,
            degradationReason = "Missing capability: aadhaar_secure_qr"
        )
        val registry = RegionPackRegistry(
            packs = emptyMap(),
            documentTypes = mapOf(aadhaar.qualifiedTypeId to aadhaar)
        )

        val preview = assertNotNull(buildRegionPackPreview(inEntry, registry, localeTag = "hi-IN"))
        assertEquals("भारत", preview.displayName)
        val doc = preview.documents.single()
        assertEquals("आधार कार्ड", doc.displayName)
        assertEquals("आधार संख्या", doc.fields.single().label)
        assertTrue(doc.isDegraded)
        assertEquals("Missing capability: aadhaar_secure_qr", doc.degradationReason)
    }

    @Test
    fun `buildRegionPackPreview handles null registry and failed pack cleanly`() {
        val nullPreview = assertNotNull(buildRegionPackPreview(usEntry, registry = null))
        assertTrue(nullPreview.isUnavailable)
        assertNotNull(nullPreview.failureReason)

        val failedRegistry = RegionPackRegistry(
            packs = emptyMap(),
            documentTypes = emptyMap(),
            failures = listOf(PackLoadFailure(packId = "us", reason = "Checksum mismatch"))
        )
        val failedPreview = assertNotNull(buildRegionPackPreview(usEntry, failedRegistry))
        assertTrue(failedPreview.isUnavailable)
        assertEquals("Checksum mismatch", failedPreview.failureReason)
    }

    @Test
    fun `mode and category formatters produce clean human labels`() {
        assertEquals("Identity", formatPreviewCategoryLabel("identity"))
        assertEquals("PDF417", formatPreviewModeLabel("aamva_pdf417"))
        assertEquals("NFC", formatPreviewModeLabel("nfc_emv"))
        assertEquals("QR", formatPreviewModeLabel("aadhaar_secure_qr"))
        assertEquals("MRZ", formatPreviewModeLabel("icao_mrz"))
        assertEquals("OCR", formatPreviewModeLabel("mlkit_text"))
        assertEquals("Barcode", formatPreviewModeLabel("barcode_passthrough"))
        assertEquals("Custom Mode", formatPreviewModeLabel("custom_mode"))
    }

    @Test
    fun `modeSummary maps real bundled engine slugs without raw names`() {
        val card = DocumentTypePreview(
            qualifiedTypeId = "global:credit_card",
            displayName = "Credit Card",
            category = "finance",
            captureModes = listOf("nfc_emv", "mlkit_text", "photo", "manual"),
            supportedScans = listOf("photo", "nfc"),
            fields = emptyList(),
            isDegraded = false
        )
        assertEquals("Photo · NFC · OCR · Manual", card.modeSummary())

        val rewards = DocumentTypePreview(
            qualifiedTypeId = "global:rewards_card",
            displayName = "Rewards Card",
            category = "rewards",
            captureModes = listOf("barcode_passthrough", "mlkit_text", "photo", "manual"),
            supportedScans = listOf("photo", "barcode", "qr"),
            fields = emptyList(),
            isDegraded = false
        )
        assertEquals("Photo · Barcode · QR · OCR · Manual", rewards.modeSummary())
    }
}
