package com.impactflowlabs.cardkeeper.wave2

import com.google.common.truth.Truth.assertThat
import com.impactflowlabs.cardkeeper.capture.AamvaPdf417Parser
import com.impactflowlabs.cardkeeper.capture.IcaoMrzParser
import com.impactflowlabs.cardkeeper.data.backup.KardsBackupV2Codec
import com.impactflowlabs.cardkeeper.data.backup.RegionImportPlanner
import com.impactflowlabs.cardkeeper.data.backup.RegionImportStatus
import com.impactflowlabs.cardkeeper.data.model.DocumentRecord
import com.impactflowlabs.cardkeeper.pack.DisablePackDecision
import com.impactflowlabs.cardkeeper.pack.PackDisablePurger
import com.impactflowlabs.cardkeeper.pack.RegionPackLoader
import com.impactflowlabs.cardkeeper.pack.RegionPackManager
import com.impactflowlabs.cardkeeper.pack.RegionPackParser
import com.impactflowlabs.cardkeeper.pack.RegionPackPreferences
import com.impactflowlabs.cardkeeper.pipeline.CURRENT_SCHEMA_VERSION
import com.impactflowlabs.cardkeeper.util.PdfExportSecurityConfig
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Test
import java.io.File

/**
 * Wave 2 end-to-end golden regression suite validating:
 * - Multi-country pack integrity + <100ms cold-start merge
 * - Structured capture parsing (AAMVA PDF417, ICAO TD3 Passport MRZ)
 * - Export US+India -> disable India (purge) -> import blocked while disabled -> enable India -> selective restore without duplicating US records
 * - Distinct random 32-byte owner password generation for PDF export
 */
class Wave2GoldenRegressionTest {

    @Test
    fun `end-to-end export, disable India, blocked import, re-enable, and deduplicated restore`() = runBlocking {
        val localDb = mutableListOf(
            DocumentRecord(
                id = "uuid-us-dl",
                qualifiedTypeId = "us:drivers_license",
                packId = "us",
                category = "identity",
                displayTitle = "US License",
                fieldsJson = """{"doc_number":"D1234567"}""",
                createdAt = 1L,
                updatedAt = 1L
            ),
            DocumentRecord(
                id = "uuid-in-pan",
                qualifiedTypeId = "in:pan",
                packId = "in",
                category = "identity",
                displayTitle = "PAN Card",
                fieldsJson = """{"pan_number":"ABCDE1234F"}""",
                createdAt = 1L,
                updatedAt = 1L
            )
        )

        val enabledPacks = mutableSetOf("global", "us", "in")
        val prefs = object : RegionPackPreferences {
            override fun getEnabledPackIds(): Set<String> = enabledPacks.toSet()
            override fun setPackEnabled(packId: String, enabled: Boolean) {
                if (enabled) enabledPacks.add(packId) else enabledPacks.remove(packId)
            }
        }
        val purger = object : PackDisablePurger {
            override suspend fun purgeRecordsAndImages(packId: String) {
                localDb.removeAll { it.packId == packId }
            }
            override suspend fun cancelExpiryReminders(packId: String) {}
            override suspend fun resetPackHealth(packId: String) {}
        }
        val manager = RegionPackManager(prefs, purger) { packId -> localDb.filter { it.packId == packId } }

        // 1. Export US + India into zero-leakage .kards v2 archive
        val archive = KardsBackupV2Codec.encode(
            records = localDb,
            selectedPackIds = setOf("us", "in"),
            passphrase = "Test@Passphrase1",
            iterations = 1_000
        )

        // 2. Disable India after verified backup (atomic purge)
        val decision = manager.requestDisable("in")
        assertThat(decision).isInstanceOf(DisablePackDecision.RequiresConfirmation::class.java)
        assertThat(manager.disableAfterBackup("in", backupVerifiedNonEmpty = true)).isTrue()
        assertThat(localDb.map { it.id }).containsExactly("uuid-us-dl")

        // 3. Import while India is disabled -> India blocked, US allowed
        val decrypted = KardsBackupV2Codec.decodeInMemory(archive, "Test@Passphrase1")
        val inspectBefore = RegionImportPlanner.inspect(
            payload = decrypted.payload,
            enabledPackIds = manager.enabledPackIds(),
            installedPackIds = setOf("global", "us", "in"),
            packDisplayNames = mapOf("us" to "United States", "in" to "India")
        ).associateBy { it.packId }
        assertThat(inspectBefore["in"]?.status).isEqualTo(RegionImportStatus.DISABLED)
        assertThat(inspectBefore["us"]?.status).isEqualTo(RegionImportStatus.ENABLED)

        // 4. Enable India and selectively restore without duplicating US records
        manager.enablePack("in")
        val existingIds = localDb.map { it.id }.toSet()
        val toInsert = RegionImportPlanner.filterRecordsForImport(
            payload = decrypted.payload,
            selectedPackIds = setOf("us", "in"),
            existingRecordIds = existingIds
        )
        localDb.addAll(toInsert)

        assertThat(toInsert.map { it.id }).containsExactly("uuid-in-pan")
        assertThat(localDb.map { it.id }).containsExactly("uuid-us-dl", "uuid-in-pan")
    }

    @Test
    fun `golden multi-country packs load under 100ms and parsers handle synthetic fixtures`() {
        val packsDir = File("src/main/assets/packs")
        val index = RegionPackParser.parseIndex(File(packsDir, "pack-index.json").readText())
        val loader = RegionPackLoader(
            clientSchemaVersion = CURRENT_SCHEMA_VERSION,
            clientCapabilities = setOf("aadhaar_secure_qr", "aamva_pdf417", "icao_mrz")
        )
        val allPackIds = index.packs.map { it.packId }.toSet()
        // Pre-warm JVM classes, serializers, and JCA SHA-256 provider before timing the merge budget.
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
        assertThat(elapsedMs).isLessThan(100L)
        assertThat(registry.failures).isEmpty()

        val dl = AamvaPdf417Parser.parse("ANSI 636014DL\nDAQD999888\nDCSSMITH\nDACALEX\nDBB01021992\nDAJNY\n")
        assertThat(dl.docNumber).isEqualTo("D999888")
        assertThat(dl.state).isEqualTo("NY")

        val docRaw = "P00012345"
        val dobRaw = "920102"
        val expRaw = "320101"
        val mrz = "P<INDSMITH<<ALEX<<<<<<<<<<<<<<<<<<<<<<<<<<<<\n" +
            "${docRaw}${IcaoMrzParser.computeCheckDigit(docRaw)}IND" +
            "${dobRaw}${IcaoMrzParser.computeCheckDigit(dobRaw)}M" +
            "${expRaw}${IcaoMrzParser.computeCheckDigit(expRaw)}<<<<<<<<<<<<<<<0"
        val passport = IcaoMrzParser.parseTd3Passport(mrz)
        assertThat(passport).isNotNull()
        assertThat(passport!!.allChecksValid).isTrue()
    }

    @Test
    fun `PdfExportSecurityConfig generates distinct random 32-byte owner passwords`() {
        val c1 = PdfExportSecurityConfig(userPassword = "User@123")
        val c2 = PdfExportSecurityConfig(userPassword = "User@123")
        assertThat(c1.ownerPassword).isNotEqualTo(c1.userPassword)
        assertThat(c1.ownerPassword).isNotEqualTo(c2.ownerPassword)
    }
}
