package com.impactflowlabs.cardkeeper.util

import android.content.Context
import android.content.pm.ApplicationInfo
import android.graphics.Bitmap
import android.graphics.Matrix
import android.util.Log
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import com.impactflowlabs.cardkeeper.pipeline.ExtractionSpec
import com.impactflowlabs.cardkeeper.pipeline.PipelineJsonParser
import com.impactflowlabs.cardkeeper.util.pipeline.AndroidPipelineInterpreter
import com.impactflowlabs.cardkeeper.util.pipeline.ExtractionContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

/**
 * Thin CameraX + ML Kit coordinator backed exclusively by declarative Schema v2 JSON pipelines.
 * Contains zero hardcoded bank lists, card-scheme branches, or PII log statements.
 */
class CardTextAnalyzer(
    private val context: Context,
    private val extractionSpec: ExtractionSpec? = null,
    private val sessionContext: ExtractionContext = ExtractionContext(),
    private val onCardFound: (CardDetails) -> Unit
) : ImageAnalysis.Analyzer {

    private val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
    private val interpreter = AndroidPipelineInterpreter(recognizer)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private val resolvedSpec: ExtractionSpec by lazy {
        extractionSpec ?: loadBundledCreditCardSpec()
    }

    private val isDebuggable: Boolean by lazy {
        (context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0
    }

    fun resetSession() {
        sessionContext.resetSession()
    }

    @ExperimentalGetImage
    override fun analyze(imageProxy: ImageProxy) {
        val rotationDegrees = imageProxy.imageInfo.rotationDegrees
        val uprightBitmap = try {
            rotateBitmapIfNeeded(imageProxy.toBitmap(), rotationDegrees)
        } catch (_: Exception) {
            null
        }

        if (uprightBitmap != null) {
            val image = InputImage.fromBitmap(uprightBitmap, 0)
            analyzeInternal(image, uprightBitmap, recycleBitmapOnComplete = true) { details ->
                onCardFound(details)
                imageProxy.close()
            }
        } else {
            imageProxy.close()
        }
    }

    fun analyze(image: InputImage, onResult: (CardDetails) -> Unit) {
        analyzeInternal(image, image.bitmapInternal, recycleBitmapOnComplete = false, onResult = onResult)
    }

    private fun analyzeInternal(
        image: InputImage,
        frameBitmap: Bitmap?,
        recycleBitmapOnComplete: Boolean,
        onResult: (CardDetails) -> Unit
    ) {
        scope.launch {
            try {
                val visionText = recognizer.process(image).await()
                sessionContext.updateFrame(frameBitmap, visionText)

                val result = interpreter.execute(
                    spec = resolvedSpec,
                    context = sessionContext,
                    recordTraces = isDebuggable
                )

                val fields = result.fields
                val foundNumber = fields["card_number"].orEmpty()
                val foundOwner = fields["cardholder_name"].orEmpty()

                val details = CardDetails(
                    number = foundNumber,
                    expiryDate = fields["expiry_date"].orEmpty(),
                    ownerName = foundOwner,
                    bankName = fields["issuer"].orEmpty(),
                    cardType = fields["card_funding_type"] ?: "Credit",
                    scheme = fields["card_scheme"] ?: "Unknown",
                    securityCode = fields["cvv"].orEmpty(),
                    phoneNumber = fields["customer_service_number"].orEmpty(),
                    corporateName = fields["corporate_name"].orEmpty()
                )

                withContext(Dispatchers.Main) {
                    onResult(details)
                }
            } catch (e: Exception) {
                // Metadata-only diagnostic (zero PII)
                Log.e("CardTextAnalyzer", "Card analysis failed: ${e.javaClass.simpleName}")
                withContext(Dispatchers.Main) {
                    onResult(CardDetails("", "", "", "", "", "Unknown", "", ""))
                }
            } finally {
                sessionContext.clearFrame()
                if (recycleBitmapOnComplete) {
                    frameBitmap?.recycle()
                }
            }
        }
    }

    private fun rotateBitmapIfNeeded(source: Bitmap, rotationDegrees: Int): Bitmap {
        if (rotationDegrees == 0) return source
        val matrix = Matrix().apply { postRotate(rotationDegrees.toFloat()) }
        val rotated = Bitmap.createBitmap(source, 0, 0, source.width, source.height, matrix, true)
        source.recycle()
        return rotated
    }

    private fun loadBundledCreditCardSpec(): ExtractionSpec {
        val rawJson = try {
            context.assets.open("pipelines/credit_card.json").bufferedReader().use { it.readText() }
        } catch (e: java.io.FileNotFoundException) {
            throw IllegalStateException("Missing required asset: assets/pipelines/credit_card.json", e)
        }
        return PipelineJsonParser.parse(rawJson)
    }
}
