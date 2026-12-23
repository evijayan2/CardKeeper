package com.impactflowlabs.cardkeeper.scanning

import android.content.Context
import android.graphics.Bitmap
import com.impactflowlabs.cardkeeper.util.CardDetails
import com.impactflowlabs.cardkeeper.util.CardTextAnalyzer
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

class PaymentCardScanner(context: Context) {

    // Helper analyzer. The constructor callback is for CameraX stream,
    // but we use the direct analyze(InputImage) overload which takes a callback.
    private val analyzer = CardTextAnalyzer(context.applicationContext) {}

    suspend fun scan(bitmap: Bitmap): CardDetails = suspendCancellableCoroutine { cont ->
        val image = createInputImage(bitmap, 0)
        analyzer.analyze(image) { details ->
            if (cont.isActive) {
                cont.resume(details)
            }
        }
    }
}
