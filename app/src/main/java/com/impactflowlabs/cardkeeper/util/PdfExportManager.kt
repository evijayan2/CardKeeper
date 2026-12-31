package com.impactflowlabs.cardkeeper.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import com.impactflowlabs.cardkeeper.R
import com.impactflowlabs.cardkeeper.ui.export.ExportableImage
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.encryption.AccessPermission
import com.tom_roush.pdfbox.pdmodel.encryption.StandardProtectionPolicy
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.security.SecureRandom
import java.text.DateFormat
import java.util.Base64
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * Security parameters for PDF export. Always assigns a distinct random 32-byte owner password.
 */
data class PdfExportSecurityConfig(
    val userPassword: String,
    val ownerPassword: String = generateOwnerPassword()
) {
    companion object {
        fun generateOwnerPassword(): String {
            val bytes = ByteArray(32)
            SecureRandom().nextBytes(bytes)
            return Base64.getEncoder().encodeToString(bytes)
        }
    }
}

/**
 * Non-PII export audit metadata embedded into exported PDF pages and document properties.
 */
data class PdfExportMetadata(
    val title: String,
    val exportedAtMillis: Long,
    val exportedAtFormatted: String,
    val timeZoneId: String,
    val regionLabel: String?,
    val locationLabel: String? = null
)

/**
 * Builds [PdfExportMetadata] using the current clock, device timezone, and locale
 * (no location permission or network call required).
 */
internal fun buildPdfExportMetadata(
    itemTitle: String,
    nowMillis: Long = System.currentTimeMillis(),
    timeZone: TimeZone = TimeZone.getDefault(),
    locale: Locale = Locale.getDefault(),
    locationLabel: String? = null
): PdfExportMetadata {
    val formatter = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.LONG, locale).apply {
        this.timeZone = timeZone
    }
    val countryCode = locale.country.trim().uppercase(Locale.ROOT)
    val regionLabel = if (countryCode.isNotEmpty()) {
        val displayCountry = locale.getDisplayCountry(locale).trim()
        if (displayCountry.isNotEmpty() && !displayCountry.equals(countryCode, ignoreCase = true)) {
            "$displayCountry ($countryCode)"
        } else {
            countryCode
        }
    } else {
        null
    }
    return PdfExportMetadata(
        title = "Kards Secure Export: $itemTitle",
        exportedAtMillis = nowMillis,
        exportedAtFormatted = formatter.format(Date(nowMillis)),
        timeZoneId = timeZone.id,
        regionLabel = regionLabel,
        locationLabel = locationLabel?.trim()?.takeIf { it.isNotEmpty() }
    )
}

/**
 * Renders item images into an in-memory PDF byte buffer (zero plaintext temp PDFs in `cacheDir`
 * when an encryption strategy is supplied) and recycles every bitmap immediately after drawing.
 */
class PdfExportManager(
    private val context: Context,
    private val pdfEncryptor: ((plainPdf: ByteArray, config: PdfExportSecurityConfig) -> ByteArray)? = null
) {

    /** Backward-compatible overload accepting `(label, path)` pairs. */
    suspend fun exportItemToPdf(
        itemTitle: String,
        imagePaths: List<Pair<String, String>>
    ): Result<File> {
        val items = imagePaths.mapIndexed { idx, (label, path) ->
            ExportableImage(id = "img_$idx", label = label, encryptedPath = path)
        }
        return exportSelectedImagesToPdf(itemTitle = itemTitle, selectedImages = items, securityConfig = null)
    }

    /**
     * Exports a selected subset of [ExportableImage] items to PDF, rendering strictly in memory
     * before applying metadata and optional [securityConfig] encryption.
     */
    suspend fun exportSelectedImagesToPdf(
        itemTitle: String,
        selectedImages: List<ExportableImage>,
        securityConfig: PdfExportSecurityConfig? = null,
        locationLabel: String? = null
    ): Result<File> = withContext(Dispatchers.IO) {
        try {
            val metadata = buildPdfExportMetadata(
                itemTitle = itemTitle,
                locationLabel = locationLabel
            )
            val pdfDocument = PdfDocument()
            val paint = Paint().apply {
                color = Color.BLACK
                isAntiAlias = true
            }
            val titlePaint = Paint().apply {
                color = Color.BLACK
                textSize = 18f
                isAntiAlias = true
                isFakeBoldText = true
            }
            val labelPaint = Paint().apply {
                color = Color.DKGRAY
                textSize = 14f
                isAntiAlias = true
            }
            val footerPaint = Paint().apply {
                color = Color.DKGRAY
                textSize = 10f
                isAntiAlias = true
            }

            var pageNumber = 1
            val pageWidth = 595
            val pageHeight = 842

            for (image in selectedImages) {
                val bitmap = loadAndDecryptBitmap(image.encryptedPath) ?: continue
                try {
                    val pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create()
                    val page = pdfDocument.startPage(pageInfo)
                    val canvas = page.canvas

                    canvas.drawText(metadata.title, 40f, 50f, titlePaint)
                    canvas.drawText(
                        context.getString(R.string.ui_pdf_document_label, image.label),
                        40f,
                        75f,
                        labelPaint
                    )

                    val linePaint = Paint().apply { color = Color.GRAY; strokeWidth = 1f }
                    canvas.drawLine(40f, 90f, (pageWidth - 40).toFloat(), 90f, linePaint)

                    val maxWidth = 515f
                    val maxHeight = 650f
                    val scale = minOf(maxWidth / bitmap.width.toFloat(), maxHeight / bitmap.height.toFloat(), 1f)
                    val scaledWidth = bitmap.width * scale
                    val scaledHeight = bitmap.height * scale
                    val left = (pageWidth - scaledWidth) / 2f
                    val top = 110f + (maxHeight - scaledHeight) / 2f

                    canvas.drawBitmap(
                        bitmap,
                        null,
                        android.graphics.RectF(left, top, left + scaledWidth, top + scaledHeight),
                        paint
                    )
                    val footerText = context.getString(
                        R.string.ui_pdf_footer,
                        metadata.exportedAtFormatted
                    )
                    canvas.drawText(footerText, 40f, (pageHeight - 40).toFloat(), footerPaint)
                    pdfDocument.finishPage(page)
                    pageNumber++
                } finally {
                    bitmap.recycle()
                }
            }

            if (pageNumber == 1) {
                pdfDocument.close()
                return@withContext Result.failure(Exception("No valid images found to export"))
            }

            val rawPdfBytes = ByteArrayOutputStream().use { baos ->
                pdfDocument.writeTo(baos)
                pdfDocument.close()
                baos.toByteArray()
            }

            val finalBytes = if (pdfEncryptor != null && securityConfig != null && securityConfig.userPassword.isNotBlank()) {
                pdfEncryptor.invoke(rawPdfBytes, securityConfig)
            } else {
                applyPdfMetadataAndEncryptionInMemory(context, rawPdfBytes, metadata, securityConfig)
            }

            cleanupStaleExportFiles(context.cacheDir)
            val pdfFile = File(context.cacheDir, "kards_export_${System.currentTimeMillis()}.pdf")
            try {
                FileOutputStream(pdfFile).use { outputStream ->
                    outputStream.write(finalBytes)
                }
                // Schedule deletion after share completes (3 min delay).
                // The file must exist while another app reads it via FileProvider.
                scheduleTempFileDeletion(pdfFile)
                return@withContext Result.success(pdfFile)
            } catch (e: Exception) {
                if (pdfFile.exists()) pdfFile.delete()
                throw e
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Schedules deletion of a temporary export PDF after a short delay.
     * This ensures the file remains accessible during the share intent while
     * minimizing the window the plaintext PDF exists on disk.
     */
    private fun scheduleTempFileDeletion(file: File, delayMinutes: Int = 3) {
        java.util.concurrent.Executors.newSingleThreadScheduledExecutor().use { executor ->
            executor.schedule({ file.delete() }, delayMinutes.toLong(), java.util.concurrent.TimeUnit.MINUTES)
        }
    }

    private fun cleanupStaleExportFiles(
        cacheDir: File,
        nowMillis: Long = System.currentTimeMillis(),
        maxAgeMs: Long = EXPORT_CACHE_MAX_AGE_MS
    ) {
        cacheDir.listFiles { file ->
            file.isFile && file.name.startsWith("kards_export_") && file.extension.equals("pdf", ignoreCase = true)
        }?.forEach { file ->
            if (nowMillis - file.lastModified() >= maxAgeMs) {
                file.delete()
            }
        }
    }

    companion object {
        private const val EXPORT_CACHE_MAX_AGE_MS: Long = 10 * 60 * 1000L
    }

    private fun loadAndDecryptBitmap(path: String): Bitmap? {
        val file = resolveFile(path) ?: return null
        if (!file.exists()) return null

        return try {
            val content = file.readBytes()
            val decryptedBytes = if (content.size >= 12 && file.extension.equals("enc", ignoreCase = true)) {
                val key = KeyManager.getPassphraseCopy() ?: return null
                try {
                    val iv = content.copyOfRange(0, 12)
                    val data = content.copyOfRange(12, content.size)

                    val cipher = Cipher.getInstance("AES/GCM/NoPadding")
                    val spec = GCMParameterSpec(128, iv)
                    val secretKeySpec = SecretKeySpec(key, "AES")
                    cipher.init(Cipher.DECRYPT_MODE, secretKeySpec, spec)
                    cipher.doFinal(data)
                } finally {
                    key.fill(0)
                }
            } else {
                content
            }
            BitmapFactory.decodeByteArray(decryptedBytes, 0, decryptedBytes.size)
        } catch (_: Exception) {
            null
        }
    }

    private fun resolveFile(path: String): File? {
        val file = File(path)
        if (file.isAbsolute && file.exists()) return file
        val appDir = context.getDir("card_images", Context.MODE_PRIVATE)
        val localFile = File(appDir, file.name)
        return if (localFile.exists()) localFile else null
    }
}

/**
 * Embeds export timestamp/region/location metadata into the PDF document properties in memory
 * and optionally encrypts with AES-256 via `pdfbox-android` using distinct user and random
 * 32-byte owner passwords (zero plaintext temp files).
 */
internal fun applyPdfMetadataAndEncryptionInMemory(
    context: Context,
    plainPdf: ByteArray,
    metadata: PdfExportMetadata,
    config: PdfExportSecurityConfig?
): ByteArray {
    PDFBoxResourceLoader.init(context.applicationContext)
    return PDDocument.load(plainPdf).use { doc ->
        val exportCalendar = Calendar.getInstance(TimeZone.getTimeZone(metadata.timeZoneId)).apply {
            timeInMillis = metadata.exportedAtMillis
        }
        doc.documentInformation.apply {
            title = metadata.title
            creator = "Kards Secure Vault"
            producer = "Kards Secure Vault"
            creationDate = exportCalendar
            modificationDate = exportCalendar
            setCustomMetadataValue("ExportedAt", metadata.exportedAtFormatted)
            setCustomMetadataValue("ExportTimeZone", metadata.timeZoneId)
            metadata.regionLabel?.let { setCustomMetadataValue("ExportRegion", it) }
            metadata.locationLabel?.let { setCustomMetadataValue("ExportLocation", it) }
        }
        if (config != null && config.userPassword.isNotBlank()) {
            val permission = AccessPermission().apply {
                setCanModify(false)
                setCanExtractContent(false)
            }
            val policy = StandardProtectionPolicy(
                config.ownerPassword,
                config.userPassword,
                permission
            ).apply {
                encryptionKeyLength = 256
                isPreferAES = true
            }
            doc.protect(policy)
        }
        ByteArrayOutputStream().use { out ->
            doc.save(out)
            out.toByteArray()
        }
    }
}

/**
 * Encrypts a rendered PDF byte array in memory with AES-256 via `pdfbox-android`
 * using distinct user and random 32-byte owner passwords (zero plaintext temp files).
 */
internal fun encryptPdfAes256InMemory(
    context: Context,
    plainPdf: ByteArray,
    config: PdfExportSecurityConfig
): ByteArray = applyPdfMetadataAndEncryptionInMemory(
    context = context,
    plainPdf = plainPdf,
    metadata = buildPdfExportMetadata(itemTitle = "Document"),
    config = config
)
