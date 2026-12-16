package com.impactflowlabs.cardkeeper.scanning

import android.graphics.Bitmap
import com.impactflowlabs.cardkeeper.util.AadharTextAnalyzer
import com.impactflowlabs.cardkeeper.util.IdentityDetails
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

class AadharScanner {
    suspend fun scan(bitmap: Bitmap): IdentityDetails =
            suspendCancellableCoroutine { cont ->
                val analyzer = AadharTextAnalyzer { details ->
                    if (cont.isActive) {
                        cont.resume(details)
                    }
                }
                val image = createInputImage(bitmap, 0)
                analyzer.analyze(image) { details ->
                    if (cont.isActive) {
                        cont.resume(details)
                    }
                }
            }
}
