package com.impactflowlabs.cardkeeper.data.backup

import android.content.Context
import android.net.Uri
import com.impactflowlabs.cardkeeper.data.model.BackupData
import com.impactflowlabs.cardkeeper.data.model.BackupPreferences
import com.impactflowlabs.cardkeeper.data.model.DocumentRecord
import com.impactflowlabs.cardkeeper.data.model.OrganizationAssignment
import com.impactflowlabs.cardkeeper.di.AppContainer
import com.impactflowlabs.cardkeeper.pack.RegionPackParser
import com.impactflowlabs.cardkeeper.pack.SharedPrefsRegionPackPreferences
import com.impactflowlabs.cardkeeper.util.PasswordKdf
import com.impactflowlabs.cardkeeper.util.allImageRefs
import com.impactflowlabs.cardkeeper.util.appCardImagesDirectory
import com.impactflowlabs.cardkeeper.util.encryptStream
import com.impactflowlabs.cardkeeper.util.findRestoredCardImageFile
import com.impactflowlabs.cardkeeper.util.isFileInsideImageDirectory
import com.impactflowlabs.cardkeeper.worker.ExpiryIndexEntry
import com.impactflowlabs.cardkeeper.worker.ExpiryIndexStore
import com.impactflowlabs.cardkeeper.worker.buildZeroPiiExpiryEntry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.nio.ByteBuffer
import java.util.UUID
import java.util.zip.Deflater
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

internal const val LEGACY_BACKUP_V1_ITERATIONS: Int = 65_536
internal val BACKUP_V1_HARDENED_MAGIC: ByteArray = "KARDSB1\n".encodeToByteArray()

/** Bundled Region Pack IDs used as a safe fallback when assets cannot be read. */
internal val DEFAULT_KNOWN_PACK_IDS: Set<String> = setOf("global", "in", "us")

/**
 * Encrypts a backup ZIP payload using the self-identifying hardened v1 envelope:
 * `[8B magic "KARDSB1\n"][4B BE iterations][16B salt][12B IV][AES-256-GCM ciphertext]`.
 */
internal fun encryptBackupArchiveBytes(
    plainZip: ByteArray,
    password: String,
    iterations: Int = PasswordKdf.DEFAULT_ITERATIONS
): ByteArray {
    PasswordKdf.validateIterations(iterations)
    val salt = PasswordKdf.generateSalt()
    val iv = PasswordKdf.generateIv()
    val keyBytes = PasswordKdf.deriveAesKeyBytes(password, salt, iterations)

    val ciphertext = try {
        val cipher = Cipher.getInstance(PasswordKdf.CIPHER_TRANSFORMATION)
        cipher.init(
            Cipher.ENCRYPT_MODE,
            SecretKeySpec(keyBytes, "AES"),
            GCMParameterSpec(PasswordKdf.GCM_TAG_LENGTH_BITS, iv)
        )
        cipher.doFinal(plainZip)
    } finally {
        keyBytes.fill(0)
    }

    return try {
        ByteArrayOutputStream().use { out ->
            out.write(BACKUP_V1_HARDENED_MAGIC)
            out.write(ByteBuffer.allocate(4).putInt(iterations).array())
            out.write(salt)
            out.write(iv)
            out.write(ciphertext)
            out.toByteArray()
        }
    } finally {
        salt.fill(0)
        iv.fill(0)
        ciphertext.fill(0)
    }
}

/**
 * Decrypts and fully authenticates (GCM tag checked via `doFinal`) either:
 * - Hardened v1 archives (`KARDSB1\n` prefix with explicit PBKDF2 iteration count), OR
 * - Legacy v1 archives (`[16B salt][12B IV][ciphertext]` with 65,536 PBKDF2 iterations).
 */
internal fun decryptBackupArchiveBytes(rawBytes: ByteArray, password: String): ByteArray {
    val isHardened = rawBytes.size >= BACKUP_V1_HARDENED_MAGIC.size + 4 &&
        BACKUP_V1_HARDENED_MAGIC.indices.all { rawBytes[it] == BACKUP_V1_HARDENED_MAGIC[it] }

    val (iterations, headerOffset) = if (isHardened) {
        val parsed = ByteBuffer.wrap(rawBytes, BACKUP_V1_HARDENED_MAGIC.size, 4).int
        PasswordKdf.validateIterations(parsed)
        parsed to (BACKUP_V1_HARDENED_MAGIC.size + 4)
    } else {
        LEGACY_BACKUP_V1_ITERATIONS to 0
    }

    val minSize = headerOffset + PasswordKdf.SALT_LENGTH_BYTES + PasswordKdf.IV_LENGTH_BYTES + 16
    require(rawBytes.size >= minSize) { "Invalid backup file (too short)" }

    val saltEnd = headerOffset + PasswordKdf.SALT_LENGTH_BYTES
    val ivEnd = saltEnd + PasswordKdf.IV_LENGTH_BYTES
    val salt = rawBytes.copyOfRange(headerOffset, saltEnd)
    val iv = rawBytes.copyOfRange(saltEnd, ivEnd)
    val ciphertext = rawBytes.copyOfRange(ivEnd, rawBytes.size)

    val keyBytes = PasswordKdf.deriveAesKeyBytes(password, salt, iterations)
    return try {
        val cipher = Cipher.getInstance(PasswordKdf.CIPHER_TRANSFORMATION)
        cipher.init(
            Cipher.DECRYPT_MODE,
            SecretKeySpec(keyBytes, "AES"),
            GCMParameterSpec(PasswordKdf.GCM_TAG_LENGTH_BITS, iv)
        )
        cipher.doFinal(ciphertext)
    } finally {
        keyBytes.fill(0)
        salt.fill(0)
        iv.fill(0)
        ciphertext.fill(0)
    }
}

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
                            label = if (isData) "Backup metadata entry" else "Backup image entry"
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
        throw IllegalArgumentException("Invalid Backup: Missing data.json")
    }
    return DecodedBackupV1(parsed, images)
}

/** Newly staged restored image files and the mapping from archive entry names to files. */
internal data class StagedImageWrites(
    val filesByEntryName: Map<String, File>,
    val createdFiles: List<File>
)

/** Candidate archive image entry names for a stored image reference path. */
internal fun archiveImageNameCandidates(path: String): List<String> {
    val name = File(path).name
    if (name.isBlank()) return emptyList()
    return buildList {
        add(name)
        if (name.endsWith(".enc")) {
            val base = name.removeSuffix(".enc")
            add("$base.jpg")
            add(base)
        } else if (name.endsWith(".jpg")) {
            add(name)
        } else {
            add("$name.jpg")
            add("$name.enc")
        }
    }.distinct()
}

/**
 * Encrypts each selected image into [imageDirectory] under a fresh collision-safe filename
 * (never overwriting an existing unrelated file). On failure, all newly created files are
 * deleted before rethrowing.
 */
internal fun stageRestoredImages(
    images: Map<String, ByteArray>,
    entryNames: Set<String>,
    imageDirectory: File,
    writeEncrypted: (ByteArray, File) -> Unit = { bytes, dest ->
        ByteArrayInputStream(bytes).use { stream -> encryptStream(stream, dest) }
    }
): StagedImageWrites {
    if (!imageDirectory.exists()) imageDirectory.mkdirs()
    val filesByEntryName = linkedMapOf<String, File>()
    val createdFiles = mutableListOf<File>()
    try {
        entryNames.forEach { entryName ->
            val plainBytes = images[entryName] ?: return@forEach
            val destFile = uniqueImageDestination(imageDirectory, entryName, filesByEntryName.values)
            val tempFile = File(imageDirectory, "${destFile.name}.part")
            try {
                writeEncrypted(plainBytes, tempFile)
                if (destFile.exists() || !tempFile.renameTo(destFile)) {
                    throw IOException("Unable to finalize restored image file.")
                }
                createdFiles.add(destFile)
                filesByEntryName[entryName] = destFile
            } catch (e: Throwable) {
                runCatching { tempFile.delete() }
                throw e
            }
        }
    } catch (e: Throwable) {
        createdFiles.forEach { file -> runCatching { file.delete() } }
        throw e
    }
    return StagedImageWrites(filesByEntryName, createdFiles)
}

private fun uniqueImageDestination(
    imageDirectory: File,
    entryName: String,
    alreadyUsed: Collection<File>
): File {
    val rawBase = File(entryName).nameWithoutExtension.ifBlank { "image" }
    val base = rawBase
        .replace(Regex("[^A-Za-z0-9._-]"), "_")
        .trim('.', ' ')
        .ifBlank { "image" }
    val usedPaths = alreadyUsed.mapTo(mutableSetOf()) { it.absolutePath }
    var candidate = File(imageDirectory, "$base.enc")
    while (candidate.exists() || candidate.absolutePath in usedPaths) {
        candidate = File(imageDirectory, "${base}_${UUID.randomUUID()}.enc")
    }
    return candidate
}

private fun resolveRestoredImageFile(
    path: String,
    imageDirectory: File,
    restoredFilesByEntryName: Map<String, File>,
    allowExistingFallback: Boolean = true
): File? {
    archiveImageNameCandidates(path).firstNotNullOfOrNull { candidate ->
        restoredFilesByEntryName[candidate]?.takeIf { it.isFile }
    }?.let { return it }
    return if (allowExistingFallback) findRestoredCardImageFile(path, imageDirectory) else null
}

private fun restoredImagePath(
    path: String?,
    imageDirectory: File,
    restoredFilesByEntryName: Map<String, File>,
    allowExistingFallback: Boolean = true
): String? {
    if (path.isNullOrBlank()) return path
    return resolveRestoredImageFile(
        path,
        imageDirectory,
        restoredFilesByEntryName,
        allowExistingFallback
    )?.absolutePath ?: path
}

private fun rewriteRecordImagePaths(
    record: DocumentRecord,
    imageDirectory: File,
    restoredFilesByEntryName: Map<String, File>,
    allowExistingFallback: Boolean = true
): DocumentRecord {
    val restoredExtras = record.extraImageRefs().map { path ->
        restoredImagePath(path, imageDirectory, restoredFilesByEntryName, allowExistingFallback) ?: path
    }
    return record.copy(
        frontImageRef = restoredImagePath(
            record.frontImageRef,
            imageDirectory,
            restoredFilesByEntryName,
            allowExistingFallback
        ),
        backImageRef = restoredImagePath(
            record.backImageRef,
            imageDirectory,
            restoredFilesByEntryName,
            allowExistingFallback
        ),
        extraImageRefsJson = DocumentRecord.encodeExtraImageRefs(restoredExtras)
    )
}

internal fun rewriteRestoredImagePaths(
    data: BackupData,
    imageDirectory: File,
    restoredFilesByEntryName: Map<String, File> = emptyMap()
): BackupData {
    fun restoredPath(path: String?): String? =
        restoredImagePath(path, imageDirectory, restoredFilesByEntryName)

    return data.copy(
        aadharCards = data.aadharCards.map {
            it.copy(
                frontImagePath = restoredPath(it.frontImagePath),
                backImagePath = restoredPath(it.backImagePath)
            )
        },
        customCards = data.customCards.map {
            it.copy(
                frontImagePath = restoredPath(it.frontImagePath),
                backImagePath = restoredPath(it.backImagePath),
                logoImagePath = restoredPath(it.logoImagePath),
                extraImagePaths = it.extraImagePaths.map { path -> restoredPath(path) ?: path }
            )
        },
        financialAccounts = data.financialAccounts.map {
            it.copy(
                frontImagePath = restoredPath(it.frontImagePath),
                backImagePath = restoredPath(it.backImagePath),
                logoImagePath = restoredPath(it.logoImagePath)
            )
        },
        giftCards = data.giftCards.map {
            it.copy(
                frontImagePath = restoredPath(it.frontImagePath),
                backImagePath = restoredPath(it.backImagePath),
                logoImagePath = restoredPath(it.logoImagePath)
            )
        },
        greenCards = data.greenCards.map {
            it.copy(
                frontImagePath = restoredPath(it.frontImagePath),
                backImagePath = restoredPath(it.backImagePath)
            )
        },
        identityDocuments = data.identityDocuments.map {
            it.copy(
                frontImagePath = restoredPath(it.frontImagePath),
                backImagePath = restoredPath(it.backImagePath)
            )
        },
        insuranceCards = data.insuranceCards.map {
            it.copy(
                frontImagePath = restoredPath(it.frontImagePath),
                backImagePath = restoredPath(it.backImagePath)
            )
        },
        panCards = data.panCards.map {
            it.copy(
                frontImagePath = restoredPath(it.frontImagePath),
                backImagePath = restoredPath(it.backImagePath)
            )
        },
        passports = data.passports.map {
            it.copy(
                frontImagePath = restoredPath(it.frontImagePath),
                backImagePath = restoredPath(it.backImagePath),
                extraImagePaths = it.extraImagePaths.map { path -> restoredPath(path) ?: path }
            )
        },
        rewardCards = data.rewardCards.map {
            it.copy(
                frontImagePath = restoredPath(it.frontImagePath),
                backImagePath = restoredPath(it.backImagePath),
                logoImagePath = restoredPath(it.logoImagePath)
            )
        },
        documentRecords = data.documentRecords.map {
            rewriteRecordImagePaths(it, imageDirectory, restoredFilesByEntryName)
        }
    )
}

internal fun detectRegionalPackIds(
    data: BackupData,
    knownPackIds: Set<String> = DEFAULT_KNOWN_PACK_IDS
): Set<String> = buildSet {
    if (data.aadharCards.isNotEmpty() || data.panCards.isNotEmpty()) {
        add("in")
    }
    if (data.greenCards.isNotEmpty() || data.identityDocuments.isNotEmpty() || data.insuranceCards.isNotEmpty()) {
        add("us")
    }
    data.documentRecords.forEach { record ->
        if (record.packId != "global") {
            require(record.packId.isNotBlank() && record.packId in knownPackIds) {
                "Backup contains an unknown region pack."
            }
            add(record.packId)
        }
    }
}.also { packs ->
    packs.forEach { pack ->
        require(pack in knownPackIds) { "Backup contains an unknown region pack." }
    }
}

internal fun loadInstalledPackIds(context: Context): Set<String> =
    runCatching {
        val raw = context.assets.open("packs/pack-index.json").bufferedReader().use { it.readText() }
        RegionPackParser.parseIndex(raw).packs.mapTo(mutableSetOf()) { it.packId }
    }.getOrNull()?.takeIf { it.isNotEmpty() } ?: DEFAULT_KNOWN_PACK_IDS

class AndroidBackupManager(
    private val context: Context,
    private val container: AppContainer,
    private val enabledPackIdsProvider: () -> Set<String> = {
        runCatching {
            SharedPrefsRegionPackPreferences(context.applicationContext ?: context).getEnabledPackIds()
        }.getOrDefault(setOf("global")) + "global"
    },
    private val installedPackIdsProvider: () -> Set<String> = {
        loadInstalledPackIds(context)
    },
    private val imageWriteEncrypted: (ByteArray, File) -> Unit = { bytes, dest ->
        ByteArrayInputStream(bytes).use { stream -> encryptStream(stream, dest) }
    }
) {

    private val json = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
    }

    private data class VaultSnapshot(
        val legacyData: BackupData,
        val documentRecords: List<DocumentRecord>,
        val expiryEntries: List<ExpiryIndexEntry>,
        val userPreferences: BackupPreferences? = null
    )

    private fun safeInstalledPackIds(): Set<String> =
        runCatching { installedPackIdsProvider() }.getOrDefault(DEFAULT_KNOWN_PACK_IDS)
            .ifEmpty { DEFAULT_KNOWN_PACK_IDS }

    private fun safeEnabledPackIds(): Set<String> =
        runCatching { enabledPackIdsProvider() }.getOrDefault(setOf("global")) + "global"

    suspend fun exportData(password: String, outputUri: Uri): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            container.vaultWriteLock.runExclusively {
                exportDataLocked(password, outputUri)
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private suspend fun exportDataLocked(password: String, outputUri: Uri): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            // 1. Gather Data (using correct Repository APIs)
            val dynamicRecords = container.documentRecordRepository.observeAll()
                .first()
                .filterNot { it.id.startsWith("legacy:") }
            val backupData = BackupData(
                timestamp = System.currentTimeMillis(),
                aadharCards = container.aadharCardRepository.allAadharCards.first(),
                customCards = container.customCardRepository.getAllCustomCards().first(),
                financialAccounts = container.financialRepository.allAccounts.first(),
                giftCards = container.giftCardRepository.getAllGiftCards().first(),
                greenCards = container.greenCardRepository.allGreenCards.first(),
                identityDocuments = container.identityRepository.allDocuments.first(),
                insuranceCards = container.insuranceCardRepository.allInsuranceCards.first(),
                panCards = container.panCardRepository.allPanCards.first(),
                passports = container.passportRepository.allPassports.first(),
                rewardCards = container.rewardCardRepository.getAllRewardCards().first(),
                organizationAssignments = container.organizationRepository.allAssignments.first(),
                documentRecords = dynamicRecords,
                userPreferences = container.userPreferencesRepository.exportPreferences()
            )

            // 2. Serialize JSON & build ZIP in memory before encrypting with hardened KDF header
            val jsonString = json.encodeToString(backupData)
            val plainZip = ByteArrayOutputStream().use { baos ->
                ZipOutputStream(baos).use { zipOut ->
                    zipOut.setLevel(Deflater.BEST_COMPRESSION)

                    zipOut.putNextEntry(ZipEntry("data.json"))
                    zipOut.write(jsonString.toByteArray(Charsets.UTF_8))
                    zipOut.closeEntry()

                    val imagePaths = collectImagePaths(backupData)
                    val seenImageEntries = mutableSetOf<String>()
                    for (path in imagePaths) {
                        val file = resolveFile(path)
                            ?: throw IllegalStateException("Unable to resolve an image for backup")
                        if (!file.exists()) {
                            throw IllegalStateException("An image file is missing from backup")
                        }
                        val decryptedBytes = decryptImageFile(file)
                            ?: throw IllegalStateException("Unable to decrypt an image for backup")
                        try {
                            val entryName = "images/${file.name.removeSuffix(".enc")}.jpg"
                            if (!seenImageEntries.add(entryName)) {
                                throw IllegalStateException("Duplicate image name in backup")
                            }
                            zipOut.putNextEntry(ZipEntry(entryName))
                            zipOut.write(decryptedBytes)
                            zipOut.closeEntry()
                        } finally {
                            decryptedBytes.fill(0)
                        }
                    }
                }
                baos.toByteArray()
            }

            // 3. Encrypt entire ZIP with PBKDF2-HMAC-SHA256 (600k iterations) + AES-256-GCM
            val encryptedBytes = try {
                encryptBackupArchiveBytes(plainZip, password)
            } finally {
                plainZip.fill(0)
            }

            // 4. Write authenticated archive to output stream
            try {
                context.contentResolver.openOutputStream(outputUri)?.use { outputStream ->
                    outputStream.write(encryptedBytes)
                } ?: return@withContext Result.failure(Exception("Cannot open output file stream"))
            } finally {
                encryptedBytes.fill(0)
            }
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    // Legacy mirrors are derived from legacy tables; never export them as standalone records.
    internal fun isStandaloneBackupRecord(record: DocumentRecord): Boolean =
        !record.id.startsWith("legacy:")

    /**
     * Exports `document_records` (including dynamic Region Pack records and multipage images)
     * into an encrypted `.kards` v2 archive partitioned by `packId`.
     * When [selectedPackIds] is `null`, exports every pack currently stored in `document_records`.
     */
    suspend fun exportDataV2(
        password: String,
        outputUri: Uri,
        selectedPackIds: Set<String>? = null
    ): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            container.vaultWriteLock.runExclusively {
                exportDataV2Locked(password, outputUri, selectedPackIds)
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private suspend fun exportDataV2Locked(
        password: String,
        outputUri: Uri,
        selectedPackIds: Set<String>?
    ): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            // Legacy mirrors are derived from the legacy tables; never export them as standalone v2 records.
            val allRecords = container.documentRecordRepository.observeAll()
                .first()
                .filter(::isStandaloneBackupRecord)
            val packIds = selectedPackIds ?: allRecords.mapTo(mutableSetOf()) { it.packId }
            val filtered = allRecords.filter { it.packId in packIds }
            val imageBytesByName = decryptDocumentRecordImages(filtered)
            val encryptedBytes = try {
                KardsBackupV2Codec.encode(
                    records = filtered,
                    selectedPackIds = packIds,
                    passphrase = password,
                    images = imageBytesByName
                )
            } finally {
                imageBytesByName.values.forEach { it.fill(0) }
            }
            try {
                context.contentResolver.openOutputStream(outputUri)?.use { outputStream ->
                    outputStream.write(encryptedBytes)
                } ?: return@withContext Result.failure(Exception("Cannot open output file stream"))
            } finally {
                encryptedBytes.fill(0)
            }
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    internal fun decryptDocumentRecordImages(records: List<DocumentRecord>): Map<String, ByteArray> {
        val result = linkedMapOf<String, ByteArray>()
        val paths = linkedSetOf<String>()
        records.forEach { record -> paths.addAll(record.allImageRefs()) }
        try {
            // Resolve and validate every referenced image before decrypting so missing or
            // colliding entry names fail deterministically without decrypting anything.
            val entries = paths.map { path ->
                val file = resolveFile(path)
                    ?: throw IllegalStateException("Unable to resolve a document image for backup")
                if (!file.exists()) {
                    throw IllegalStateException("A document image file is missing from backup")
                }
                val entryName = "${file.name.removeSuffix(".enc")}.jpg"
                if (entryName in result) {
                    throw IllegalStateException("Duplicate document image name in backup")
                }
                // Reserve the entry name to detect collisions across distinct source files.
                result[entryName] = ByteArray(0)
                file to entryName
            }
            for ((file, entryName) in entries) {
                val decrypted = decryptImageFile(file)
                    ?: throw IllegalStateException("Unable to decrypt a document image for backup")
                result[entryName] = decrypted
            }
            return result
        } catch (e: Exception) {
            result.values.forEach { it.fill(0) }
            throw e
        }
    }

    suspend fun importData(password: String, inputUri: Uri): Result<Set<String>> = withContext(Dispatchers.IO) {
        try {
            val encryptedBytes = context.contentResolver.openInputStream(inputUri)?.use { inputStream ->
                readLimitedBytes(inputStream, BackupLimits.MAX_ARCHIVE_BYTES)
            } ?: return@withContext Result.failure(Exception("Cannot open file stream"))

            if (KardsBackupV2Codec.isV2(encryptedBytes)) {
                return@withContext try {
                    importBackupV2(encryptedBytes, password)
                } finally {
                    encryptedBytes.fill(0)
                }
            }

            // Authenticate full AES-GCM tag via doFinal BEFORE parsing ZIP or mutating disk/DB.
            val plainZip = try {
                decryptBackupArchiveBytes(encryptedBytes, password)
            } catch (_: AEADBadTagException) {
                return@withContext Result.failure(Exception("Incorrect backup password or corrupted backup file."))
            } finally {
                encryptedBytes.fill(0)
            }

            val decoded = try {
                require(plainZip.size <= BackupLimits.MAX_TOTAL_UNCOMPRESSED_BYTES) {
                    "Backup archive exceeds the maximum allowed size."
                }
                decodeV1ZipPayload(plainZip, json)
            } finally {
                plainZip.fill(0)
            }

            try {
                val installed = safeInstalledPackIds()
                val sanitized = sanitizeRestoredV1Backup(decoded.data, installed)
                val detected = detectRegionalPackIds(sanitized, installed)
                container.vaultWriteLock.runExclusively {
                    restoreBackupV1Locked(sanitized, decoded.images, detected)
                }
                Result.success(detected)
            } finally {
                decoded.images.values.forEach { it.fill(0) }
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    internal suspend fun importBackupV2(encryptedBytes: ByteArray, password: String): Result<Set<String>> {
        val decoded = try {
            KardsBackupV2Codec.decodeInMemory(encryptedBytes, password)
        } catch (_: AEADBadTagException) {
            return Result.failure(Exception("Incorrect backup password or corrupted backup file."))
        } catch (e: Exception) {
            return Result.failure(e)
        }

        return try {
            val result = container.vaultWriteLock.runExclusively {
                importDecodedV2Locked(decoded)
            }
            Result.success(result)
        } catch (e: Exception) {
            Result.failure(e)
        } finally {
            decoded.images.values.forEach { it.fill(0) }
        }
    }

    private suspend fun importDecodedV2Locked(decoded: DecryptedBackupV2): Set<String> {
        val installed = safeInstalledPackIds()
        val enabled = safeEnabledPackIds()
        val entries = RegionImportPlanner.inspect(
            payload = decoded.payload,
            enabledPackIds = enabled,
            installedPackIds = installed
        )
        val selection = RegionImportPlanner.selectAllEnabled(entries)
        val selectedPackIds = selection.selectedPackIds.intersect(decoded.payload.regions.keys)
        val existingIds = container.documentRecordRepository.observeAll()
            .first()
            .mapTo(mutableSetOf()) { it.id }
        val toImport = RegionImportPlanner.filterRecordsForImport(
            payload = decoded.payload,
            selectedPackIds = selectedPackIds,
            existingRecordIds = existingIds
        )

        // Only decrypt/write images actually referenced by records that will be inserted.
        val availableImageNames = decoded.images.keys
        val referencedEntryNames = buildSet {
            toImport.forEach { record ->
                record.allImageRefs().forEach { path ->
                    archiveImageNameCandidates(path)
                        .firstOrNull { it in availableImageNames }
                        ?.let(::add)
                }
            }
        }

        val destDir = appCardImagesDirectory(context).also { if (!it.exists()) it.mkdirs() }
        val staged = stageRestoredImages(
            images = decoded.images,
            entryNames = referencedEntryNames,
            imageDirectory = destDir,
            writeEncrypted = imageWriteEncrypted
        )
        val expirySnapshot = runCatching { ExpiryIndexStore(context).getAll() }
            .onFailure { err ->
                android.util.Log.w(
                    "AndroidBackupManager",
                    "Failed to snapshot expiry index before v2 import: ${err.javaClass.simpleName}"
                )
            }
            .getOrDefault(emptyList())
        val insertedIds = mutableListOf<String>()
        try {
            toImport.forEach { record ->
                // V2 archives are self-contained; never adopt an unrelated local file
                // from card_images when the archive omits the referenced image entry.
                val updated = rewriteRecordImagePaths(
                    record = record,
                    imageDirectory = destDir,
                    restoredFilesByEntryName = staged.filesByEntryName,
                    allowExistingFallback = false
                )
                container.documentRecordRepository.upsert(updated)
                insertedIds.add(updated.id)
                syncZeroPiiExpiryIndex(updated)
            }
        } catch (e: Exception) {
            insertedIds.forEach { id ->
                runCatching { container.documentRecordRepository.deleteById(id) }
            }
            staged.createdFiles.forEach { file ->
                runCatching {
                    if (isFileInsideImageDirectory(file, destDir)) file.delete()
                }
            }
            restoreExpirySnapshot(expirySnapshot)
            throw e
        }
        return selectedPackIds.filterNot { it == "global" }.toSet()
    }

    private fun sanitizeRestoredV1Backup(
        data: BackupData,
        installedPackIds: Set<String>
    ): BackupData {
        val records = data.documentRecords
            .filterNot { it.id.startsWith("legacy:") }
            .onEach { record ->
                require(record.packId in installedPackIds) {
                    "Backup contains an unknown region pack."
                }
                val parts = record.qualifiedTypeId.split(':')
                require(parts.size == 2 && parts[0] == record.packId && parts[1].isNotBlank()) {
                    "Backup contains an invalid document type reference."
                }
                validateImportedRecordPayloads(record)
            }
        return data.copy(documentRecords = records)
    }

    private suspend fun restoreBackupV1Locked(
        data: BackupData,
        images: Map<String, ByteArray>,
        detectedPacks: Set<String>
    ): Set<String> {
        val destDir = appCardImagesDirectory(context).also { if (!it.exists()) it.mkdirs() }
        val snapshot = captureVaultSnapshot()
        val staged = stageRestoredImages(
            images = images,
            entryNames = images.keys,
            imageDirectory = destDir,
            writeEncrypted = imageWriteEncrypted
        )
        try {
            val rewritten = rewriteRestoredImagePaths(data, destDir, staged.filesByEntryName)
            restoreVaultState(rewritten)
        } catch (e: Exception) {
            val rollbackFailure = runCatching { restoreSnapshotState(snapshot) }.exceptionOrNull()
            if (rollbackFailure != null && rollbackFailure !== e) {
                e.addSuppressed(rollbackFailure)
            }
            staged.createdFiles.forEach { file ->
                runCatching {
                    if (isFileInsideImageDirectory(file, destDir)) file.delete()
                }
            }
            restoreExpirySnapshot(snapshot.expiryEntries)
            throw e
        }
        return detectedPacks
    }

    private fun restoreExpirySnapshot(entries: List<ExpiryIndexEntry>) {
        runCatching { ExpiryIndexStore(context).replaceAll(entries) }
            .onFailure { err ->
                android.util.Log.w(
                    "AndroidBackupManager",
                    "Failed to restore expiry index snapshot: ${err.javaClass.simpleName}"
                )
            }
    }

    private suspend fun captureVaultSnapshot(): VaultSnapshot {
        val legacyData = BackupData(
            timestamp = System.currentTimeMillis(),
            aadharCards = container.aadharCardRepository.allAadharCards.first(),
            customCards = container.customCardRepository.getAllCustomCards().first(),
            financialAccounts = container.financialRepository.allAccounts.first(),
            giftCards = container.giftCardRepository.getAllGiftCards().first(),
            greenCards = container.greenCardRepository.allGreenCards.first(),
            identityDocuments = container.identityRepository.allDocuments.first(),
            insuranceCards = container.insuranceCardRepository.allInsuranceCards.first(),
            panCards = container.panCardRepository.allPanCards.first(),
            passports = container.passportRepository.allPassports.first(),
            rewardCards = container.rewardCardRepository.getAllRewardCards().first(),
            organizationAssignments = container.organizationRepository.allAssignments.first()
        )
        return VaultSnapshot(
            legacyData = legacyData,
            documentRecords = container.documentRecordRepository.observeAll().first(),
            expiryEntries = runCatching { ExpiryIndexStore(context).getAll() }
                .getOrDefault(emptyList()),
            userPreferences = container.userPreferencesRepository.exportPreferences()
        )
    }

    private suspend fun restoreSnapshotState(snapshot: VaultSnapshot) {
        replaceLegacyTables(snapshot.legacyData)
        container.documentRecordRepository.observeAll().first().forEach { existing ->
            container.documentRecordRepository.deleteById(existing.id)
        }
        container.organizationRepository.replaceAssignments(snapshot.legacyData.organizationAssignments)
        snapshot.documentRecords.forEach { container.documentRecordRepository.upsert(it) }
        restoreExpirySnapshot(snapshot.expiryEntries)
        snapshot.userPreferences?.let { container.userPreferencesRepository.restorePreferences(it) }
    }

    private suspend fun replaceLegacyTables(data: BackupData) {
        // Aadhar
        with(container.aadharCardRepository) {
            allAadharCards.first().forEach { delete(it) }
            data.aadharCards.forEach { insert(it) }
        }
        with(container.customCardRepository) {
            getAllCustomCards().first().forEach { deleteCustomCard(it) }
            data.customCards.forEach { insertCustomCard(it) }
        }
        // Financial
        with(container.financialRepository) {
            allAccounts.first().forEach { deleteAccount(it) }
            data.financialAccounts.forEach { insertAccount(it) }
        }
        // Gift
        with(container.giftCardRepository) {
            getAllGiftCards().first().forEach { deleteGiftCard(it) }
            data.giftCards.forEach { insertGiftCard(it) }
        }
        // Green
        with(container.greenCardRepository) {
            allGreenCards.first().forEach { delete(it) }
            data.greenCards.forEach { insert(it) }
        }
        // Identity
        with(container.identityRepository) {
            allDocuments.first().forEach { deleteDocument(it) }
            data.identityDocuments.forEach { insertDocument(it) }
        }
        // Insurance
        with(container.insuranceCardRepository) {
            allInsuranceCards.first().forEach { delete(it) }
            data.insuranceCards.forEach { insert(it) }
        }
        // PAN
        with(container.panCardRepository) {
            allPanCards.first().forEach { delete(it) }
            data.panCards.forEach { insert(it) }
        }
        // Passport
        with(container.passportRepository) {
            allPassports.first().forEach { delete(it) }
            data.passports.forEach { insert(it) }
        }
        // Reward
        with(container.rewardCardRepository) {
            getAllRewardCards().first().forEach { deleteRewardCard(it) }
            data.rewardCards.forEach { insertRewardCard(it) }
        }
    }

    private suspend fun restoreVaultState(data: BackupData) {
        // Replace the unified document index before migration recreates legacy mirrors.
        container.documentRecordRepository.observeAll().first().forEach { existing ->
            container.documentRecordRepository.deleteById(existing.id)
        }
        ExpiryIndexStore(context).clear()
        replaceLegacyTables(data)
        container.organizationRepository.replaceAssignments(validOrganizationAssignments(data))
        // Keep the unified document_records index in sync with restored legacy rows so
        // ViewDocumentRoute can resolve `legacy:<kind>:<id>` routes immediately.
        container.legacyDocumentMigrationManager.performMigrationLocked()
        data.documentRecords.forEach { record ->
            container.documentRecordRepository.upsert(record)
            syncZeroPiiExpiryIndex(record)
        }
        data.userPreferences?.let { container.userPreferencesRepository.restorePreferences(it) }
    }

    private fun syncZeroPiiExpiryIndex(record: DocumentRecord) {
        val entry = buildZeroPiiExpiryEntry(record)
        val store = ExpiryIndexStore(context)
        if (entry != null) store.upsert(entry) else store.removeByDocumentId(record.id)
    }

    internal suspend fun restoreRepositories(data: BackupData) {
        container.vaultWriteLock.runExclusively {
            val sanitized = data.copy(
                documentRecords = data.documentRecords.filterNot { it.id.startsWith("legacy:") }
            )
            val snapshot = captureVaultSnapshot()
            try {
                restoreVaultState(sanitized)
            } catch (e: Exception) {
                val rollbackFailure = runCatching { restoreSnapshotState(snapshot) }.exceptionOrNull()
                if (rollbackFailure != null && rollbackFailure !== e) {
                    e.addSuppressed(rollbackFailure)
                }
                throw e
            }
        }
    }

    private fun validOrganizationAssignments(data: BackupData): List<OrganizationAssignment> {
        val itemIdsByType: Map<String, Set<Int>> = mapOf(
            "financial" to data.financialAccounts.mapTo(mutableSetOf()) { it.id },
            "customcard" to data.customCards.mapTo(mutableSetOf()) { it.id },
            "identity" to data.identityDocuments.mapTo(mutableSetOf()) { it.id },
            "passport" to data.passports.mapTo(mutableSetOf()) { it.id },
            "greencard" to data.greenCards.mapTo(mutableSetOf()) { it.id },
            "aadhar" to data.aadharCards.mapTo(mutableSetOf()) { it.id },
            "giftcard" to data.giftCards.mapTo(mutableSetOf()) { it.id },
            "pancard" to data.panCards.mapTo(mutableSetOf()) { it.id },
            "rewards" to data.rewardCards.mapTo(mutableSetOf()) { it.id },
            "insurance" to data.insuranceCards.mapTo(mutableSetOf()) { it.id }
        )
        return data.organizationAssignments.filter { assignment ->
            assignment.itemId > 0 && assignment.itemId in itemIdsByType[assignment.itemType].orEmpty()
        }
    }

    private fun collectImagePaths(data: BackupData): Set<String> {
        val paths = mutableSetOf<String>()
        fun add(p: String?) { p?.let { paths.add(it) } }

        data.identityDocuments.forEach { add(it.frontImagePath); add(it.backImagePath) }
        data.customCards.forEach { add(it.frontImagePath); add(it.backImagePath); add(it.logoImagePath); it.extraImagePaths.forEach(::add) }
        data.financialAccounts.forEach { add(it.frontImagePath); add(it.backImagePath); add(it.logoImagePath) }
        data.aadharCards.forEach { add(it.frontImagePath); add(it.backImagePath) }
        data.giftCards.forEach { add(it.frontImagePath); add(it.backImagePath); add(it.logoImagePath) }
        data.greenCards.forEach { add(it.frontImagePath); add(it.backImagePath) }
        data.insuranceCards.forEach { add(it.frontImagePath); add(it.backImagePath) }
        data.panCards.forEach { add(it.frontImagePath); add(it.backImagePath) }
        data.passports.forEach { add(it.frontImagePath); add(it.backImagePath); it.extraImagePaths.forEach { p -> add(p) } }
        data.rewardCards.forEach { add(it.frontImagePath); add(it.backImagePath); add(it.logoImagePath) }
        data.documentRecords.forEach { rec ->
            add(rec.frontImageRef)
            add(rec.backImageRef)
            rec.extraImageRefs().forEach(::add)
        }

        return paths
    }

    private fun resolveFile(path: String): File? {
        val file = File(path)
        if (file.isAbsolute && file.exists()) return file

        val appDir = context.getDir("card_images", Context.MODE_PRIVATE)
        val localFile = File(appDir, file.name)
        if (localFile.exists()) return localFile

        return null
    }

    private fun decryptImageFile(file: File): ByteArray? {
        val key = com.impactflowlabs.cardkeeper.util.KeyManager.getPassphraseCopy() ?: return null

        return try {
            val content = file.readBytes()
            if (content.size < 12) return null // Truncated or non-encrypted image file

            val iv = content.copyOfRange(0, 12)
            val data = content.copyOfRange(12, content.size)
            try {
                val cipher = Cipher.getInstance(PasswordKdf.CIPHER_TRANSFORMATION)
                val spec = GCMParameterSpec(PasswordKdf.GCM_TAG_LENGTH_BITS, iv)
                val secretKeySpec = SecretKeySpec(key, "AES")
                cipher.init(Cipher.DECRYPT_MODE, secretKeySpec, spec)

                cipher.doFinal(data)
            } finally {
                iv.fill(0)
                data.fill(0)
                content.fill(0)
            }
        } catch (_: Exception) {
            null // Skip bad files
        } finally {
            key.fill(0)
        }
    }
}
