package com.impactflowlabs.cardkeeper.data.backup

import com.impactflowlabs.cardkeeper.data.model.DocumentRecord
import com.impactflowlabs.cardkeeper.util.PasswordKdf
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.util.Base64
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec

/** Outer unencrypted `.kards` v2 header. Must NEVER contain region IDs, counts, or PII. */
@Serializable
data class BackupEnvelopeHeader(
    val backupVersion: Int = 2,
    val kdf: String = PasswordKdf.ALGORITHM_ID,
    val iterations: Int = DEFAULT_PBKDF2_ITERATIONS,
    val saltBase64: String,
    val ivBase64: String,
    val cipher: String = PasswordKdf.CIPHER_ID
) {
    companion object {
        const val DEFAULT_PBKDF2_ITERATIONS: Int = PasswordKdf.DEFAULT_ITERATIONS
    }
}

/** Encrypted inner payload partitioned by `packId` (region). */
@Serializable
data class BackupV2Payload(
    val createdAtEpochMs: Long,
    val regions: Map<String, List<DocumentRecord>>
)

/** In-memory decrypted `.kards` v2 archive (zero plaintext files written to disk). */
data class DecryptedBackupV2(
    val payload: BackupV2Payload,
    val images: Map<String, ByteArray> = emptyMap()
)

enum class RegionImportStatus {
    ENABLED,
    DISABLED,
    NOT_INSTALLED
}

data class RegionImportEntry(
    val packId: String,
    val displayName: String,
    val documentCount: Int,
    val status: RegionImportStatus,
    val blockedMessage: String? = null
)

data class SelectiveImportSelection(
    val selectedPackIds: Set<String>,
    val skippedPackCount: Int
)

/**
 * Region-gated import planner enforcing activation boundaries and UUID deduplication.
 */
object RegionImportPlanner {
    fun inspect(
        payload: BackupV2Payload,
        enabledPackIds: Set<String>,
        installedPackIds: Set<String>,
        packDisplayNames: Map<String, String> = emptyMap()
    ): List<RegionImportEntry> {
        val allowedEnabled = enabledPackIds + "global"
        val allowedInstalled = installedPackIds + "global"

        return payload.regions.entries.sortedBy { it.key }.map { (packId, records) ->
            val label = packDisplayNames[packId] ?: packId.uppercase()
            when {
                packId !in allowedInstalled -> RegionImportEntry(
                    packId = packId,
                    displayName = label,
                    documentCount = records.size,
                    status = RegionImportStatus.NOT_INSTALLED,
                    blockedMessage = "Pack not installed."
                )
                packId !in allowedEnabled -> RegionImportEntry(
                    packId = packId,
                    displayName = label,
                    documentCount = records.size,
                    status = RegionImportStatus.DISABLED,
                    blockedMessage = "$label region is disabled. Enable $label in Region Settings to import."
                )
                else -> RegionImportEntry(
                    packId = packId,
                    displayName = label,
                    documentCount = records.size,
                    status = RegionImportStatus.ENABLED
                )
            }
        }
    }

    fun selectAllEnabled(entries: List<RegionImportEntry>): SelectiveImportSelection {
        val selected = entries.filter { it.status == RegionImportStatus.ENABLED }.map { it.packId }.toSet()
        return SelectiveImportSelection(
            selectedPackIds = selected,
            skippedPackCount = entries.size - selected.size
        )
    }

    /** Filters incoming records for [selectedPackIds] and removes UUIDs already present locally. */
    fun filterRecordsForImport(
        payload: BackupV2Payload,
        selectedPackIds: Set<String>,
        existingRecordIds: Set<String>
    ): List<DocumentRecord> {
        return payload.regions
            .filterKeys { it in selectedPackIds }
            .values
            .flatten()
            .filter { it.id !in existingRecordIds }
    }
}

/**
 * Zero-leakage, in-memory `.kards` v2 encoder/decoder using AES-256-GCM + PBKDF2-HMAC-SHA256.
 */
object KardsBackupV2Codec {
    private val MAGIC = "KARDSV2\n".encodeToByteArray()
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    fun isV2(bytes: ByteArray): Boolean {
        if (bytes.size < MAGIC.size + 4) return false
        return MAGIC.indices.all { bytes[it] == MAGIC[it] }
    }

    fun encode(
        records: List<DocumentRecord>,
        selectedPackIds: Set<String>,
        passphrase: String,
        images: Map<String, ByteArray> = emptyMap(),
        createdAtEpochMs: Long = System.currentTimeMillis(),
        iterations: Int = BackupEnvelopeHeader.DEFAULT_PBKDF2_ITERATIONS
    ): ByteArray {
        require(passphrase.isNotBlank()) { "Backup passphrase must not be empty" }
        PasswordKdf.validateIterations(iterations)

        val partitioned = records
            .filter { it.packId in selectedPackIds }
            .groupBy { it.packId }
        val payload = BackupV2Payload(createdAtEpochMs = createdAtEpochMs, regions = partitioned)

        val zipBytes = ByteArrayOutputStream().use { baos ->
            ZipOutputStream(baos).use { zip ->
                zip.putNextEntry(ZipEntry("data.json"))
                zip.write(json.encodeToString(payload).encodeToByteArray())
                zip.closeEntry()
                images.forEach { (name, data) ->
                    zip.putNextEntry(ZipEntry("images/$name"))
                    zip.write(data)
                    zip.closeEntry()
                }
            }
            baos.toByteArray()
        }

        val salt = PasswordKdf.generateSalt()
        val iv = PasswordKdf.generateIv()
        val key = PasswordKdf.deriveAesKey(passphrase, salt, iterations)
        val cipher = Cipher.getInstance(PasswordKdf.CIPHER_TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(PasswordKdf.GCM_TAG_LENGTH_BITS, iv))
        val ciphertext = cipher.doFinal(zipBytes)

        val header = BackupEnvelopeHeader(
            iterations = iterations,
            saltBase64 = Base64.getEncoder().encodeToString(salt),
            ivBase64 = Base64.getEncoder().encodeToString(iv)
        )
        val headerBytes = json.encodeToString(header).encodeToByteArray()

        return ByteArrayOutputStream().use { out ->
            out.write(MAGIC)
            out.write(ByteBuffer.allocate(4).putInt(headerBytes.size).array())
            out.write(headerBytes)
            out.write(ciphertext)
            out.toByteArray()
        }
    }

    fun decodeInMemory(bytes: ByteArray, passphrase: String): DecryptedBackupV2 {
        require(isV2(bytes)) { "Input is not a valid .kards v2 archive" }
        require(passphrase.isNotEmpty()) { "Backup passphrase must not be empty" }
        val headerLen = ByteBuffer.wrap(bytes, MAGIC.size, 4).int
        val headerStart = MAGIC.size + 4
        val headerEnd = headerStart + headerLen
        require(headerLen > 0 && headerEnd <= bytes.size) { "Corrupt .kards v2 header length" }

        val header = json.decodeFromString<BackupEnvelopeHeader>(
            bytes.copyOfRange(headerStart, headerEnd).decodeToString()
        )
        validateHeader(header)
        val salt = Base64.getDecoder().decode(header.saltBase64)
        val iv = Base64.getDecoder().decode(header.ivBase64)
        PasswordKdf.validateSaltAndIv(salt, iv)
        val ciphertext = bytes.copyOfRange(headerEnd, bytes.size)

        val key = PasswordKdf.deriveAesKey(passphrase, salt, header.iterations)
        val cipher = Cipher.getInstance(PasswordKdf.CIPHER_TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(PasswordKdf.GCM_TAG_LENGTH_BITS, iv))
        val plainZip = cipher.doFinal(ciphertext)

        var payload: BackupV2Payload? = null
        val images = linkedMapOf<String, ByteArray>()
        ZipInputStream(ByteArrayInputStream(plainZip)).use { zip ->
            var entry = zip.nextEntry
            while (entry != null) {
                val entryBytes = zip.readBytes()
                when {
                    entry.name == "data.json" -> {
                        payload = json.decodeFromString<BackupV2Payload>(entryBytes.decodeToString())
                    }
                    entry.name.startsWith("images/") && !entry.isDirectory -> {
                        images[entry.name.removePrefix("images/")] = entryBytes
                    }
                }
                zip.closeEntry()
                entry = zip.nextEntry
            }
        }
        return DecryptedBackupV2(
            payload = payload ?: throw IllegalArgumentException("Missing data.json in .kards v2 archive"),
            images = images
        )
    }

    private fun validateHeader(header: BackupEnvelopeHeader) {
        require(header.backupVersion == 2) { "Unsupported .kards backup version: ${header.backupVersion}" }
        require(header.kdf == PasswordKdf.ALGORITHM_ID) { "Unsupported backup KDF algorithm." }
        require(header.cipher == PasswordKdf.CIPHER_ID) { "Unsupported backup cipher algorithm." }
        PasswordKdf.validateIterations(header.iterations)
    }
}
