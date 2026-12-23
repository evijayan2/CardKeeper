package com.impactflowlabs.cardkeeper.util

import android.content.Context
import android.util.Log
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import com.google.mlkit.vision.common.InputImage
import com.impactflowlabs.cardkeeper.pipeline.ExtractionSpec
import com.impactflowlabs.cardkeeper.util.pipeline.DocumentPipelineRunner
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Thin CameraX + ML Kit coordinator for Indian Aadhaar cards backed exclusively by declarative
 * Schema v2 JSON pipelines (`assets/pipelines/aadhaar.json`). Zero hardcoded branches or PII logs.
 */
class AadharTextAnalyzer(
    context: Context,
    extractionSpec: ExtractionSpec? = null,
    private val onResult: (IdentityDetails) -> Unit = {}
) : ImageAnalysis.Analyzer {

    private val runner = DocumentPipelineRunner(
        context = context,
        assetPath = "pipelines/aadhaar.json",
        extractionSpec = extractionSpec
    )
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    @ExperimentalGetImage
    override fun analyze(imageProxy: ImageProxy) {
        val uprightBitmap = try {
            rotateBitmapIfNeeded(imageProxy.toBitmap(), imageProxy.imageInfo.rotationDegrees)
        } catch (_: Exception) {
            null
        } finally {
            imageProxy.close()
        }

        if (uprightBitmap != null) {
            val image = InputImage.fromBitmap(uprightBitmap, 0)
            scope.launch {
                val details = try {
                    analyzeImage(image)
                } finally {
                    uprightBitmap.recycle()
                }
                if (details.docNumber.isNotEmpty() || details.name.isNotEmpty()) {
                    withContext(Dispatchers.Main) {
                        onResult(details)
                    }
                }
            }
        }
    }

    suspend fun analyzeImage(image: InputImage): IdentityDetails {
        return try {
            val output = runner.execute(image)
            val fields = output.fields
            IdentityDetails(
                docNumber = fields["uid"].orEmpty(),
                name = fields["holder_name"].orEmpty(),
                dob = fields["dob"].orEmpty(),
                sex = fields["sex"].orEmpty(),
                rawText = output.rawText
            )
        } catch (e: Exception) {
            Log.e(TAG, "Aadhaar analysis failed: ${e.javaClass.simpleName}")
            IdentityDetails()
        }
    }

    /** Cancels in-flight analysis work and releases the native ML Kit recognizer. */
    fun close() {
        scope.cancel()
        runner.close()
    }

    private companion object {
        const val TAG = "AadharTextAnalyzer"
    }
}
