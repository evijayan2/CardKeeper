package com.impactflowlabs.cardkeeper.util

import android.util.Log
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions

class AadharTextAnalyzer(
        private val onResult: (IdentityDetails) -> Unit
) : ImageAnalysis.Analyzer {

    private val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)

    // Aadhar UID Pattern: 12 digits, often spaced as XXXX XXXX XXXX
    private val uidPattern = Regex("\\b\\d{4}\\s\\d{4}\\s\\d{4}\\b|\\b\\d{12}\\b")
    
    // DOB Pattern: DD/MM/YYYY
    private val datePattern = Regex("\\b(0[1-9]|[12][0-9]|3[01])/(0[1-9]|1[0-2])/(\\d{4})\\b")
    
    // Gender Pattern: Male/Female
    private val genderPattern = Regex("\\b(MALE|FEMALE)\\b", RegexOption.IGNORE_CASE)

    @ExperimentalGetImage
    override fun analyze(imageProxy: ImageProxy) {
        val mediaImage = imageProxy.image
        if (mediaImage != null) {
            val rotationDegrees = imageProxy.imageInfo.rotationDegrees
            val inputImage = InputImage.fromMediaImage(mediaImage, rotationDegrees)

            analyze(
                image = inputImage,
                onResult = { details ->
                    val bitmap = try {
                        imageProxy.toBitmap()
                    } catch (_: Exception) {
                        null
                    }
                    onResult(details.copy(capturedImage = bitmap))
                },
                onComplete = { imageProxy.close() }
            )
        } else {
            imageProxy.close()
        }
    }

    fun analyze(
        image: InputImage,
        onComplete: (() -> Unit)? = null,
        onResult: (IdentityDetails) -> Unit
    ) {
        recognizer
                .process(image)
                .addOnSuccessListener { visionText ->
                    val text = visionText.text
                    var foundUid = ""
                    var foundName = ""
                    var foundDob = ""
                    var foundGender = ""

                    for (block in visionText.textBlocks) {
                        for (line in block.lines) {
                            val lineText = line.text.trim()

                            // 1. UID Detection (Priority)
                            val uidMatch = uidPattern.find(lineText)
                            if (uidMatch != null && foundUid.isEmpty()) {
                                foundUid = uidMatch.value.replace(" ", "")
                            }

                            // 2. DOB Detection
                            val dateMatch = datePattern.find(lineText)
                            if (dateMatch != null && foundDob.isEmpty()) {
                                foundDob = dateMatch.value
                            }

                            // 3. Gender Detection
                            val genderMatch = genderPattern.find(lineText)
                            if (genderMatch != null && foundGender.isEmpty()) {
                                foundGender = genderMatch.value.uppercase()
                            }
                        }
                    }

                    // 4. Name Heuristic (usually above "Government of India" or near photo)
                    if (foundName.isEmpty()) {
                        for (block in visionText.textBlocks) {
                            for (line in block.lines) {
                                val t = line.text.trim()
                                if (t.matches(Regex("^[A-Z\\s]+$")) &&
                                    t.length > 3 &&
                                    !t.contains("GOVERNMENT") &&
                                    !t.contains("INDIA") &&
                                    !t.contains("AADHAAR") &&
                                    !uidPattern.containsMatchIn(t)) {
                                    foundName = t
                                    break
                                }
                            }
                            if (foundName.isNotEmpty()) break
                        }
                    }

                    if (foundUid.isNotEmpty() || foundName.isNotEmpty()) {
                        val details = IdentityDetails(
                            docNumber = foundUid,
                            name = foundName,
                            dob = foundDob,
                            sex = foundGender,
                            rawText = text
                        )
                        onResult(details)
                    }
                    onComplete?.invoke()
                }
                .addOnFailureListener { e ->
                    Log.e("AadharTextAnalyzer", "OCR processing failed: ${e.javaClass.simpleName}")
                    onComplete?.invoke()
                }
    }
}
