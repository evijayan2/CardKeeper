package com.impactflowlabs.cardkeeper.pack

import com.google.common.truth.Truth.assertThat
import com.impactflowlabs.cardkeeper.pipeline.CURRENT_SCHEMA_VERSION
import org.junit.jupiter.api.Test
import java.io.File

class RegionPackPreviewIntegrationTest {

    private val packsDir = File("src/main/assets/packs")

    @Test
    fun `bundled US pack preview includes US documents only and excludes global`() {
        val index = RegionPackParser.parseIndex(File(packsDir, "pack-index.json").readText(Charsets.UTF_8))
        val usEntry = index.packs.first { it.packId == "us" }
        val registry = RegionPackLoader(
            clientSchemaVersion = CURRENT_SCHEMA_VERSION,
            clientCapabilities = setOf("aadhaar_secure_qr", "aamva_pdf417", "icao_mrz"),
            verifyChecksums = true
        ).loadEnabledPacks(
            index = index,
            enabledPackIds = setOf("global", "us"),
            readDocumentTypeBytes = { relPath -> File(packsDir, relPath).readBytes() }
        ) { entry ->
            File(packsDir, entry.file).readBytes()
        }

        val preview = buildRegionPackPreview(usEntry, registry, localeTag = "en-US")
        assertThat(preview).isNotNull()
        assertThat(preview!!.isUnavailable).isFalse()
        assertThat(preview.documents).isNotEmpty()
        assertThat(preview.documents.all { it.qualifiedTypeId.startsWith("us:") }).isTrue()
        assertThat(preview.documents.any { it.qualifiedTypeId == "us:drivers_license" }).isTrue()
        assertThat(preview.documents.all { it.fields.isNotEmpty() }).isTrue()
        assertThat(preview.documents.flatMap { doc ->
            (doc.supportedScans + doc.captureModes).map(::formatPreviewModeLabel)
        }).containsNoneOf("mlkit_text", "barcode_passthrough", "Mlkit Text", "Barcode Passthrough")
    }

    @Test
    fun `bundled India pack preview keeps global out and localizes to Hindi`() {
        val index = RegionPackParser.parseIndex(File(packsDir, "pack-index.json").readText(Charsets.UTF_8))
        val inEntry = index.packs.first { it.packId == "in" }
        val registry = RegionPackLoader(
            clientSchemaVersion = CURRENT_SCHEMA_VERSION,
            clientCapabilities = setOf("aadhaar_secure_qr", "aamva_pdf417", "icao_mrz"),
            verifyChecksums = true
        ).loadEnabledPacks(
            index = index,
            enabledPackIds = setOf("global", "in"),
            readDocumentTypeBytes = { relPath -> File(packsDir, relPath).readBytes() }
        ) { entry ->
            File(packsDir, entry.file).readBytes()
        }

        val preview = buildRegionPackPreview(inEntry, registry, localeTag = "hi-IN")
        assertThat(preview).isNotNull()
        assertThat(preview!!.isUnavailable).isFalse()
        assertThat(preview.displayName).isEqualTo("भारत")
        assertThat(preview.documents.all { it.qualifiedTypeId.startsWith("in:") }).isTrue()
        assertThat(preview.documents.any { it.qualifiedTypeId == "in:aadhaar" }).isTrue()
        val aadhaar = preview.documents.first { it.qualifiedTypeId == "in:aadhaar" }
        assertThat(aadhaar.modeSummary()).contains("OCR")
        assertThat(aadhaar.modeSummary()).doesNotContain("Mlkit")
    }
}
