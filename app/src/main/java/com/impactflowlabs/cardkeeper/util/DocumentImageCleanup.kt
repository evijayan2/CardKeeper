package com.impactflowlabs.cardkeeper.util

import android.content.Context
import com.impactflowlabs.cardkeeper.data.model.DocumentRecord
import java.io.File

/** Returns the app's private encrypted card image directory. */
internal fun appCardImagesDirectory(context: Context): File =
    context.getDir("card_images", Context.MODE_PRIVATE)

/** Returns every front, back, and extra image reference stored on [record]. */
internal fun DocumentRecord.allImageRefs(): Set<String> = buildSet {
    frontImageRef?.takeIf { it.isNotBlank() }?.let(::add)
    backImageRef?.takeIf { it.isNotBlank() }?.let(::add)
    addAll(extraImageRefs())
}

/** Resolves a stored image path to its on-disk file within [imageDirectory]. */
internal fun resolveOwnedImageFile(path: String, imageDirectory: File): File {
    val raw = File(path)
    return if (raw.isAbsolute) raw else File(imageDirectory, raw.name)
}

/** Returns `true` only when [file] is a direct child of [imageDirectory] (path traversal safe). */
internal fun isFileInsideImageDirectory(file: File, imageDirectory: File): Boolean = runCatching {
    val dir = imageDirectory.canonicalFile
    val candidate = file.canonicalFile
    candidate.parentFile == dir
}.getOrDefault(false)

/** Canonicalizes paths for reference-check comparisons without failing on missing files. */
internal fun canonicalImageKey(path: String, imageDirectory: File): String =
    runCatching { resolveOwnedImageFile(path, imageDirectory).canonicalPath }.getOrDefault(path)

/**
 * Deletes [path] only when it resides directly inside [imageDirectory] and is not still
 * referenced by another record. Returns `true` when a file was deleted.
 */
internal fun deleteOwnedImageIfUnreferenced(
    path: String?,
    imageDirectory: File,
    referencedPaths: Set<String>
): Boolean {
    if (path.isNullOrBlank()) return false
    val file = resolveOwnedImageFile(path, imageDirectory)
    if (!isFileInsideImageDirectory(file, imageDirectory)) return false
    val canonical = runCatching { file.canonicalPath }.getOrNull() ?: return false
    if (canonical in referencedPaths || path in referencedPaths) return false
    return runCatching { file.isFile && file.delete() }.getOrDefault(false)
}

/** Canonical keys of every image referenced by [records]. */
internal fun referencedImageKeys(records: List<DocumentRecord>, imageDirectory: File): Set<String> =
    records.flatMapTo(mutableSetOf()) { record ->
        record.allImageRefs().map { canonicalImageKey(it, imageDirectory) }
    }

/**
 * Deletes each owned path in [paths] that is not in [referencedPaths]. Returns the number
 * of deleted files.
 */
internal fun deleteUnreferencedImages(
    paths: Collection<String>,
    imageDirectory: File,
    referencedPaths: Set<String>
): Int = paths.count { path -> deleteOwnedImageIfUnreferenced(path, imageDirectory, referencedPaths) }

/**
 * Deletes all image files referenced by [records] that are inside [imageDirectory] and not
 * still referenced by [remainingRecords]. DB rows must be deleted by the caller first so an
 * interrupted cleanup can only leave orphaned files, never dangling record references.
 */
internal fun purgeRecordImages(
    records: List<DocumentRecord>,
    imageDirectory: File,
    remainingRecords: List<DocumentRecord> = emptyList(),
    deleteFile: (String) -> Unit = { path -> runCatching { File(path).delete() } }
) {
    val referenced = referencedImageKeys(remainingRecords, imageDirectory)
    val paths = linkedSetOf<String>()
    records.forEach { rec -> paths.addAll(rec.allImageRefs()) }
    paths.forEach { path ->
        val file = resolveOwnedImageFile(path, imageDirectory)
        if (!isFileInsideImageDirectory(file, imageDirectory)) return@forEach
        val canonical = runCatching { file.canonicalPath }.getOrDefault("")
        if (canonical.isNotEmpty() && canonical in referenced) return@forEach
        deleteFile(file.absolutePath)
    }
}
