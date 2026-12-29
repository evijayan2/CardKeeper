package com.impactflowlabs.cardkeeper.pack

import com.google.common.truth.Truth.assertThat
import com.impactflowlabs.cardkeeper.pipeline.CURRENT_SCHEMA_VERSION
import org.junit.jupiter.api.Test
import java.io.File

class BundledRegionPacksTest {

    private val packsDir = File("src/main/assets/packs")

    @Test
    fun `pack-index checksums verify byte-for-byte and all bundled document types load cleanly`() {
        val indexFile = File(packsDir, "pack-index.json")
        assertThat(indexFile.exists()).isTrue()

        val index = RegionPackParser.parseIndex(indexFile.readText(Charsets.UTF_8))
        val allPackIds = index.packs.map { it.packId }.toSet()
        assertThat(allPackIds).contains("global")

        val loader = RegionPackLoader(
            clientSchemaVersion = CURRENT_SCHEMA_VERSION,
            clientCapabilities = setOf("aadhaar_secure_qr", "aamva_pdf417", "icao_mrz"),
            verifyChecksums = true
        )
        // Pre-warm JVM classes, kotlinx.serialization serializers, and JCA SHA-256 provider
        // so the <100ms budget measures registry merge work rather than first-touch classloading.
        val warmupRegistry = loader.loadEnabledPacks(
            index = index,
            enabledPackIds = allPackIds,
            readDocumentTypeBytes = { relPath -> File(packsDir, relPath).readBytes() }
        ) { entry ->
            File(packsDir, entry.file).readBytes()
        }
        assertThat(warmupRegistry.failures).isEmpty()

        val startNs = System.nanoTime()
        val registry = loader.loadEnabledPacks(
            index = index,
            enabledPackIds = allPackIds,
            readDocumentTypeBytes = { relPath -> File(packsDir, relPath).readBytes() }
        ) { entry ->
            File(packsDir, entry.file).readBytes()
        }
        val elapsedMs = (System.nanoTime() - startNs) / 1_000_000L

        assertThat(registry.failures).isEmpty()
        assertThat(elapsedMs).isLessThan(100L)

        // Dynamically verify every declared document type loaded and no pack JSON files are orphaned.
        var expectedDocCount = 0
        for (entry in index.packs) {
            val manifest = registry.packs[entry.packId]
            assertThat(manifest).isNotNull()

            val declaredFiles = manifest!!.documentTypeFiles.map { it.file }.toSet()
            expectedDocCount += manifest.documentTypes.size

            val packSubDir = File(packsDir, entry.packId)
            if (packSubDir.isDirectory) {
                val diskFiles = packSubDir.listFiles()
                    .orEmpty()
                    .filter { it.isFile && it.extension == "json" }
                    .map { "${entry.packId}/${it.name}" }
                    .toSet()
                assertThat(diskFiles).containsExactlyElementsIn(declaredFiles)
            }
        }
        assertThat(registry.documentTypes).hasSize(expectedDocCount)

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
        val maskedField = aadhaar.fields.first { it.key == "uid" }
        assertThat(maskedField.maskPattern).isEqualTo("XXXX-XXXX-####")
        assertThat(maskedField.sensitive).isTrue()
        assertThat(maskedField.displayOrder).isEqualTo(1)
        assertThat(maskedField.cardFaceSlot).isEqualTo("primary")
    }

    @Test
    fun `credit card CVV is sensitive with a fully masking pattern`() {
        val index = RegionPackParser.parseIndex(File(packsDir, "pack-index.json").readText(Charsets.UTF_8))
        val registry = RegionPackLoader(
            clientSchemaVersion = CURRENT_SCHEMA_VERSION,
            clientCapabilities = emptySet(),
            verifyChecksums = true
        ).loadEnabledPacks(
            index = index,
            enabledPackIds = setOf("global"),
            readDocumentTypeBytes = { relPath -> File(packsDir, relPath).readBytes() }
        ) { entry ->
            File(packsDir, entry.file).readBytes()
        }

        assertThat(registry.failures).isEmpty()
        assertThat(registry.getDocumentType("global:debit_card")?.definition?.displayName)
            .isEqualTo("Debit Card")
        val creditCard = registry.getDocumentType("global:credit_card")!!.definition
        assertThat(creditCard.supportedScans).contains("nfc")
        assertThat(creditCard.captureModes).contains("nfc_emv")
        val cvv = creditCard.fields.first { it.key == "cvv" }
        assertThat(cvv.sensitive).isTrue()
        assertThat(cvv.maskPattern).isNotNull()
        assertThat(cvv.maskPattern!!.contains('#')).isFalse()
        assertThat(com.impactflowlabs.cardkeeper.ui.document.FieldMaskFormatter.mask("712", cvv.maskPattern, sensitive = true))
            .isEqualTo("•••")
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

    @Test
    fun `global passport declares all passport fields and enables quickCopy only on passport number`() {
        val passportFile = File(packsDir, "global/passport.json")
        val passport = RegionPackParser.parseDocumentType("global", passportFile.readText(Charsets.UTF_8))

        assertThat(passport.fields.map { it.key }).containsExactly(
            "passport_number",
            "surname",
            "given_names",
            "nationality",
            "dob",
            "date_of_expiry",
            "country_code",
            "sex",
            "place_of_birth",
            "date_of_issue",
            "place_of_issue",
            "authority",
            "endorsements",
            "file_number",
            "father_name",
            "mother_name",
            "spouse_name",
            "address"
        )
        assertThat(passport.fields.filter { it.quickCopy }.map { it.key })
            .containsExactly("passport_number")
        assertThat(passport.fields.first { it.key == "address" }.inputType).isEqualTo("multiline")
        assertThat(passport.fields.first { it.key == "date_of_issue" }.inputType).isEqualTo("date")
    }

    @Test
    fun `legacy document fields are declared in bundled packs with sensitive vid and health insurance expiry`() {
        val aadhaar = RegionPackParser.parseDocumentType("in", File(packsDir, "in/aadhaar.json").readText(Charsets.UTF_8))
        val vid = aadhaar.fields.first { it.key == "vid" }
        assertThat(vid.sensitive).isTrue()
        assertThat(vid.quickCopy).isFalse()
        assertThat(aadhaar.fields.first { it.key == "uid" }.sensitive).isTrue()
        assertThat(
            com.impactflowlabs.cardkeeper.ui.document.isSensitiveExtraFieldKey("vid")
        ).isTrue()

        val insurance = RegionPackParser.parseDocumentType("us", File(packsDir, "us/health_insurance.json").readText(Charsets.UTF_8))
        assertThat(insurance.fields.map { it.key }).containsAtLeast(
            "policy_holder_name",
            "expiry_date",
            "customer_service_number",
            "website",
            "insurance_type",
            "notes"
        )
        assertThat(insurance.fields.first { it.key == "expiry_date" }.inputType).isEqualTo("date")

        val custom = com.impactflowlabs.cardkeeper.ui.document.customCardDocumentType("finance").definition
        assertThat(custom.fields.map { it.key }).containsAtLeast("barcode_value", "qr_code")

        val greenCard = RegionPackParser.parseDocumentType("us", File(packsDir, "us/green_card.json").readText(Charsets.UTF_8))
        assertThat(greenCard.fields.map { it.key }).containsAtLeast(
            "country_of_birth",
            "dob",
            "sex",
            "resident_since"
        )
        val pan = RegionPackParser.parseDocumentType("in", File(packsDir, "in/pan.json").readText(Charsets.UTF_8))
        assertThat(pan.fields.map { it.key }).containsAtLeast("issue_date", "acknowledgement_number")
    }
}
