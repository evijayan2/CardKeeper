package com.impactflowlabs.cardkeeper.data.backup

import com.google.common.truth.Truth.assertThat
import com.impactflowlabs.cardkeeper.data.model.DocumentRecord
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import javax.crypto.AEADBadTagException

class KardsBackupV2Test {

    private val globalCard = DocumentRecord(
        id = "uuid-global-1",
        qualifiedTypeId = "global:credit_card",
        packId = "global",
        category = "finance",
        displayTitle = "Travel Card",
        fieldsJson = """{"card_number":"4111111111111111"}""",
        createdAt = 1L,
        updatedAt = 1L
    )

    private val indiaAadhaar = DocumentRecord(
        id = "uuid-in-1",
        qualifiedTypeId = "in:aadhaar",
        packId = "in",
        category = "identity",
        displayTitle = "Aadhaar Card",
        fieldsJson = """{"masked_aadhaar_number":"XXXX-XXXX-1234"}""",
        createdAt = 1L,
        updatedAt = 1L
    )

    private val usLicense = DocumentRecord(
        id = "uuid-us-1",
        qualifiedTypeId = "us:drivers_license",
        packId = "us",
        category = "identity",
        displayTitle = "CA License",
        fieldsJson = """{"doc_number":"D1234567"}""",
        createdAt = 1L,
        updatedAt = 1L
    )

    @Test
    fun `v2 outer header leaks zero region names or record metadata and round-trips in memory`() {
        val archive = KardsBackupV2Codec.encode(
            records = listOf(globalCard, indiaAadhaar, usLicense),
            selectedPackIds = setOf("global", "in", "us"),
            passphrase = "correct horse battery staple",
            images = mapOf("front.jpg" to byteArrayOf(1, 2, 3, 4)),
            iterations = 1_000
        )

        assertThat(KardsBackupV2Codec.isV2(archive)).isTrue()
        assertThat(KardsBackupV2Codec.isV2(ByteArray(40))).isFalse()

        // Ensure outer unencrypted bytes reveal no region IDs, card titles, or PII
        val asciiHeaderPreview = archive.copyOfRange(0, minOf(archive.size, 320)).decodeToString()
        assertThat(asciiHeaderPreview).doesNotContain("aadhaar")
        assertThat(asciiHeaderPreview).doesNotContain("Travel Card")
        assertThat(asciiHeaderPreview).doesNotContain("4111")
        assertThat(asciiHeaderPreview).doesNotContain("\"in\"")

        val decoded = KardsBackupV2Codec.decodeInMemory(archive, "correct horse battery staple")
        assertThat(decoded.payload.regions.keys).containsExactly("global", "in", "us")
        assertThat(decoded.images["front.jpg"]).isEqualTo(byteArrayOf(1, 2, 3, 4))

        assertThrows<AEADBadTagException> {
            KardsBackupV2Codec.decodeInMemory(archive, "wrong-passphrase")
        }
    }

    @Test
    fun `RegionImportPlanner blocks disabled and uninstalled packs and deduplicates UUIDs`() {
        val payload = BackupV2Payload(
            createdAtEpochMs = 1L,
            regions = mapOf(
                "global" to listOf(globalCard),
                "in" to listOf(indiaAadhaar),
                "de" to listOf(indiaAadhaar.copy(id = "uuid-de-1", packId = "de", qualifiedTypeId = "de:id"))
            )
        )

        val entries = RegionImportPlanner.inspect(
            payload = payload,
            enabledPackIds = setOf("global"),
            installedPackIds = setOf("global", "in"),
            packDisplayNames = mapOf("global" to "Global", "in" to "India", "de" to "Germany")
        )

        val byId = entries.associateBy { it.packId }
        assertThat(byId["global"]?.status).isEqualTo(RegionImportStatus.ENABLED)
        assertThat(byId["in"]?.status).isEqualTo(RegionImportStatus.DISABLED)
        assertThat(byId["in"]?.blockedMessage).isEqualTo(
            "India region is disabled. Enable India in Region Settings to import."
        )
        assertThat(byId["de"]?.status).isEqualTo(RegionImportStatus.NOT_INSTALLED)
        assertThat(byId["de"]?.blockedMessage).isEqualTo("Pack not installed.")

        val selection = RegionImportPlanner.selectAllEnabled(entries)
        assertThat(selection.selectedPackIds).containsExactly("global")
        assertThat(selection.skippedPackCount).isEqualTo(2)

        val imported = RegionImportPlanner.filterRecordsForImport(
            payload = payload,
            selectedPackIds = setOf("global", "in"),
            existingRecordIds = setOf("uuid-global-1")
        )
        assertThat(imported.map { it.id }).containsExactly("uuid-in-1")
    }

    @Test
    fun `decodeInMemory rejects tampered headers with invalid version, kdf, cipher, or iterations`() {
        val archive = KardsBackupV2Codec.encode(
            records = listOf(globalCard),
            selectedPackIds = setOf("global"),
            passphrase = "correct horse battery staple",
            iterations = 1_000
        )
        val headerLen = java.nio.ByteBuffer.wrap(archive, 8, 4).int
        val headerJson = archive.copyOfRange(12, 12 + headerLen).decodeToString()
        val ciphertext = archive.copyOfRange(12 + headerLen, archive.size)

        fun rebuild(newHeaderJson: String): ByteArray {
            val hb = newHeaderJson.encodeToByteArray()
            return java.io.ByteArrayOutputStream().use { out ->
                out.write("KARDSV2\n".encodeToByteArray())
                out.write(java.nio.ByteBuffer.allocate(4).putInt(hb.size).array())
                out.write(hb)
                out.write(ciphertext)
                out.toByteArray()
            }
        }

        assertThrows<IllegalArgumentException> {
            KardsBackupV2Codec.decodeInMemory(
                rebuild(headerJson.replace("\"iterations\":1000", "\"iterations\":10")),
                "correct horse battery staple"
            )
        }
        assertThrows<IllegalArgumentException> {
            KardsBackupV2Codec.decodeInMemory(
                rebuild(headerJson.replace("\"iterations\":1000", "\"iterations\":9000000")),
                "correct horse battery staple"
            )
        }
        assertThrows<IllegalArgumentException> {
            KardsBackupV2Codec.decodeInMemory(
                rebuild(headerJson.replace("\"backupVersion\":2", "\"backupVersion\":99")),
                "correct horse battery staple"
            )
        }
        assertThrows<IllegalArgumentException> {
            KardsBackupV2Codec.decodeInMemory(
                rebuild(headerJson.replace("PBKDF2-HMAC-SHA256", "MD5")),
                "correct horse battery staple"
            )
        }
        assertThrows<IllegalArgumentException> {
            KardsBackupV2Codec.decodeInMemory(
                rebuild(headerJson.replace("AES-256-GCM", "AES-128-ECB")),
                "correct horse battery staple"
            )
        }
    }
}
