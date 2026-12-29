package com.impactflowlabs.cardkeeper.ui.scanner

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Log
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.LuminanceSource
import com.google.zxing.MultiFormatReader
import com.google.zxing.NotFoundException
import com.google.zxing.PlanarYUVLuminanceSource
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.HybridBinarizer
import java.nio.ByteBuffer
import kotlin.math.abs

private const val TAG = "BarcodeScannerHelpers"
private const val AUTO_ZOOM_MIN_DELTA = 0.08f
private const val DEFAULT_MAX_GALLERY_DIMENSION_PX = 2048

/**
 * Safely clamps [requestedZoom] to `[minZoom, maxZoom]`, guarding against NaN/infinite values
 * or inverted bounds reported by camera hardware.
 */
internal fun clampZoomRatio(
    requestedZoom: Float,
    minZoom: Float,
    maxZoom: Float
): Float {
    val safeMin = if (minZoom.isFinite() && minZoom > 0f) minZoom else 1f
    val safeMax = if (maxZoom.isFinite() && maxZoom >= safeMin) maxZoom else safeMin
    val safeRequested = if (requestedZoom.isFinite()) requestedZoom else safeMin
    return safeRequested.coerceIn(safeMin, safeMax)
}

/**
 * Returns the clamped auto-zoom target when ML Kit suggests zooming in significantly above
 * [currentZoom], or `null` when the change should be ignored to avoid focus/zoom thrashing.
 */
internal fun resolveAutoZoomRatio(
    suggestedZoom: Float,
    currentZoom: Float,
    minZoom: Float,
    maxZoom: Float
): Float? {
    if (!suggestedZoom.isFinite()) return null
    val clamped = clampZoomRatio(suggestedZoom, minZoom, maxZoom)
    val safeCurrent = clampZoomRatio(currentZoom, minZoom, maxZoom)
    if (clamped <= safeCurrent) return null
    if (abs(clamped - safeCurrent) < AUTO_ZOOM_MIN_DELTA) return null
    return clamped
}

/**
 * Computes the next quick-toggle zoom step from common presets (`1x`, `2x`, `3x`) clamped
 * to `[minZoom, maxZoom]`, wrapping back to `minZoom` after the highest available step.
 */
internal fun nextZoomPreset(
    currentZoom: Float,
    minZoom: Float,
    maxZoom: Float
): Float {
    val safeMin = if (minZoom.isFinite() && minZoom > 0f) minZoom else 1f
    val safeMax = if (maxZoom.isFinite() && maxZoom >= safeMin) maxZoom else safeMin
    val presets = listOf(1f, 2f, 3f)
        .map { clampZoomRatio(it, safeMin, safeMax) }
        .distinct()
    val next = presets.firstOrNull { it > currentZoom + 0.15f }
    return next ?: presets.first()
}

/**
 * Extracts a tightly-packed grayscale luminance buffer from a Y-plane [ByteBuffer], respecting
 * [rowStride] and [pixelStride].
 */
internal fun extractYPlaneLuminance(
    buffer: ByteBuffer,
    width: Int,
    height: Int,
    rowStride: Int,
    pixelStride: Int
): ByteArray? {
    if (width <= 0 || height <= 0 || rowStride < width || pixelStride <= 0) return null
    val data = ByteArray(width * height)
    val duplicate = buffer.duplicate()
    return try {
        duplicate.rewind()
        if (pixelStride == 1 && rowStride == width && duplicate.remaining() >= width * height) {
            duplicate.get(data, 0, width * height)
        } else {
            val rowBytes = ByteArray(rowStride)
            for (row in 0 until height) {
                val rowStart = row * rowStride
                if (rowStart >= duplicate.limit()) return null
                duplicate.position(rowStart)
                val toRead = minOf(rowStride, duplicate.remaining())
                duplicate.get(rowBytes, 0, toRead)
                val outOffset = row * width
                for (col in 0 until width) {
                    val srcIndex = col * pixelStride
                    if (srcIndex >= toRead) return null
                    data[outOffset + col] = rowBytes[srcIndex]
                }
            }
        }
        data
    } catch (e: Exception) {
        Log.w(TAG, "Failed to extract Y-plane buffer: ${e.javaClass.simpleName}")
        null
    }
}

/**
 * Decodes a barcode from a grayscale luminance buffer using ZXing with `TRY_HARDER`.
 * Never logs raw decoded barcode content.
 */
internal fun decodeZxingFromLuminance(
    luminance: ByteArray,
    width: Int,
    height: Int,
    mode: BarcodeScanMode
): Pair<String, Int>? {
    if (width <= 0 || height <= 0 || luminance.size < width * height) return null
    val source = PlanarYUVLuminanceSource(
        luminance,
        width,
        height,
        0,
        0,
        width,
        height,
        false
    )
    return decodeWithZxingSource(source, mode)
}

/**
 * Decodes a barcode from a [Bitmap] using ZXing with `TRY_HARDER`, useful as a fallback
 * for dense Aadhaar Secure QR codes imported from the gallery.
 */
internal fun decodeZxingFromBitmap(
    bitmap: Bitmap,
    mode: BarcodeScanMode
): Pair<String, Int>? {
    val width = bitmap.width
    val height = bitmap.height
    if (width <= 0 || height <= 0) return null
    val pixels = IntArray(width * height)
    bitmap.getPixels(pixels, 0, width, 0, 0, width, height)
    val source = RGBLuminanceSource(width, height, pixels)
    return decodeWithZxingSource(source, mode)
}

private fun decodeWithZxingSource(
    source: LuminanceSource,
    mode: BarcodeScanMode
): Pair<String, Int>? {
    val hints = mapOf(
        DecodeHintType.TRY_HARDER to true,
        DecodeHintType.POSSIBLE_FORMATS to zxingFormatsForMode(mode)
    )
    val reader = MultiFormatReader().apply { setHints(hints) }
    return try {
        val result = reader.decode(BinaryBitmap(HybridBinarizer(source)))
        val text = result.text
        if (text.isNullOrEmpty()) null else text to zxingFormatToMlKit(result.barcodeFormat)
    } catch (_: NotFoundException) {
        null
    } catch (e: Exception) {
        Log.w(TAG, "ZXing decode failed: ${e.javaClass.simpleName}")
        null
    } finally {
        reader.reset()
    }
}

private fun zxingFormatsForMode(mode: BarcodeScanMode): List<BarcodeFormat> = when (mode) {
    BarcodeScanMode.QR_CODE -> listOf(BarcodeFormat.QR_CODE)
    BarcodeScanMode.PDF417 -> listOf(BarcodeFormat.PDF_417, BarcodeFormat.DATA_MATRIX)
    BarcodeScanMode.ALL_FORMATS -> listOf(
        BarcodeFormat.QR_CODE,
        BarcodeFormat.PDF_417,
        BarcodeFormat.DATA_MATRIX,
        BarcodeFormat.AZTEC,
        BarcodeFormat.CODE_128,
        BarcodeFormat.CODE_39,
        BarcodeFormat.EAN_13,
        BarcodeFormat.EAN_8,
        BarcodeFormat.UPC_A,
        BarcodeFormat.UPC_E,
        BarcodeFormat.ITF
    )
}

private fun zxingFormatToMlKit(format: BarcodeFormat): Int = when (format) {
    BarcodeFormat.QR_CODE -> Barcode.FORMAT_QR_CODE
    BarcodeFormat.PDF_417 -> Barcode.FORMAT_PDF417
    BarcodeFormat.DATA_MATRIX -> Barcode.FORMAT_DATA_MATRIX
    BarcodeFormat.AZTEC -> Barcode.FORMAT_AZTEC
    BarcodeFormat.CODE_128 -> Barcode.FORMAT_CODE_128
    BarcodeFormat.CODE_39 -> Barcode.FORMAT_CODE_39
    BarcodeFormat.EAN_13 -> Barcode.FORMAT_EAN_13
    BarcodeFormat.EAN_8 -> Barcode.FORMAT_EAN_8
    BarcodeFormat.UPC_A -> Barcode.FORMAT_UPC_A
    BarcodeFormat.UPC_E -> Barcode.FORMAT_UPC_E
    BarcodeFormat.ITF -> Barcode.FORMAT_ITF
    else -> Barcode.FORMAT_UNKNOWN
}

/**
 * Decodes an image from [uri] in memory while preserving enough resolution for dense QR codes.
 * Uses power-of-two downsampling only when the source exceeds [maxDimensionPx].
 */
internal fun decodeBarcodeBitmapFromUri(
    context: Context,
    uri: Uri,
    maxDimensionPx: Int = DEFAULT_MAX_GALLERY_DIMENSION_PX
): Bitmap? {
    return try {
        val boundsOptions = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, boundsOptions)
        }
        val sampleSize = computeInSampleSize(
            boundsOptions.outWidth,
            boundsOptions.outHeight,
            maxDimensionPx
        )
        val decodeOptions = BitmapFactory.Options().apply {
            inSampleSize = sampleSize
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, decodeOptions)
        }
    } catch (e: Exception) {
        Log.w(TAG, "Failed to decode gallery image: ${e.javaClass.simpleName}")
        null
    }
}

internal fun computeInSampleSize(
    width: Int,
    height: Int,
    maxDimensionPx: Int
): Int {
    if (width <= 0 || height <= 0 || maxDimensionPx <= 0) return 1
    var sampleSize = 1
    var maxSide = maxOf(width, height)
    while (maxSide / 2 >= maxDimensionPx) {
        sampleSize *= 2
        maxSide /= 2
    }
    return sampleSize
}
