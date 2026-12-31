package com.impactflowlabs.cardkeeper.data.backup

import com.google.common.truth.Truth.assertThat
import com.impactflowlabs.cardkeeper.data.model.BackupPreferences
import com.impactflowlabs.cardkeeper.data.model.DocumentRecord
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.zip.CRC32
import javax.crypto.AEADBadTagException

/**
 * Builds a minimal STORED-entry ZIP stream without a central directory. `ZipOutputStream`
 * refuses duplicate entry names itself, so this helper is needed to exercise parser hardening
 * against duplicate `data.json` / image entries.
 */
internal fun buildRawStoredZip(entries: List<Pair<String, ByteArray>>): ByteArray {
    val out = ByteArrayOutputStream()
    var offset = 0
    fun writeInt(value: Int) {
        out.write(ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(value).array())
    }
    fun writeShort(value: Int) {
        out.write(ByteBuffer.allocate(2).order(ByteOrder.LITTLE_ENDIAN).putShort(value.toShort()).array())
    }
    val central = ByteArrayOutputStream()
    fun writeCentralInt(value: Int) {
        central.write(ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(value).array())
    }
    fun writeCentralShort(value: Int) {
        central.write(ByteBuffer.allocate(2).order(ByteOrder.LITTLE_ENDIAN).putShort(value.toShort()).array())
    }
    val records = mutableListOf<Triple<ByteArray, ByteArray, Int>>()
    entries.forEach { (name, data) ->
        val nameBytes = name.toByteArray(Charsets.UTF_8)
        val crc = CRC32().apply { update(data) }.value.toInt()
        val localHeaderOffset = offset
        writeInt(0x04034b50)
        writeShort(20)
        writeShort(0)
        writeShort(0)
        writeShort(0)
        writeShort(0)
        writeInt(crc)
        writeInt(data.size)
        writeInt(data.size)
        writeShort(nameBytes.size)
        writeShort(0)
        out.write(nameBytes)
        out.write(data)
        offset = out.size()
        records.add(Triple(nameBytes, data, localHeaderOffset))
    }
    val centralOffset = out.size()
    records.forEach { (nameBytes, data, localHeaderOffset) ->
        val crc = CRC32().apply { update(data) }.value.toInt()
        writeCentralInt(0x02014b50)
        writeCentralShort(20)
        writeCentralShort(20)
        writeCentralShort(0)
        writeCentralShort(0)
        writeCentralShort(0)
        writeCentralShort(0)
        writeCentralInt(crc)
        writeCentralInt(data.size)
        writeCentralInt(data.size)
        writeCentralShort(nameBytes.size)
        writeCentralShort(0)
        writeCentralShort(0)
        writeCentralShort(0)
        writeCentralShort(0)
        writeCentralInt(0)
        writeCentralInt(localHeaderOffset)
        central.write(nameBytes)
    }
    val centralBytes = central.toByteArray()
    out.write(centralBytes)
    writeInt(0x06054b50)
    writeShort(0)
    writeShort(0)
    writeShort(records.size)
    writeShort(records.size)
    writeInt(centralBytes.size)
    writeInt(centralOffset)
    writeShort(0)
    return out.toByteArray()
}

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
    fun `v2 round-trip keeps user preferences`() {
        val prefs = BackupPreferences(
            themeMode = "DARK",
            dateFormat = "SYSTEM",
            notificationsEnabled = false,
            reminder1Days = 10,
            autoLockTimeout = 5
        )
        val archive = KardsBackupV2Codec.encode(
            records = listOf(globalCard),
            selectedPackIds = setOf("global"),
            passphrase = "correct horse battery staple",
            userPreferences = prefs,
            iterations = 1_000
        )

        val decoded = KardsBackupV2Codec.decodeInMemory(archive, "correct horse battery staple")
        assertThat(decoded.payload.userPreferences).isEqualTo(prefs)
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
    fun `RegionImportPlanner drops legacy IDs and rejects mismatched pack or type records`() {
        val payload = BackupV2Payload(
            createdAtEpochMs = 1L,
            regions = mapOf(
                "in" to listOf(
                    indiaAadhaar.copy(id = "legacy:identity:7"),
                    indiaAadhaar.copy(id = "uuid-in-2")
                )
            )
        )

        val imported = RegionImportPlanner.filterRecordsForImport(
            payload = payload,
            selectedPackIds = setOf("in"),
            existingRecordIds = emptySet()
        )
        assertThat(imported.map { it.id }).containsExactly("uuid-in-2")

        assertThrows<IllegalArgumentException> {
            RegionImportPlanner.filterRecordsForImport(
                payload = BackupV2Payload(
                    createdAtEpochMs = 1L,
                    regions = mapOf(
                        "in" to listOf(indiaAadhaar.copy(id = "uuid-bad-pack", packId = "us"))
                    )
                ),
                selectedPackIds = setOf("in"),
                existingRecordIds = emptySet()
            )
        }
        assertThrows<IllegalArgumentException> {
            RegionImportPlanner.filterRecordsForImport(
                payload = BackupV2Payload(
                    createdAtEpochMs = 1L,
                    regions = mapOf(
                        "in" to listOf(indiaAadhaar.copy(id = "uuid-bad-type", qualifiedTypeId = "in"))
                    )
                ),
                selectedPackIds = setOf("in"),
                existingRecordIds = emptySet()
            )
        }
    }

    @Test
    fun `RegionImportPlanner accepts migrated custom card records under the global pack`() {
        val customCard = DocumentRecord(
            id = "migrated:customcard:10",
            qualifiedTypeId = "custom:card",
            packId = "global",
            category = "identity",
            displayTitle = "Custom Card",
            fieldsJson = """{"title":"Custom Card"}""",
            createdAt = 1L,
            updatedAt = 1L
        )
        val payload = BackupV2Payload(
            createdAtEpochMs = 1L,
            regions = mapOf("global" to listOf(customCard))
        )

        val imported = RegionImportPlanner.filterRecordsForImport(
            payload = payload,
            selectedPackIds = setOf("global"),
            existingRecordIds = emptySet()
        )

        assertThat(imported.map { it.id }).containsExactly("migrated:customcard:10")
        assertThrows<IllegalArgumentException> {
            RegionImportPlanner.filterRecordsForImport(
                payload = payload.copy(regions = mapOf("in" to listOf(customCard.copy(packId = "in")))),
                selectedPackIds = setOf("in"),
                existingRecordIds = emptySet()
            )
        }
    }

    @Test
    fun `decodeV2ZipPayload rejects duplicate archive entries, oversized entries, and excess image counts`() {
        val payloadJson = Json.encodeToString(
            BackupV2Payload(
                createdAtEpochMs = 1L,
                regions = mapOf("global" to listOf(globalCard))
            )
        ).encodeToByteArray()
        val valid = buildRawStoredZip(
            listOf(
                "data.json" to payloadJson,
                "images/front.jpg" to ByteArray(64) { 1 }
            )
        )
        val decoded = KardsBackupV2Codec.decodeV2ZipPayload(valid)
        assertThat(decoded.images.keys).containsExactly("front.jpg")
        assertThat(decoded.payload.regions.keys).containsExactly("global")

        val oversized = assertThrows<BackupUserException> {
            KardsBackupV2Codec.decodeV2ZipPayload(
                buildRawStoredZip(
                    listOf(
                        "data.json" to payloadJson,
                        "images/front.jpg" to ByteArray(4)
                    )
                ),
                maxEntryBytes = 8
            )
        }
        assertThat(oversized.failure).isEqualTo(BackupUserFailure.METADATA_TOO_LARGE)
        val overBudgetImage = assertThrows<BackupUserException> {
            KardsBackupV2Codec.decodeV2ZipPayload(
                buildRawStoredZip(
                    listOf(
                        "data.json" to payloadJson,
                        "images/front.jpg" to ByteArray(64)
                    )
                ),
                maxTotalBytes = payloadJson.size + 32
            )
        }
        assertThat(overBudgetImage.failure).isEqualTo(BackupUserFailure.IMAGE_ENTRY_TOO_LARGE)
        assertThrows<IllegalArgumentException> {
            KardsBackupV2Codec.decodeV2ZipPayload(
                buildRawStoredZip(
                    listOf(
                        "data.json" to payloadJson,
                        "images/front.jpg" to ByteArray(4),
                        "images/front.jpg" to ByteArray(5)
                    )
                )
            )
        }
        assertThrows<IllegalArgumentException> {
            KardsBackupV2Codec.decodeV2ZipPayload(
                buildRawStoredZip(
                    listOf(
                        "data.json" to payloadJson,
                        "images/../evil.jpg" to ByteArray(4)
                    )
                )
            )
        }
        assertThrows<IllegalArgumentException> {
            KardsBackupV2Codec.decodeV2ZipPayload(
                buildRawStoredZip(
                    listOf(
                        "data.json" to payloadJson,
                        "data.json" to payloadJson
                    )
                )
            )
        }
        assertThrows<IllegalArgumentException> {
            KardsBackupV2Codec.decodeV2ZipPayload(
                buildRawStoredZip(
                    listOf(
                        "data.json" to payloadJson,
                        "images/front.jpg" to ByteArray(4)
                    )
                ),
                maxImageCount = 0
            )
        }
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

    @Test
    fun `backup round trip preserves the pinned flag`() {
        val archive = KardsBackupV2Codec.encode(
            records = listOf(globalCard.copy(isPinned = true), usLicense),
            selectedPackIds = setOf("global", "us"),
            passphrase = "correct horse battery staple",
            iterations = 1_000
        )

        val decoded = KardsBackupV2Codec.decodeInMemory(archive, "correct horse battery staple")

        assertThat(decoded.payload.regions["global"]?.single()?.isPinned).isTrue()
        assertThat(decoded.payload.regions["us"]?.single()?.isPinned).isFalse()
    }
}
