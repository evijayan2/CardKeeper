package com.impactflowlabs.cardkeeper.data.backup

import android.content.Context
import android.net.Uri
import com.impactflowlabs.cardkeeper.data.model.BackupData
import com.impactflowlabs.cardkeeper.data.model.OrganizationAssignment
import com.impactflowlabs.cardkeeper.di.AppContainer
import com.impactflowlabs.cardkeeper.util.PasswordKdf
import com.impactflowlabs.cardkeeper.util.findRestoredCardImageFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer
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
    val key = PasswordKdf.deriveAesKey(password, salt, iterations)

    val cipher = Cipher.getInstance(PasswordKdf.CIPHER_TRANSFORMATION)
    cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(PasswordKdf.GCM_TAG_LENGTH_BITS, iv))
    val ciphertext = cipher.doFinal(plainZip)

    return ByteArrayOutputStream().use { out ->
        out.write(BACKUP_V1_HARDENED_MAGIC)
        out.write(ByteBuffer.allocate(4).putInt(iterations).array())
        out.write(salt)
        out.write(iv)
        out.write(ciphertext)
        out.toByteArray()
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

    val key = PasswordKdf.deriveAesKey(password, salt, iterations)
    val cipher = Cipher.getInstance(PasswordKdf.CIPHER_TRANSFORMATION)
    cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(PasswordKdf.GCM_TAG_LENGTH_BITS, iv))
    return cipher.doFinal(ciphertext)
}

internal fun rewriteRestoredImagePaths(data: BackupData, imageDirectory: File): BackupData {
    fun restoredPath(path: String?): String? {
        if (path.isNullOrBlank()) return path

        val restoredFile = findRestoredCardImageFile(path, imageDirectory)
        return restoredFile?.absolutePath ?: path
    }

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
                backImagePath = restoredPath(it.backImagePath)
            )
        },
        rewardCards = data.rewardCards.map {
            it.copy(
                frontImagePath = restoredPath(it.frontImagePath),
                backImagePath = restoredPath(it.backImagePath),
                logoImagePath = restoredPath(it.logoImagePath)
            )
        }
    )
}

internal fun detectRegionalPackIds(data: BackupData): Set<String> = buildSet {
    if (data.aadharCards.isNotEmpty() || data.panCards.isNotEmpty()) {
        add("in")
    }
    if (data.greenCards.isNotEmpty() || data.identityDocuments.isNotEmpty() || data.insuranceCards.isNotEmpty()) {
        add("us")
    }
}

class AndroidBackupManager(
    private val context: Context,
    private val container: AppContainer
) {

    private val json = Json { 
        prettyPrint = true 
        ignoreUnknownKeys = true
    }

    suspend fun exportData(password: String, outputUri: Uri): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            // 1. Gather Data (using correct Repository APIs)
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
                organizationAssignments = container.organizationRepository.allAssignments.first()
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
                    for (path in imagePaths) {
                        val file = resolveFile(path)
                        if (file != null && file.exists()) {
                            val decryptedBytes = decryptImageFile(file)
                            if (decryptedBytes != null) {
                                try {
                                    val entryName = "images/${file.name.removeSuffix(".enc")}.jpg"
                                    zipOut.putNextEntry(ZipEntry(entryName))
                                    zipOut.write(decryptedBytes)
                                    zipOut.closeEntry()
                                } finally {
                                    decryptedBytes.fill(0)
                                }
                            }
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
            context.contentResolver.openOutputStream(outputUri)?.use { outputStream ->
                outputStream.write(encryptedBytes)
            } ?: return@withContext Result.failure(Exception("Cannot open output file stream"))
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun importData(password: String, inputUri: Uri): Result<Set<String>> = withContext(Dispatchers.IO) {
        try {
            val encryptedBytes = context.contentResolver.openInputStream(inputUri)?.use { inputStream ->
                inputStream.readBytes()
            } ?: return@withContext Result.failure(Exception("Cannot open file stream"))

            if (KardsBackupV2Codec.isV2(encryptedBytes)) {
                return@withContext importBackupV2(encryptedBytes, password)
            }

            // Authenticate full AES-GCM tag via doFinal BEFORE parsing ZIP or mutating disk/DB.
            val plainZip = try {
                decryptBackupArchiveBytes(encryptedBytes, password)
            } catch (_: AEADBadTagException) {
                return@withContext Result.failure(Exception("Incorrect backup password or corrupted backup file."))
            }

            var backupData: BackupData? = null
            val inMemoryImages = linkedMapOf<String, ByteArray>()
            try {
                ZipInputStream(ByteArrayInputStream(plainZip)).use { zipIn ->
                    var entry = zipIn.nextEntry
                    while (entry != null) {
                        if (entry.name == "data.json") {
                            val buffer = ByteArrayOutputStream()
                            zipIn.copyTo(buffer)
                            backupData = json.decodeFromString(buffer.toString(Charsets.UTF_8.name()))
                        } else if (entry.name.startsWith("images/") && !entry.isDirectory) {
                            val fileName = File(entry.name).name
                            val buffer = ByteArrayOutputStream()
                            zipIn.copyTo(buffer)
                            inMemoryImages[fileName] = buffer.toByteArray()
                        }
                        zipIn.closeEntry()
                        entry = zipIn.nextEntry
                    }
                }
            } finally {
                plainZip.fill(0)
            }

            val parsedBackup = backupData
                ?: return@withContext Result.failure(Exception("Invalid Backup: Missing data.json"))

            // Encrypt directly into private storage without writing plaintext temp files to cacheDir.
            val destDir = context.getDir("card_images", Context.MODE_PRIVATE)
            if (!destDir.exists()) destDir.mkdirs()

            inMemoryImages.forEach { (fileName, plainBytes) ->
                try {
                    val originalName = File(fileName).nameWithoutExtension + ".enc"
                    val destFile = File(destDir, originalName)
                    ByteArrayInputStream(plainBytes).use { plainStream ->
                        com.impactflowlabs.cardkeeper.util.encryptStream(plainStream, destFile)
                    }
                } finally {
                    plainBytes.fill(0)
                }
            }

            val detectedRegionPacks = detectRegionalPackIds(parsedBackup)
            restoreRepositories(rewriteRestoredImagePaths(parsedBackup, destDir))
            Result.success(detectedRegionPacks)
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

        val destDir = context.getDir("card_images", Context.MODE_PRIVATE)
        if (!destDir.exists()) destDir.mkdirs()

        decoded.images.forEach { (fileName, plainBytes) ->
            try {
                val safeName = File(fileName).nameWithoutExtension + ".enc"
                val destFile = File(destDir, safeName)
                ByteArrayInputStream(plainBytes).use { plainStream ->
                    com.impactflowlabs.cardkeeper.util.encryptStream(plainStream, destFile)
                }
            } finally {
                plainBytes.fill(0)
            }
        }

        val existingIds = container.documentRecordRepository.observeAll().first().mapTo(mutableSetOf()) { it.id }
        val toImport = RegionImportPlanner.filterRecordsForImport(
            payload = decoded.payload,
            selectedPackIds = decoded.payload.regions.keys,
            existingRecordIds = existingIds
        )
        toImport.forEach { record ->
            val restoredExtras = record.extraImageRefs().map { path ->
                findRestoredCardImageFile(path, destDir)?.absolutePath ?: path
            }
            val updated = record.copy(
                frontImageRef = record.frontImageRef?.let { findRestoredCardImageFile(it, destDir)?.absolutePath ?: it },
                backImageRef = record.backImageRef?.let { findRestoredCardImageFile(it, destDir)?.absolutePath ?: it },
                extraImageRefsJson = com.impactflowlabs.cardkeeper.data.model.DocumentRecord.encodeExtraImageRefs(restoredExtras)
            )
            container.documentRecordRepository.upsert(updated)
        }
        val regionalPacks = decoded.payload.regions.keys.filterNot { it == "global" }.toSet()
        return Result.success(regionalPacks)
    }

    internal suspend fun restoreRepositories(data: BackupData) {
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
        container.organizationRepository.replaceAssignments(validOrganizationAssignments(data))
        // Keep the unified document_records index in sync with restored legacy rows so
        // ViewDocumentRoute can resolve `legacy:<kind>:<id>` routes immediately.
        container.legacyDocumentMigrationManager.performMigration()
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
            if (content.size < 12) return content // Not encrypted or invalid

            val iv = content.copyOfRange(0, 12)
            val data = content.copyOfRange(12, content.size)

            val cipher = Cipher.getInstance(PasswordKdf.CIPHER_TRANSFORMATION)
            val spec = GCMParameterSpec(PasswordKdf.GCM_TAG_LENGTH_BITS, iv)
            val secretKeySpec = SecretKeySpec(key, "AES")
            cipher.init(Cipher.DECRYPT_MODE, secretKeySpec, spec)

            cipher.doFinal(data)
        } catch (_: Exception) {
            null // Skip bad files
        } finally {
            key.fill(0)
        }
    }
}
