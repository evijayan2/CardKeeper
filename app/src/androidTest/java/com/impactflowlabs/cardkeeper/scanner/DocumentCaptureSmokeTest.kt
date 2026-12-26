package com.impactflowlabs.cardkeeper.scanner

import android.graphics.Bitmap
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.google.common.truth.Truth.assertThat
import com.google.mlkit.vision.common.InputImage
import org.junit.Test
import org.junit.runner.RunWith

/**
 * On-device smoke tests for document capture input handling.
 *
 * These tests verify the ML Kit InputImage creation path used by DocumentCameraCaptureScreen
 * works on device. Full CameraX composition requires physical camera hardware and is covered
 * by MultiTypeDocumentScannerSmokeTest (DynamicDocumentScanner ML Kit + pipeline path).
 */
@RunWith(AndroidJUnit4::class)
class DocumentCaptureSmokeTest {

    @Test
    fun createInputImage_fromSyntheticBitmapDoesNotCrash() {
        val bitmap = Bitmap.createBitmap(100, 100, Bitmap.Config.ARGB_8888)
        try {
            val image = InputImage.fromBitmap(bitmap, 0)
            assertThat(image).isNotNull()
        } finally {
            bitmap.recycle()
        }
    }

    @Test
    fun createInputImage_from32x32MinimumBitmapDoesNotCrash() {
        // ML Kit requires min 32x32 input dimensions.
        val bitmap = Bitmap.createBitmap(32, 32, Bitmap.Config.ARGB_8888)
        try {
            val image = InputImage.fromBitmap(bitmap, 0)
            assertThat(image).isNotNull()
        } finally {
            bitmap.recycle()
        }
    }

    @Test
    fun createInputImage_fromBlankBitmapDoesNotCrash() {
        val bitmap = Bitmap.createBitmap(200, 200, Bitmap.Config.ARGB_8888)
        try {
            val image = InputImage.fromBitmap(bitmap, 0)
            assertThat(image).isNotNull()
        } finally {
            bitmap.recycle()
        }
    }
}
