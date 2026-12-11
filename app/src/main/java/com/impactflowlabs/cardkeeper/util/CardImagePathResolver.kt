package com.impactflowlabs.cardkeeper.util

import java.io.File

internal fun findRestoredCardImageFile(path: String, imageDirectory: File): File? {
    val fileName = File(path).name
    val candidateNames = buildList {
        if (fileName.endsWith(".enc")) {
            add(fileName)
        } else {
            add("$fileName.enc")
            if (fileName.endsWith(".jpg")) {
                add(fileName.removeSuffix(".jpg") + ".enc")
            }
        }
    }

    return candidateNames
        .asSequence()
        .map { File(imageDirectory, it) }
        .firstOrNull { it.isFile }
}

internal fun resolveEncryptedImageFile(path: File, imageDirectory: File): File {
    if (path.exists()) return path
    return findRestoredCardImageFile(path.path, imageDirectory) ?: path
}
