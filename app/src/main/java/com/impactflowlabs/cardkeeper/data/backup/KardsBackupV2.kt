package com.impactflowlabs.cardkeeper.data.backup

import com.impactflowlabs.cardkeeper.data.model.BackupPreferences
import com.impactflowlabs.cardkeeper.data.model.DocumentRecord
import com.impactflowlabs.cardkeeper.pack.PackValidationException
import com.impactflowlabs.cardkeeper.pack.RegionPackParser
import com.impactflowlabs.cardkeeper.util.KardsJson
import com.impactflowlabs.cardkeeper.util.PasswordKdf
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.JsonObject
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.nio.ByteBuffer
import java.util.Base64
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/** Hard upper bounds preventing memory exhaustion from tampered or oversized backup archives. */
internal object BackupLimits {
    const val MAX_ARCHIVE_BYTES: Int = 100 * 1024 * 1024
    const val MAX_HEADER_BYTES: Int = 64 * 1024
    const val MAX_ENTRY_BYTES: Int = 25 * 1024 * 1024
    const val MAX_TOTAL_UNCOMPRESSED_BYTES: Int = 200 * 1024 * 1024
    const val MAX_IMAGE_COUNT: Int = 500
}

/** Reads an input stream fully while rejecting payloads larger than [maxBytes]. */
internal fun readLimitedBytes(
    input: InputStream,
    maxBytes: Int,
    tooLarge: BackupUserFailure = BackupUserFailure.ARCHIVE_TOO_LARGE
): ByteArray {
    val out = ByteArrayOutputStream()
    val buffer = ByteArray(8 * 1024)
    var total = 0
    while (true) {
        val read = input.read(buffer)
        if (read < 0) break
        total += read
        if (total > maxBytes) {
            out.reset()
            throw BackupUserException(tooLarge)
        }
        out.write(buffer, 0, read)
    }
    return out.toByteArray()
}

/** Reads one ZIP entry while rejecting entries larger than [maxBytes]. */
internal fun ZipInputStream.readEntryBytesLimited(
    maxBytes: Int,
    tooLarge: BackupUserFailure = BackupUserFailure.METADATA_TOO_LARGE
): ByteArray {
    val out = ByteArrayOutputStream()
    val buffer = ByteArray(8 * 1024)
    var total = 0
    while (true) {
        val read = read(buffer)
        if (read < 0) break
        total += read
        if (total > maxBytes) {
            out.reset()
            throw BackupUserException(tooLarge)
        }
        out.write(buffer, 0, read)
    }
    return out.toByteArray()
}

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
    val regions: Map<String, List<DocumentRecord>>,
    val userPreferences: BackupPreferences? = null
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

    /**
     * Filters incoming records for [selectedPackIds], drops reserved `legacy:` mirror IDs,
     * rejects records whose `packId`/`qualifiedTypeId` disagree with the archive partition,
     * and deduplicates IDs already present locally or repeated within the archive.
     */
    fun filterRecordsForImport(
        payload: BackupV2Payload,
        selectedPackIds: Set<String>,
        existingRecordIds: Set<String>
    ): List<DocumentRecord> {
        val seenIds = existingRecordIds.toMutableSet()
        val result = mutableListOf<DocumentRecord>()
        payload.regions.forEach { (regionPackId, records) ->
            if (regionPackId !in selectedPackIds) return@forEach
            records.forEach { record ->
                if (record.id.startsWith("legacy:")) return@forEach
                validateRecordForRegion(record, regionPackId)
                if (seenIds.add(record.id)) {
                    result.add(record)
                }
            }
        }
        return result
    }

    private fun validateRecordForRegion(record: DocumentRecord, regionPackId: String) {
        require(regionPackId.isNotBlank() && !regionPackId.contains(':')) {
            "Archive region packId is invalid."
        }
        require(record.id.isNotBlank()) { "Imported record id must not be blank." }
        require(record.packId == regionPackId) {
            "Imported record packId does not match its archive region."
        }
        require(isValidRecordTypeForPack(record)) {
            "Imported record qualifiedTypeId does not match its packId."
        }
        validateImportedRecordPayloads(record)
    }
}

/**
 * Returns true when [record]'s qualified type belongs to its region pack.
 * Legacy-style custom cards keep the synthetic `custom:card` type under `global`.
 */
internal fun isValidRecordTypeForPack(record: DocumentRecord): Boolean {
    if (record.qualifiedTypeId == "custom:card") return record.packId == "global"
    val parts = record.qualifiedTypeId.split(':')
    return parts.size == 2 && parts[0] == record.packId && parts[1].isNotBlank()
}

/**
 * Validates untrusted JSON payloads on an imported [DocumentRecord] before persistence.
 * Rejects malformed or non-object `fieldsJson`, invalid `schemaSnapshotJson` (including bad
 * regex/pipeline definitions or mismatched `qualifiedTypeId`), and category mismatches.
 */
internal fun validateImportedRecordPayloads(record: DocumentRecord) {
    val fieldsElement = try {
        KardsJson.parseToJsonElement(record.fieldsJson)
    } catch (e: SerializationException) {
        throw BackupUserException(BackupUserFailure.INVALID_DOCUMENT_FIELDS, e)
    } catch (e: IllegalArgumentException) {
        throw BackupUserException(BackupUserFailure.INVALID_DOCUMENT_FIELDS, e)
    }
    if (fieldsElement !is JsonObject) {
        throw BackupUserException(BackupUserFailure.INVALID_DOCUMENT_FIELDS)
    }

    val snapshot = record.schemaSnapshotJson
    if (!snapshot.isNullOrBlank()) {
        val definition = try {
            RegionPackParser.parseSchemaSnapshot(
                packId = record.packId,
                qualifiedTypeId = record.qualifiedTypeId,
                rawJson = snapshot
            )
        } catch (e: PackValidationException) {
            throw BackupUserException(BackupUserFailure.INVALID_SCHEMA_SNAPSHOT, e)
        }
        require(definition.category == record.category) {
            "Backup contains a document schema snapshot with a mismatched category."
        }
    }
}

/**
 * Zero-leakage, in-memory `.kards` v2 encoder/decoder using AES-256-GCM + PBKDF2-HMAC-SHA256.
 */
object KardsBackupV2Codec {
    private val MAGIC = "KARDSV2\n".encodeToByteArray()
    private val json = KardsJson

    fun isV2(bytes: ByteArray): Boolean {
        if (bytes.size < MAGIC.size + 4) return false
        return MAGIC.indices.all { bytes[it] == MAGIC[it] }
    }

    fun encode(
        records: List<DocumentRecord>,
        selectedPackIds: Set<String>,
        passphrase: String,
        images: Map<String, ByteArray> = emptyMap(),
        userPreferences: BackupPreferences? = null,
        createdAtEpochMs: Long = System.currentTimeMillis(),
        iterations: Int = BackupEnvelopeHeader.DEFAULT_PBKDF2_ITERATIONS
    ): ByteArray {
        if (passphrase.isBlank()) {
            throw BackupUserException(BackupUserFailure.EMPTY_PASSPHRASE)
        }
        PasswordKdf.validateIterations(iterations)

        val partitioned = records
            .filter { it.packId in selectedPackIds }
            .groupBy { it.packId }
        val payload = BackupV2Payload(
            createdAtEpochMs = createdAtEpochMs,
            regions = partitioned,
            userPreferences = userPreferences
        )

        val zipBytes = ByteArrayOutputStream().use { baos ->
            ZipOutputStream(baos).use { zip ->
                zip.putNextEntry(ZipEntry("data.json"))
                val payloadBytes = json.encodeToString(payload).encodeToByteArray()
                try {
                    zip.write(payloadBytes)
                } finally {
                    payloadBytes.fill(0)
                    zip.closeEntry()
                }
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
        val keyBytes = PasswordKdf.deriveAesKeyBytes(passphrase, salt, iterations)
        val ciphertext = try {
            val cipher = Cipher.getInstance(PasswordKdf.CIPHER_TRANSFORMATION)
            cipher.init(
                Cipher.ENCRYPT_MODE,
                SecretKeySpec(keyBytes, "AES"),
                GCMParameterSpec(PasswordKdf.GCM_TAG_LENGTH_BITS, iv)
            )
            cipher.doFinal(zipBytes)
        } finally {
            keyBytes.fill(0)
            zipBytes.fill(0)
        }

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
        if (!isV2(bytes)) throw BackupUserException(BackupUserFailure.NOT_V2_ARCHIVE)
        if (passphrase.isEmpty()) throw BackupUserException(BackupUserFailure.EMPTY_PASSPHRASE)
        if (bytes.size > BackupLimits.MAX_ARCHIVE_BYTES) {
            throw BackupUserException(BackupUserFailure.ARCHIVE_TOO_LARGE)
        }
        val headerLen = ByteBuffer.wrap(bytes, MAGIC.size, 4).int
        val headerStart = MAGIC.size + 4
        require(headerLen in 1..BackupLimits.MAX_HEADER_BYTES) { "Corrupt .kards v2 header length" }
        val headerEnd = headerStart + headerLen
        require(headerEnd <= bytes.size) { "Corrupt .kards v2 header length" }

        val header = json.decodeFromString<BackupEnvelopeHeader>(
            bytes.copyOfRange(headerStart, headerEnd).decodeToString()
        )
        validateHeader(header)
        val salt = Base64.getDecoder().decode(header.saltBase64)
        val iv = Base64.getDecoder().decode(header.ivBase64)
        PasswordKdf.validateSaltAndIv(salt, iv)
        require(bytes.size - headerEnd >= PasswordKdf.GCM_TAG_LENGTH_BITS / 8) {
            "Corrupt .kards v2 archive payload."
        }
        val ciphertext = bytes.copyOfRange(headerEnd, bytes.size)

        val keyBytes = PasswordKdf.deriveAesKeyBytes(passphrase, salt, header.iterations)
        val plainZip = try {
            val cipher = Cipher.getInstance(PasswordKdf.CIPHER_TRANSFORMATION)
            cipher.init(
                Cipher.DECRYPT_MODE,
                SecretKeySpec(keyBytes, "AES"),
                GCMParameterSpec(PasswordKdf.GCM_TAG_LENGTH_BITS, iv)
            )
            cipher.doFinal(ciphertext)
        } finally {
            keyBytes.fill(0)
            ciphertext.fill(0)
            salt.fill(0)
            iv.fill(0)
        }

        return try {
            decodeV2ZipPayload(plainZip)
        } finally {
            plainZip.fill(0)
        }
    }

    /**
     * Parses the decrypted v2 ZIP payload with strict limits, duplicate-image rejection,
     * and zeroization of transient plaintext buffers.
     */
    internal fun decodeV2ZipPayload(
        plainZip: ByteArray,
        maxEntryBytes: Int = BackupLimits.MAX_ENTRY_BYTES,
        maxTotalBytes: Int = BackupLimits.MAX_TOTAL_UNCOMPRESSED_BYTES,
        maxImageCount: Int = BackupLimits.MAX_IMAGE_COUNT
    ): DecryptedBackupV2 {
        var payload: BackupV2Payload? = null
        var seenDataJson = false
        val images = linkedMapOf<String, ByteArray>()
        var totalBytes = 0
        try {
            ZipInputStream(ByteArrayInputStream(plainZip)).use { zip ->
                var entry = zip.nextEntry
                while (entry != null) {
                    if (entry.isDirectory) {
                        zip.closeEntry()
                        entry = zip.nextEntry
                        continue
                    }
                    val entryName = entry.name
                    val isData = entryName == "data.json"
                    val isImage = entryName.startsWith("images/")
                    if (!isData && !isImage) {
                        zip.closeEntry()
                        entry = zip.nextEntry
                        continue
                    }
                    val remainingTotal = maxTotalBytes - totalBytes
                    require(remainingTotal > 0) {
                        "Backup archive exceeds the maximum total uncompressed size."
                    }
                    val allowed = minOf(maxEntryBytes, remainingTotal)
                    val entryBytes = zip.readEntryBytesLimited(
                        maxBytes = allowed,
                        tooLarge = if (isData) {
                            BackupUserFailure.METADATA_TOO_LARGE
                        } else {
                            BackupUserFailure.IMAGE_ENTRY_TOO_LARGE
                        }
                    )
                    totalBytes += entryBytes.size
                    if (isData) {
                        if (seenDataJson) {
                            entryBytes.fill(0)
                            throw IllegalArgumentException("Duplicate data.json entry in backup archive.")
                        }
                        seenDataJson = true
                        try {
                            payload = json.decodeFromString<BackupV2Payload>(entryBytes.decodeToString())
                        } finally {
                            entryBytes.fill(0)
                        }
                    } else {
                        val imageName = entryName.removePrefix("images/")
                        require(
                            imageName.isNotBlank() &&
                                imageName != "." &&
                                imageName != ".." &&
                                !imageName.contains('/') &&
                                !imageName.contains('\\') &&
                                !imageName.contains("..")
                        ) { "Invalid image entry name in backup archive." }
                        require(images.size < maxImageCount) {
                            "Backup archive contains too many image entries."
                        }
                        require(imageName !in images) {
                            "Duplicate image entry name in backup archive."
                        }
                        images[imageName] = entryBytes
                    }
                    zip.closeEntry()
                    entry = zip.nextEntry
                }
            }
        } catch (e: Throwable) {
            images.values.forEach { it.fill(0) }
            throw e
        }
        if (payload == null) {
            images.values.forEach { it.fill(0) }
            throw BackupUserException(BackupUserFailure.MISSING_DATA_JSON)
        }
        return DecryptedBackupV2(payload = payload!!, images = images)
    }

    private fun validateHeader(header: BackupEnvelopeHeader) {
        require(header.backupVersion == 2) { "Unsupported .kards backup version: ${header.backupVersion}" }
        require(header.kdf == PasswordKdf.ALGORITHM_ID) { "Unsupported backup KDF algorithm." }
        require(header.cipher == PasswordKdf.CIPHER_ID) { "Unsupported backup cipher algorithm." }
        PasswordKdf.validateIterations(header.iterations)
    }
}
