package com.impactflowlabs.cardkeeper.ui.scanner

import com.google.common.truth.Truth.assertThat
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import org.junit.jupiter.api.Test
import java.nio.ByteBuffer

class BarcodeScannerHelpersTest {

    @Test
    fun `clampZoomRatio clamps values and guards invalid bounds`() {
        assertThat(clampZoomRatio(2.5f, 1.0f, 5.0f)).isEqualTo(2.5f)
        assertThat(clampZoomRatio(0.4f, 1.0f, 5.0f)).isEqualTo(1.0f)
        assertThat(clampZoomRatio(9.0f, 1.0f, 5.0f)).isEqualTo(5.0f)
        assertThat(clampZoomRatio(Float.NaN, 1.0f, 5.0f)).isEqualTo(1.0f)
        assertThat(clampZoomRatio(Float.POSITIVE_INFINITY, 1.0f, 5.0f)).isEqualTo(1.0f)
        assertThat(clampZoomRatio(3.0f, 2.0f, 1.0f)).isEqualTo(2.0f)
        assertThat(clampZoomRatio(2.0f, 0f, -1f)).isEqualTo(1.0f)
    }

    @Test
    fun `resolveAutoZoomRatio increases meaningfully and ignores jitter or zoom out`() {
        assertThat(resolveAutoZoomRatio(2.4f, 1.0f, 1.0f, 5.0f)).isEqualTo(2.4f)
        assertThat(resolveAutoZoomRatio(8.0f, 1.0f, 1.0f, 4.0f)).isEqualTo(4.0f)
        assertThat(resolveAutoZoomRatio(1.05f, 1.0f, 1.0f, 5.0f)).isNull()
        assertThat(resolveAutoZoomRatio(1.0f, 2.5f, 1.0f, 5.0f)).isNull()
        assertThat(resolveAutoZoomRatio(Float.NaN, 1.0f, 1.0f, 5.0f)).isNull()
    }

    @Test
    fun `nextZoomPreset cycles presets within camera bounds`() {
        assertThat(nextZoomPreset(1.0f, 1.0f, 5.0f)).isEqualTo(2.0f)
        assertThat(nextZoomPreset(2.0f, 1.0f, 5.0f)).isEqualTo(3.0f)
        assertThat(nextZoomPreset(3.0f, 1.0f, 5.0f)).isEqualTo(1.0f)
        assertThat(nextZoomPreset(1.0f, 1.0f, 1.8f)).isEqualTo(1.8f)
        assertThat(nextZoomPreset(1.8f, 1.0f, 1.8f)).isEqualTo(1.0f)
    }

    @Test
    fun `computeInSampleSize preserves resolution for dense qr images`() {
        assertThat(computeInSampleSize(1200, 1200, 2048)).isEqualTo(1)
        assertThat(computeInSampleSize(3000, 2000, 2048)).isEqualTo(1)
        assertThat(computeInSampleSize(4096, 3072, 2048)).isEqualTo(2)
        assertThat(computeInSampleSize(8192, 6144, 2048)).isEqualTo(4)
        assertThat(computeInSampleSize(0, 1000, 2048)).isEqualTo(1)
    }

    @Test
    fun `extractYPlaneLuminance handles contiguous and strided buffers`() {
        val contiguous = ByteBuffer.wrap(byteArrayOf(1, 2, 3, 4))
        assertThat(extractYPlaneLuminance(contiguous, 2, 2, 2, 1))
            .isEqualTo(byteArrayOf(1, 2, 3, 4))

        // 2x2 image with rowStride=4 (2 padding bytes per row)
        val strided = ByteBuffer.wrap(byteArrayOf(10, 20, 99, 99, 30, 40, 88, 88))
        assertThat(extractYPlaneLuminance(strided, 2, 2, 4, 1))
            .isEqualTo(byteArrayOf(10, 20, 30, 40))

        // 2x2 image with pixelStride=2
        val pixelStrided = ByteBuffer.wrap(byteArrayOf(5, 0, 6, 0, 7, 0, 8, 0))
        assertThat(extractYPlaneLuminance(pixelStrided, 2, 2, 4, 2))
            .isEqualTo(byteArrayOf(5, 6, 7, 8))

        assertThat(extractYPlaneLuminance(contiguous, 0, 2, 2, 1)).isNull()
        assertThat(extractYPlaneLuminance(contiguous, 3, 2, 2, 1)).isNull()
    }

    @Test
    fun `decodeZxingFromLuminance decodes synthetic high density numeric qr code`() {
        // Synthetic 2,500-digit payload approximating Aadhaar Secure QR density (no real PII).
        val syntheticPayload = buildString {
            repeat(250) { index -> append(((index * 7) % 10).toString()) }
            repeat(2250) { index -> append(((index * 3 + 1) % 10).toString()) }
        }
        val hints = mapOf(
            EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.L,
            EncodeHintType.MARGIN to 4
        )
        val matrix = QRCodeWriter().encode(syntheticPayload, BarcodeFormat.QR_CODE, 0, 0, hints)
        val scale = 4
        val width = matrix.width * scale
        val height = matrix.height * scale
        val luminance = ByteArray(width * height) { (-1).toByte() } // white (0xFF)

        for (y in 0 until matrix.height) {
            for (x in 0 until matrix.width) {
                if (matrix.get(x, y)) {
                    for (sy in 0 until scale) {
                        val rowOffset = (y * scale + sy) * width + x * scale
                        for (sx in 0 until scale) {
                            luminance[rowOffset + sx] = 0
                        }
                    }
                }
            }
        }

        val decoded = decodeZxingFromLuminance(luminance, width, height, BarcodeScanMode.QR_CODE)
        assertThat(decoded).isNotNull()
        assertThat(decoded?.second).isEqualTo(Barcode.FORMAT_QR_CODE)
        assertThat(decoded?.first).isEqualTo(syntheticPayload)
    }

    @Test
    fun `decodeZxingFromLuminance returns null for blank or undersized buffers`() {
        val whiteFrame = ByteArray(100 * 100) { (-1).toByte() }
        assertThat(decodeZxingFromLuminance(whiteFrame, 100, 100, BarcodeScanMode.QR_CODE)).isNull()
        assertThat(decodeZxingFromLuminance(ByteArray(10), 10, 10, BarcodeScanMode.QR_CODE)).isNull()
    }
}
