package com.impactflowlabs.cardkeeper.data.backup

import com.impactflowlabs.cardkeeper.data.model.BackupData
import kotlinx.serialization.json.Json
import java.io.ByteArrayInputStream
import java.util.zip.ZipInputStream

/** Result of parsing a decrypted v1 ZIP payload with strict size limits. */
internal data class DecodedBackupV1(
    val data: BackupData,
    val images: Map<String, ByteArray>
)

/**
 * Parses a v1 backup ZIP with per-entry, total-uncompressed, and image-count limits.
 * Rejects duplicate `data.json`/image entries and unsafe image paths, zeroing all
 * transient buffers before throwing.
 */
internal fun decodeV1ZipPayload(
    plainZip: ByteArray,
    json: Json = Json { ignoreUnknownKeys = true },
    maxEntryBytes: Int = BackupLimits.MAX_ENTRY_BYTES,
    maxTotalBytes: Int = BackupLimits.MAX_TOTAL_UNCOMPRESSED_BYTES,
    maxImageCount: Int = BackupLimits.MAX_IMAGE_COUNT
): DecodedBackupV1 {
    var data: BackupData? = null
    var seenDataJson = false
    val images = linkedMapOf<String, ByteArray>()
    var totalBytes = 0
    try {
        ZipInputStream(ByteArrayInputStream(plainZip)).use { zipIn ->
            var entry = zipIn.nextEntry
            while (entry != null) {
                if (!entry.isDirectory) {
                    val entryName = entry.name
                    val isData = entryName == "data.json"
                    val isImage = entryName.startsWith("images/")
                    if (isData || isImage) {
                        val remainingTotal = maxTotalBytes - totalBytes
                        require(remainingTotal > 0) {
                            "Backup archive exceeds the maximum total uncompressed size."
                        }
                        val entryBytes = zipIn.readEntryBytesLimited(
                            maxBytes = minOf(maxEntryBytes, remainingTotal),
                            tooLarge = if (isData) {
                                BackupUserFailure.METADATA_TOO_LARGE
                            } else {
                                BackupUserFailure.IMAGE_ENTRY_TOO_LARGE
                            }
                        )
                        totalBytes += entryBytes.size
                        if (isData) {
                            try {
                                if (seenDataJson) {
                                    throw IllegalArgumentException("Duplicate data.json entry in backup archive.")
                                }
                                seenDataJson = true
                                data = json.decodeFromString<BackupData>(
                                    entryBytes.toString(Charsets.UTF_8)
                                )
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
                    }
                }
                zipIn.closeEntry()
                entry = zipIn.nextEntry
            }
        }
    } catch (e: Throwable) {
        images.values.forEach { it.fill(0) }
        throw e
    }
    val parsed = data ?: run {
        images.values.forEach { it.fill(0) }
        throw BackupUserException(BackupUserFailure.MISSING_DATA_JSON)
    }
    return DecodedBackupV1(parsed, images)
}
