package com.impactflowlabs.cardkeeper.data.backup

import android.content.Context
import com.impactflowlabs.cardkeeper.data.mapper.LegacyDocumentRecordConverter
import com.impactflowlabs.cardkeeper.data.model.BackupData
import com.impactflowlabs.cardkeeper.data.model.DocumentRecord
import com.impactflowlabs.cardkeeper.pack.RegionPackParser
import com.impactflowlabs.cardkeeper.util.encryptStream
import com.impactflowlabs.cardkeeper.util.findRestoredCardImageFile
import java.io.ByteArrayInputStream
import java.io.File
import java.io.IOException
import java.util.UUID

/** Bundled Region Pack IDs used as a safe fallback when assets cannot be read. */
internal val DEFAULT_KNOWN_PACK_IDS: Set<String> = setOf("global", "in", "us")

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

internal fun rewriteRecordImagePaths(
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
    if (data.greenCards.isNotEmpty() || data.insuranceCards.isNotEmpty()) {
        add("us")
    }
    data.identityDocuments.forEach { doc ->
        val packId = LegacyDocumentRecordConverter.packIdForIdentityDocument(doc)
        if (packId != "global") add(packId)
    }
    data.documentRecords.forEach { record ->
        if (record.packId != "global") {
            if (record.packId.isBlank() || record.packId !in knownPackIds) {
                throw BackupUserException(BackupUserFailure.UNKNOWN_REGION_PACK)
            }
            add(record.packId)
        }
    }
}.also { packs ->
    packs.forEach { pack ->
        if (pack !in knownPackIds) throw BackupUserException(BackupUserFailure.UNKNOWN_REGION_PACK)
    }
}

internal fun loadInstalledPackIds(context: Context): Set<String> =
    runCatching {
        val raw = context.assets.open("packs/pack-index.json").bufferedReader().use { it.readText() }
        RegionPackParser.parseIndex(raw).packs.mapTo(mutableSetOf()) { it.packId }
    }.getOrNull()?.takeIf { it.isNotEmpty() } ?: DEFAULT_KNOWN_PACK_IDS
