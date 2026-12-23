package com.impactflowlabs.cardkeeper.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Matrix
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.Text
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import com.impactflowlabs.cardkeeper.BuildConfig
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

class CardTextAnalyzer(
    private val context: Context? = null,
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

    // Non-pipeline metadata patterns (scheduled for Wave 2 region pack migration)
    private val expiryPattern = Regex("\\b(0[1-9]|1[0-2])[/-](\\d{2}|\\d{4})\\b")
    private val debitPattern = Regex("(?i)DEBIT")
    private val rupayPattern = Regex("(?i)RUPAY")
    private val visaPattern = Regex("(?i)VISA")
    private val masterCardPattern = Regex("(?i)MASTER\\s?CARD")
    private val maestroPattern = Regex("(?i)MAESTRO")
    private val amexPattern = Regex("(?i)(AMERICAN\\s?EXPRESS|AMEX)")
    private val discoverPattern = Regex("(?i)DISCOVER")
    private val phonePattern = Regex("(?i)(?:(?:\\+|00)1[-. ]?)?\\(?([2-9][0-8][0-9])\\)?[-. ]?([2-9][0-9]{2})[-. ]?([0-9]{4})")

    private val knownBanks = listOf(
        "CHASE", "CITI", "BOFA", "BANK OF AMERICA", "WELLS FARGO",
        "AMEX", "AMERICAN EXPRESS", "CAPITAL ONE", "DISCOVER",
        "HDFC", "ICICI", "SBI", "STATE BANK OF INDIA", "AXIS",
        "KOTAK", "MAHINDRA", "PNC", "US BANK", "IDFC", "BOB",
        "BANK OF BARODA", "PNB", "PUNJAB NATIONAL BANK", "CANARA",
        "UNION BANK", "INDUSIND", "YES BANK", "RBL", "HSBC",
        "STANDARD CHARTERED", "SC", "DBS", "FEDERAL BANK", "IDBI", "INDIAN BANK"
    )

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

                // Execute declarative JSON pipelines (card_number + cvv)
                val pipelineResult = interpreter.execute(
                    spec = resolvedSpec,
                    context = sessionContext,
                    recordTraces = BuildConfig.DEBUG
                )

                val foundNumber = pipelineResult.fields["card_number"].orEmpty()
                val foundCvv = pipelineResult.fields["cvv"].orEmpty()

                val details = buildCardDetails(
                    visionText = visionText,
                    foundNumber = foundNumber,
                    foundCvv = foundCvv
                )

                withContext(Dispatchers.Main) {
                    onResult(details)
                }
            } catch (_: Exception) {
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

    private fun buildCardDetails(
        visionText: Text,
        foundNumber: String,
        foundCvv: String
    ): CardDetails {
        var foundExpiry = ""
        var foundOwner = ""
        var foundBank = ""
        var foundType = "Credit"
        var foundScheme = ""
        var potentialOwner = ""
        var foundPhone = ""

        val allText = visionText.text
        if (debitPattern.containsMatchIn(allText)) foundType = "Debit"

        foundScheme = when {
            rupayPattern.containsMatchIn(allText) -> "RuPay"
            visaPattern.containsMatchIn(allText) -> "Visa"
            masterCardPattern.containsMatchIn(allText) -> "MasterCard"
            maestroPattern.containsMatchIn(allText) -> "Maestro"
            amexPattern.containsMatchIn(allText) -> "Amex"
            discoverPattern.containsMatchIn(allText) -> "Discover"
            else -> ""
        }

        for (block in visionText.textBlocks) {
            for (line in block.lines) {
                val lineText = line.text

                if (foundBank.isEmpty()) {
                    val upperLine = lineText.uppercase()
                    knownBanks.firstOrNull { upperLine.contains(it) }?.let {
                        foundBank = when (it) {
                            "SBI" -> "State Bank of India"
                            "BOB" -> "Bank of Baroda"
                            "PNB" -> "Punjab National Bank"
                            "SC" -> "Standard Chartered"
                            "BOFA" -> "Bank of America"
                            else -> it
                        }
                    }
                }

                if (foundExpiry.isEmpty()) {
                    expiryPattern.find(lineText)?.let { foundExpiry = it.value }
                }

                if (foundOwner.isEmpty() && potentialOwner.isEmpty()) {
                    val upperText = lineText.uppercase()
                    val isKeyword = listOf(
                        "VALID", "THRU", "FROM", "UNTIL", "SINCE",
                        "MEMBER", "AUTHORIZED", "SIGNATURE", "CARD",
                        "DEBIT", "CREDIT", "ELECTRONIC", "USE", "ONLY",
                        "TELLER", "GOOD", "RUPAY", "VISA", "MASTER", "MAESTRO", "AMEX",
                        "CVV", "CVC", "CID", "SECURITY", "CODE"
                    ).any { upperText.contains(it) }

                    val isBank = knownBanks.any { upperText.contains(it) }
                    if (!isKeyword && !isBank &&
                        lineText.matches(Regex("^[a-zA-Z\\s\\.\\-']+$")) &&
                        lineText.length > 5 &&
                        lineText.split(" ").size > 1
                    ) {
                        potentialOwner = lineText
                    }
                }

                if (foundPhone.isEmpty()) {
                    phonePattern.find(lineText)?.let { foundPhone = it.value }
                }
            }
        }

        if (foundNumber.isNotEmpty() && potentialOwner.isNotEmpty()) {
            foundOwner = potentialOwner
        }

        var finalScheme = if (foundScheme.isNotEmpty()) foundScheme else "Unknown"
        if (foundNumber.isNotEmpty()) {
            val numberScheme = when {
                foundNumber.startsWith("4") -> "Visa"
                foundNumber.startsWith("5") -> "MasterCard"
                foundNumber.startsWith("34") || foundNumber.startsWith("37") -> "Amex"
                foundNumber.startsWith("60") || foundNumber.startsWith("65") ||
                    foundNumber.startsWith("81") || foundNumber.startsWith("82") ||
                    foundNumber.startsWith("508") -> "RuPay"
                foundNumber.startsWith("6") -> "Discover"
                foundNumber.startsWith("50") || foundNumber.startsWith("56") ||
                    foundNumber.startsWith("57") || foundNumber.startsWith("58") -> "Maestro"
                else -> "Unknown"
            }
            if (numberScheme != "Unknown") {
                finalScheme = numberScheme
            }
        }

        return CardDetails(
            number = foundNumber,
            expiryDate = foundExpiry,
            ownerName = foundOwner,
            bankName = foundBank,
            cardType = foundType,
            scheme = finalScheme,
            securityCode = foundCvv,
            phoneNumber = foundPhone
        )
    }

    private fun rotateBitmapIfNeeded(source: Bitmap, rotationDegrees: Int): Bitmap {
        if (rotationDegrees == 0) return source
        val matrix = Matrix().apply { postRotate(rotationDegrees.toFloat()) }
        val rotated = Bitmap.createBitmap(source, 0, 0, source.width, source.height, matrix, true)
        source.recycle()
        return rotated
    }

    private fun loadBundledCreditCardSpec(): ExtractionSpec {
        val rawJson = context?.assets
            ?.open("pipelines/credit_card.json")
            ?.bufferedReader()
            ?.use { it.readText() }
            ?: DEFAULT_CREDIT_CARD_PIPELINE_JSON
        return PipelineJsonParser.parse(rawJson)
    }

    companion object {
        private val DEFAULT_CREDIT_CARD_PIPELINE_JSON = """
            {
              "schemaVersion": 1,
              "extractions": {
                "card_number": {
                  "steps": [
                    { "op": "ocr", "engine": "mlkit_text", "scope": "full" },
                    { "op": "regex", "pattern": "\\b(?:\\d[ -]*?){13,19}\\b", "strip": "[ -]" },
                    { "op": "validate", "rule": "luhn" }
                  ]
                },
                "cvv": {
                  "steps": [
                    { "op": "crop", "anchor": "CVV", "aliases": ["CVC", "CID", "CVV2", "CVC2"], "paddingPx": 8, "expandRightFactor": 3.0 },
                    { "op": "threshold", "value": 180 },
                    { "op": "ocr", "engine": "mlkit_text", "scope": "working" },
                    { "op": "regex", "pattern": "\\b[0-9]{3,4}\\b" },
                    { "op": "validate", "rule": "regex", "pattern": "^[0-9]{3,4}$" },
                    { "op": "reject_if", "rule": "equals_suffix", "refField": "card_number", "length": 4 }
                  ],
                  "fallback": {
                    "onStepFail": "validate",
                    "override": { "stepIndex": 0, "paddingPx": 12 }
                  },
                  "maxRetries": 1
                }
              }
            }
        """.trimIndent()
    }
}
