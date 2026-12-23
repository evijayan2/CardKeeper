package com.impactflowlabs.cardkeeper.scanning

import android.content.Context
import android.graphics.Bitmap
import com.impactflowlabs.cardkeeper.util.AadharTextAnalyzer
import com.impactflowlabs.cardkeeper.util.IdentityDetails

class AadharScanner(context: Context) {

    private val analyzer = AadharTextAnalyzer(context.applicationContext)

    suspend fun scan(bitmap: Bitmap): IdentityDetails =
        analyzer.analyzeImage(createInputImage(bitmap, 0))

    /** Releases the underlying ML Kit recognizer and coroutine scope. */
    fun close() {
        analyzer.close()
    }
}
