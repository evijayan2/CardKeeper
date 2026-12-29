package com.impactflowlabs.cardkeeper.util

import android.content.Context
import android.content.pm.ApplicationInfo
import android.graphics.Bitmap
import android.util.Log
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import com.impactflowlabs.cardkeeper.pack.PackHealthStore
import com.impactflowlabs.cardkeeper.pipeline.ExtractionSpec
import com.impactflowlabs.cardkeeper.util.pipeline.AndroidPipelineInterpreter
import com.impactflowlabs.cardkeeper.util.pipeline.ExtractionContext
import com.impactflowlabs.cardkeeper.util.pipeline.loadAssetPipelineSpec
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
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
    private val onCardFound: (CardDetails) -> Unit = {},
    private val healthRecorder: (qualifiedTypeId: String, success: Boolean, failedStepNames: List<String>) -> Unit = { id, ok, steps ->
        runCatching { PackHealthStore(context).recordOutcome(id, ok, steps) }
    }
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

    /**
     * Cancels in-flight analysis work and releases the native ML Kit recognizer.
     */
    fun close() {
        scope.cancel()
        recognizer.close()
    }

    @ExperimentalGetImage
    override fun analyze(imageProxy: ImageProxy) {
        val uprightBitmap = try {
            rotateBitmapIfNeeded(imageProxy.toBitmap(), imageProxy.imageInfo.rotationDegrees)
        } catch (_: Exception) {
            null
        } finally {
            // imageProxy.toBitmap() returns a standalone copy, so release the camera frame immediately.
            imageProxy.close()
        }

        if (uprightBitmap != null) {
            val image = InputImage.fromBitmap(uprightBitmap, 0)
            analyzeInternal(image, uprightBitmap, recycleBitmapOnComplete = true, onResult = onCardFound)
        }
    }

    fun analyze(image: InputImage, onResult: (CardDetails) -> Unit) {
        analyzeInternal(image, image.bitmapInternal, recycleBitmapOnComplete = false, onResult = onResult)
    }

    /**
     * Directly executes the declarative pipeline against [image] without callback/scope bouncing.
     */
    suspend fun analyzeImage(image: InputImage): CardDetails = withContext(Dispatchers.Default) {
        executeFrame(
            image = image,
            frameBitmap = image.bitmapInternal,
            recycleBitmapOnComplete = false,
            recordHealth = true
        )
    }

    private fun analyzeInternal(
        image: InputImage,
        frameBitmap: Bitmap?,
        recycleBitmapOnComplete: Boolean,
        onResult: (CardDetails) -> Unit
    ) {
        scope.launch {
            val details = executeFrame(
                image = image,
                frameBitmap = frameBitmap,
                recycleBitmapOnComplete = recycleBitmapOnComplete,
                recordHealth = false
            )
            withContext(Dispatchers.Main) {
                onResult(details)
            }
        }
    }

    private suspend fun executeFrame(
        image: InputImage,
        frameBitmap: Bitmap?,
        recycleBitmapOnComplete: Boolean,
        recordHealth: Boolean
    ): CardDetails {
        return try {
            val visionText = recognizer.process(image).await()
            sessionContext.updateFrame(frameBitmap, visionText)

            val result = interpreter.execute(
                spec = resolvedSpec,
                context = sessionContext,
                recordTraces = isDebuggable
            )

            val fields = result.fields
            if (recordHealth) {
                val failedSteps = if (isDebuggable) {
                    result.traces.filterNot { it.passed }.map { it.stepOp }.distinct()
                } else {
                    emptyList()
                }
                healthRecorder(CREDIT_CARD_TYPE_ID, fields.isNotEmpty(), failedSteps)
            }
            CardDetails(
                number = fields["card_number"].orEmpty(),
                expiryDate = fields["expiry_date"].orEmpty(),
                ownerName = fields["cardholder_name"].orEmpty(),
                bankName = fields["issuer"].orEmpty(),
                cardType = fields["card_funding_type"].orEmpty(),
                scheme = fields["card_scheme"] ?: "Unknown",
                securityCode = fields["cvv"].orEmpty(),
                phoneNumber = fields["customer_service_number"].orEmpty(),
                corporateName = fields["corporate_name"].orEmpty()
            )
        } catch (e: Exception) {
            // Metadata-only diagnostic (zero PII)
            Log.e("CardTextAnalyzer", "Card analysis failed: ${e.javaClass.simpleName}")
            if (recordHealth) {
                healthRecorder(CREDIT_CARD_TYPE_ID, false, listOf("pipeline_error"))
            }
            CardDetails("", "", "", "", "", "Unknown", "", "")
        } finally {
            sessionContext.clearFrame()
            if (recycleBitmapOnComplete) {
                frameBitmap?.recycle()
            }
        }
    }

    private fun loadBundledCreditCardSpec(): ExtractionSpec =
        loadAssetPipelineSpec(context, "packs/global/credit_card.json")

    companion object {
        const val CREDIT_CARD_TYPE_ID = "global:credit_card"
    }
}
