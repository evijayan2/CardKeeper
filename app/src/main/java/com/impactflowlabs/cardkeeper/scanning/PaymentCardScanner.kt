package com.impactflowlabs.cardkeeper.scanning

import android.content.Context
import android.graphics.Bitmap
import com.impactflowlabs.cardkeeper.util.CardDetails
import com.impactflowlabs.cardkeeper.util.CardTextAnalyzer

class PaymentCardScanner(context: Context) {

    private val analyzer = CardTextAnalyzer(context.applicationContext)

    suspend fun scan(bitmap: Bitmap): CardDetails =
        analyzer.analyzeImage(createInputImage(bitmap, 0))

    /** Clears cross-frame extracted fields before scanning a new card. */
    fun resetSession() {
        analyzer.resetSession()
    }

    /** Releases the underlying ML Kit recognizer and coroutine scope. */
    fun close() {
        analyzer.close()
    }
}
