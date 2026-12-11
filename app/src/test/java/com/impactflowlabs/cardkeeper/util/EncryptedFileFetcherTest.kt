package com.impactflowlabs.cardkeeper.util

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import java.io.File
import java.nio.file.Files

class EncryptedFileFetcherTest {

    @Test
    fun `resolves stale image path from app image directory by filename`() {
        val root = Files.createTempDirectory("encrypted-image-fetcher-").toFile()
        try {
            val imageDirectory = File(root, "card_images").apply { mkdirs() }
            val restoredImage = File(imageDirectory, "scanned-card.enc").apply { writeBytes(byteArrayOf(1)) }
            val stalePath = File(File(root, "previous-install"), restoredImage.name)

            assertEquals(restoredImage, resolveEncryptedImageFile(stalePath, imageDirectory))
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun `keeps existing image path instead of using same-name fallback`() {
        val root = Files.createTempDirectory("encrypted-image-fetcher-").toFile()
        try {
            val imageDirectory = File(root, "card_images").apply { mkdirs() }
            File(imageDirectory, "scanned-card.enc").writeBytes(byteArrayOf(1))
            val existingPath = File(root, "current-install/scanned-card.enc").apply {
                parentFile?.mkdirs()
                writeBytes(byteArrayOf(2))
            }

            assertEquals(existingPath, resolveEncryptedImageFile(existingPath, imageDirectory))
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun `resolves legacy jpg reference to restored encrypted filename`() {
        val root = Files.createTempDirectory("encrypted-image-fetcher-").toFile()
        try {
            val imageDirectory = File(root, "card_images").apply { mkdirs() }
            val restoredImage = File(imageDirectory, "scanned-card.jpg.enc")
                .apply { writeBytes(byteArrayOf(1)) }

            assertEquals(
                restoredImage,
                findRestoredCardImageFile("previous-install/scanned-card.jpg", imageDirectory)
            )
        } finally {
            root.deleteRecursively()
        }
    }
}
