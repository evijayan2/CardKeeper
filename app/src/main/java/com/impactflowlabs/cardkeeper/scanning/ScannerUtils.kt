package com.impactflowlabs.cardkeeper.scanning

import android.graphics.Bitmap
import com.google.mlkit.vision.common.InputImage

internal fun createInputImage(bitmap: Bitmap, rotation: Int = 0): InputImage {
    val softwareBitmap = if (bitmap.config == Bitmap.Config.HARDWARE) {
        bitmap.copy(Bitmap.Config.ARGB_8888, false) ?: bitmap
    } else {
        bitmap
    }
    return InputImage.fromBitmap(softwareBitmap, rotation)
}
