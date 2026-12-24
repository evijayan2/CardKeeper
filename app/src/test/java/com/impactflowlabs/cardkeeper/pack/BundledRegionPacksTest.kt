package com.impactflowlabs.cardkeeper.pack

import com.google.common.truth.Truth.assertThat
import com.impactflowlabs.cardkeeper.pipeline.CURRENT_SCHEMA_VERSION
import org.junit.jupiter.api.Test
import java.io.File

class BundledRegionPacksTest {

    private val packsDir = File("src/main/assets/packs")

    @Test
    fun `pack-index checksums verify byte-for-byte and all 14 document types load cleanly`() {
        val indexFile = File(packsDir, "pack-index.json")
        assertThat(indexFile.exists()).isTrue()

        val index = RegionPackParser.parseIndex(indexFile.readText(Charsets.UTF_8))
        assertThat(index.packs.map { it.packId }).containsExactly("global", "in", "us").inOrder()

        val startNs = System.nanoTime()
        val registry = RegionPackLoader(
            clientSchemaVersion = CURRENT_SCHEMA_VERSION,
            clientCapabilities = setOf("aadhaar_secure_qr", "aamva_pdf417", "icao_mrz"),
            verifyChecksums = true
        ).loadEnabledPacks(
            index = index,
            enabledPackIds = setOf("global", "in", "us"),
            readDocumentTypeBytes = { relPath -> File(packsDir, relPath).readBytes() }
        ) { entry ->
            File(packsDir, entry.file).readBytes()
        }
        val elapsedMs = (System.nanoTime() - startNs) / 1_000_000L

        assertThat(registry.failures).isEmpty()
        assertThat(elapsedMs).isLessThan(100L)

        // Expected 14 namespaced document types across global (5), in (4), us (5)
        assertThat(registry.documentTypes.keys).containsExactly(
            "global:credit_card",
            "global:passport",
            "global:rewards_card",
            "global:gift_card",
            "global:cheque",
            "in:aadhaar",
            "in:pan",
            "in:voter_id",
            "in:driving_license",
            "us:drivers_license",
            "us:green_card",
            "us:health_insurance",
            "us:wholesale_club",
            "us:global_entry"
        )

        // US SSN must remain intentionally excluded from the built-in pack
        assertThat(registry.getDocumentType("us:ssn")).isNull()

        // Every type carrying an extractions block must parse strictly via PipelineJsonParser
        for ((qualifiedId, resolved) in registry.documentTypes) {
            assertThat(resolved.isDegraded).isFalse()
            if (resolved.definition.extractions != null) {
                val spec = registry.resolveExtractions(qualifiedId)
                assertThat(spec).isNotNull()
                assertThat(spec!!.extractions).isNotEmpty()
            }
        }
    }

    @Test
    fun `india pack provides Hindi i18n labels and masked Aadhaar default`() {
        val inFile = File(packsDir, "in.pack.json")
        val manifest = RegionPackParser.parseManifest(inFile.readText(Charsets.UTF_8))

        assertThat(manifest.localizedDisplayName("hi-IN")).isEqualTo("भारत")
        val aadhaarFile = File(packsDir, "in/aadhaar.json")
        val aadhaar = RegionPackParser.parseDocumentType("in", aadhaarFile.readText(Charsets.UTF_8))
        assertThat(aadhaar.localizedDisplayName("hi")).isEqualTo("आधार कार्ड")
        val maskedField = aadhaar.fields.first { it.key == "masked_aadhaar_number" }
        assertThat(maskedField.maskPattern).isEqualTo("XXXX-XXXX-####")
        assertThat(maskedField.sensitive).isTrue()
    }

    @Test
    fun `tampered split document type file is rejected by SHA-256 verification`() {
        val index = RegionPackParser.parseIndex(File(packsDir, "pack-index.json").readText(Charsets.UTF_8))
        val registry = RegionPackLoader(
            clientSchemaVersion = CURRENT_SCHEMA_VERSION,
            clientCapabilities = setOf("aadhaar_secure_qr", "aamva_pdf417", "icao_mrz"),
            verifyChecksums = true
        ).loadEnabledPacks(
            index = index,
            enabledPackIds = setOf("global"),
            readDocumentTypeBytes = { relPath ->
                val bytes = File(packsDir, relPath).readBytes()
                if (relPath == "global/passport.json") bytes + " ".toByteArray() else bytes
            }
        ) { entry ->
            File(packsDir, entry.file).readBytes()
        }

        assertThat(registry.failures).hasSize(1)
        assertThat(registry.failures.first().packId).isEqualTo("global")
        assertThat(registry.documentTypes).isEmpty()
    }
}
