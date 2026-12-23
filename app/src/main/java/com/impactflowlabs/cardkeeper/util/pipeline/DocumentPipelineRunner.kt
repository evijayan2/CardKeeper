package com.impactflowlabs.cardkeeper.util.pipeline

import android.content.Context
import android.content.pm.ApplicationInfo
import android.graphics.Bitmap
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import com.impactflowlabs.cardkeeper.pipeline.ExtractionSpec
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

internal data class DocumentPipelineOutput(
    val fields: Map<String, String>,
    val rawText: String
)

/**
 * Shared single-frame runner for declarative JSON extraction pipelines.
 * Owns its ML Kit recognizer, resets session state per document, and exposes [close].
 */
internal class DocumentPipelineRunner(
    private val context: Context,
    private val assetPath: String,
    private val extractionSpec: ExtractionSpec? = null
) {

    private val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
    private val interpreter = AndroidPipelineInterpreter(recognizer)
    private val sessionContext = ExtractionContext()

    private val resolvedSpec: ExtractionSpec by lazy {
        extractionSpec ?: loadAssetPipelineSpec(context, assetPath)
    }

    private val isDebuggable: Boolean by lazy {
        (context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0
    }

    suspend fun execute(
        image: InputImage,
        fallbackBitmap: Bitmap? = null
    ): DocumentPipelineOutput = withContext(Dispatchers.Default) {
        sessionContext.resetSession()
        try {
            val visionText = recognizer.process(image).await()
            sessionContext.updateFrame(image.bitmapInternal ?: fallbackBitmap, visionText)
            val result = interpreter.execute(
                spec = resolvedSpec,
                context = sessionContext,
                recordTraces = isDebuggable
            )
            DocumentPipelineOutput(fields = result.fields, rawText = visionText.text)
        } finally {
            sessionContext.resetSession()
        }
    }

    fun close() {
        recognizer.close()
    }
}
