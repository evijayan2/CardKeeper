package com.impactflowlabs.cardkeeper.util.pipeline

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Rect
import com.google.mlkit.vision.text.Text
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

object AnchorCropOp {

    /**
     * Locates the bounding box of [anchor] (or any of [aliases], case-insensitive) inside
     * [fullText], expands rightward/around by [paddingPx] and [expandRightFactor], and clamps
     * safely to [source] dimensions. Caller owns recycling the returned Bitmap.
     */
    fun cropAroundAnchor(
        source: Bitmap,
        fullText: Text,
        anchor: String,
        aliases: List<String>,
        paddingPx: Int,
        expandRightFactor: Float = 3.0f
    ): Bitmap? {
        val targets = (listOf(anchor) + aliases).map { it.uppercase() }
        val anchorBox = findAnchorBox(fullText, targets) ?: return null

        val boxWidth = max(anchorBox.width(), 1)
        val extraRight = (boxWidth * expandRightFactor).roundToInt()

        val left = max(0, anchorBox.left - paddingPx)
        val top = max(0, anchorBox.top - paddingPx)
        val right = min(source.width, anchorBox.right + extraRight + paddingPx)
        val bottom = min(source.height, anchorBox.bottom + paddingPx * 2)

        val cropWidth = right - left
        val cropHeight = bottom - top
        if (cropWidth <= 1 || cropHeight <= 1) return null

        return Bitmap.createBitmap(source, left, top, cropWidth, cropHeight)
    }

    private fun findAnchorBox(fullText: Text, upperTargets: List<String>): Rect? {
        for (block in fullText.textBlocks) {
            for (line in block.lines) {
                for (element in line.elements) {
                    val token = element.text.uppercase()
                    if (upperTargets.any { token.contains(it) }) {
                        element.boundingBox?.let { return it }
                    }
                }
                val lineUpper = line.text.uppercase()
                if (upperTargets.any { lineUpper.contains(it) }) {
                    line.boundingBox?.let { return it }
                }
            }
        }
        return null
    }
}

object BinaryThresholdOp {

    /**
     * Converts [source] to grayscale and applies binary thresholding at [threshold] (0..255).
     * Caller owns recycling the returned Bitmap.
     */
    fun apply(source: Bitmap, threshold: Int): Bitmap {
        val clampedThreshold = threshold.coerceIn(0, 255)
        val width = source.width
        val height = source.height
        val pixels = IntArray(width * height)
        source.getPixels(pixels, 0, width, 0, 0, width, height)

        for (i in pixels.indices) {
            val pixel = pixels[i]
            val r = Color.red(pixel)
            val g = Color.green(pixel)
            val b = Color.blue(pixel)
            val luminance = (0.299 * r + 0.587 * g + 0.114 * b).toInt()
            pixels[i] = if (luminance >= clampedThreshold) Color.WHITE else Color.BLACK
        }

        return Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).apply {
            setPixels(pixels, 0, width, 0, 0, width, height)
        }
    }
}
