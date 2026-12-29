package com.impactflowlabs.cardkeeper.ui.item

import android.graphics.Bitmap
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.zxing.BarcodeFormat
import com.google.zxing.MultiFormatWriter
import com.google.zxing.common.BitMatrix
import android.graphics.Color as AndroidColor

/**
 * Resolves a stored `DocumentRecord.barcodeFormat` (ML Kit numeric string or symbolic name)
 * to an ML Kit format constant. QR-only documents always resolve to [Barcode.FORMAT_QR_CODE]
 * so legacy records without a persisted format never fall back to a linear barcode.
 */
internal fun resolveBarcodeFormat(format: String? = null, qrOnly: Boolean = false): Int? = when {
    qrOnly -> Barcode.FORMAT_QR_CODE
    format.equals("QR_CODE", ignoreCase = true) -> Barcode.FORMAT_QR_CODE
    else -> format?.toIntOrNull()
}

fun generateBarcodeBitmap(content: String, format: Int?): Bitmap? {
    return try {
        val zxingFormat = if (format != null) mapToZXingFormat(format) else BarcodeFormat.CODE_128
        val (targetWidth, targetHeight) = barcodeDimensionsForFormat(zxingFormat)
        val writer = MultiFormatWriter()
        val bitMatrix: BitMatrix = writer.encode(content, zxingFormat, targetWidth, targetHeight)
        val width = bitMatrix.width
        val height = bitMatrix.height
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.RGB_565)
        for (x in 0 until width) {
            for (y in 0 until height) {
                bitmap.setPixel(
                    x,
                    y,
                    if (bitMatrix[x, y]) AndroidColor.BLACK else AndroidColor.WHITE
                )
            }
        }
        bitmap
    } catch (e: Exception) {
        null
    }
}

internal fun barcodeDimensionsForFormat(format: BarcodeFormat): Pair<Int, Int> = when (format) {
    BarcodeFormat.QR_CODE,
    BarcodeFormat.AZTEC,
    BarcodeFormat.DATA_MATRIX -> 512 to 512
    else -> 600 to 300
}

internal fun mapToZXingFormat(format: Int): BarcodeFormat {
    return when (format) {
        Barcode.FORMAT_QR_CODE -> BarcodeFormat.QR_CODE
        Barcode.FORMAT_UPC_A -> BarcodeFormat.UPC_A
        Barcode.FORMAT_UPC_E -> BarcodeFormat.UPC_E
        Barcode.FORMAT_EAN_13 -> BarcodeFormat.EAN_13
        Barcode.FORMAT_EAN_8 -> BarcodeFormat.EAN_8
        Barcode.FORMAT_CODE_128 -> BarcodeFormat.CODE_128
        Barcode.FORMAT_CODE_39 -> BarcodeFormat.CODE_39
        Barcode.FORMAT_CODE_93 -> BarcodeFormat.CODE_93
        Barcode.FORMAT_CODABAR -> BarcodeFormat.CODABAR
        Barcode.FORMAT_DATA_MATRIX -> BarcodeFormat.DATA_MATRIX
        Barcode.FORMAT_ITF -> BarcodeFormat.ITF
        Barcode.FORMAT_PDF417 -> BarcodeFormat.PDF_417
        Barcode.FORMAT_AZTEC -> BarcodeFormat.AZTEC
        else -> BarcodeFormat.CODE_128
    }
}

