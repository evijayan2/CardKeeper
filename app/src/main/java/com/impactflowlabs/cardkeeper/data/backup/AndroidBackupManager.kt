package com.impactflowlabs.cardkeeper.data.backup

import android.content.Context
import android.net.Uri
import com.impactflowlabs.cardkeeper.data.model.BackupData
import com.impactflowlabs.cardkeeper.data.model.BackupPreferences
import com.impactflowlabs.cardkeeper.data.model.DocumentRecord
import com.impactflowlabs.cardkeeper.data.model.isStandaloneRecord
import com.impactflowlabs.cardkeeper.data.repository.clearLegacyTables
import com.impactflowlabs.cardkeeper.di.AppContainer
import com.impactflowlabs.cardkeeper.pack.SharedPrefsRegionPackPreferences
import com.impactflowlabs.cardkeeper.util.PasswordKdf
import com.impactflowlabs.cardkeeper.util.allImageRefs
import com.impactflowlabs.cardkeeper.util.appCardImagesDirectory
import com.impactflowlabs.cardkeeper.util.encryptStream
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
import java.util.zip.Deflater
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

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
                            ?: throw BackupUserException(BackupUserFailure.IMAGE_RESOLVE_FAILED)
                        if (!file.exists()) {
                            throw BackupUserException(BackupUserFailure.IMAGE_MISSING)
                        }
                        val decryptedBytes = decryptImageFile(file)
                            ?: throw BackupUserException(BackupUserFailure.IMAGE_DECRYPT_FAILED)
                        try {
                            val entryName = "images/${file.name.removeSuffix(".enc")}.jpg"
                            if (!seenImageEntries.add(entryName)) {
                                throw BackupUserException(BackupUserFailure.DUPLICATE_IMAGE_NAME)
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
                } ?: return@withContext Result.failure(BackupUserException(BackupUserFailure.OUTPUT_STREAM_UNAVAILABLE))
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
        record.isStandaloneRecord()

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
                    images = imageBytesByName,
                    userPreferences = container.userPreferencesRepository.exportPreferences()
                )
            } finally {
                imageBytesByName.values.forEach { it.fill(0) }
            }
            try {
                context.contentResolver.openOutputStream(outputUri)?.use { outputStream ->
                    outputStream.write(encryptedBytes)
                } ?: return@withContext Result.failure(BackupUserException(BackupUserFailure.OUTPUT_STREAM_UNAVAILABLE))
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
                    ?: throw BackupUserException(BackupUserFailure.DOCUMENT_IMAGE_RESOLVE_FAILED)
                if (!file.exists()) {
                    throw BackupUserException(BackupUserFailure.DOCUMENT_IMAGE_MISSING)
                }
                val entryName = "${file.name.removeSuffix(".enc")}.jpg"
                if (entryName in result) {
                    throw BackupUserException(BackupUserFailure.DUPLICATE_DOCUMENT_IMAGE_NAME)
                }
                // Reserve the entry name to detect collisions across distinct source files.
                result[entryName] = ByteArray(0)
                file to entryName
            }
            for ((file, entryName) in entries) {
                val decrypted = decryptImageFile(file)
                    ?: throw BackupUserException(BackupUserFailure.DOCUMENT_IMAGE_DECRYPT_FAILED)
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
            } ?: return@withContext Result.failure(
                BackupUserException(BackupUserFailure.INPUT_STREAM_UNAVAILABLE)
            )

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
            } catch (e: AEADBadTagException) {
                return@withContext Result.failure(
                    BackupUserException(BackupUserFailure.INCORRECT_PASSWORD_OR_CORRUPT, e)
                )
            } finally {
                encryptedBytes.fill(0)
            }

            val decoded = try {
                if (plainZip.size > BackupLimits.MAX_TOTAL_UNCOMPRESSED_BYTES) {
                    throw BackupUserException(BackupUserFailure.ARCHIVE_TOO_LARGE)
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
        } catch (e: AEADBadTagException) {
            return Result.failure(
                BackupUserException(BackupUserFailure.INCORRECT_PASSWORD_OR_CORRUPT, e)
            )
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
            if (selectedPackIds.isNotEmpty()) {
                decoded.payload.userPreferences?.let {
                    container.userPreferencesRepository.restorePreferences(it)
                }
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
                if (record.packId !in installedPackIds) {
                    throw BackupUserException(BackupUserFailure.UNKNOWN_REGION_PACK)
                }
                require(isValidRecordTypeForPack(record)) {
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
        container.clearLegacyTables()
        data.aadharCards.forEach { container.aadharCardRepository.insert(it) }
        data.customCards.forEach { container.customCardRepository.insertCustomCard(it) }
        data.financialAccounts.forEach { container.financialRepository.insertAccount(it) }
        data.giftCards.forEach { container.giftCardRepository.insertGiftCard(it) }
        data.greenCards.forEach { container.greenCardRepository.insert(it) }
        data.identityDocuments.forEach { container.identityRepository.insertDocument(it) }
        data.insuranceCards.forEach { container.insuranceCardRepository.insert(it) }
        data.panCards.forEach { container.panCardRepository.insert(it) }
        data.passports.forEach { container.passportRepository.insert(it) }
        data.rewardCards.forEach { container.rewardCardRepository.insertRewardCard(it) }
    }

    private suspend fun restoreVaultState(data: BackupData) {
        // Imported v1 backups are migrated to new-format DocumentRecords; no legacy rows are restored.
        val records = migrateLegacyBackupToDocumentRecords(data)
        container.documentRecordRepository.observeAll().first().forEach { existing ->
            container.documentRecordRepository.deleteById(existing.id)
        }
        ExpiryIndexStore(context).clear()
        replaceLegacyTables(BackupData(timestamp = data.timestamp))
        container.organizationRepository.replaceAssignments(emptyList())
        records.forEach { record ->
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
