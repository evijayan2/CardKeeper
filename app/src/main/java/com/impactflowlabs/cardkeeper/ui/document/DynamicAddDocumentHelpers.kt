package com.impactflowlabs.cardkeeper.ui.document

import com.impactflowlabs.cardkeeper.capture.CAPTURE_ENGINE_AADHAAR_SECURE_QR
import com.impactflowlabs.cardkeeper.capture.CAPTURE_ENGINE_AAMVA_PDF417
import com.impactflowlabs.cardkeeper.capture.CAPTURE_ENGINE_ICAO_MRZ
import com.impactflowlabs.cardkeeper.capture.CaptureRequest
import com.impactflowlabs.cardkeeper.capture.DocumentCaptureRouter
import com.impactflowlabs.cardkeeper.data.entity.CustomCardCategories
import com.impactflowlabs.cardkeeper.data.model.DocumentRecord
import com.impactflowlabs.cardkeeper.data.repository.DocumentRecordRepository
import com.impactflowlabs.cardkeeper.monetization.FeatureGate
import com.impactflowlabs.cardkeeper.monetization.SaveOutcome
import com.impactflowlabs.cardkeeper.pack.ResolvedDocumentType
import com.impactflowlabs.cardkeeper.pipeline.PipelineJsonParser
import com.impactflowlabs.cardkeeper.pipeline.PipelineStep
import com.impactflowlabs.cardkeeper.pipeline.RegexExtractor
import com.impactflowlabs.cardkeeper.pipeline.ValidateEvaluator
import com.impactflowlabs.cardkeeper.ui.scanner.BarcodeScanMode
import com.impactflowlabs.cardkeeper.ui.viewmodel.parseExpiryDate
import com.impactflowlabs.cardkeeper.util.VaultWriteLock
import com.impactflowlabs.cardkeeper.util.allImageRefs
import com.impactflowlabs.cardkeeper.util.canonicalImageKey
import com.impactflowlabs.cardkeeper.util.deleteOwnedImageIfUnreferenced
import com.impactflowlabs.cardkeeper.util.isExpiryDateFieldKey
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import java.io.File

/**
 * Applies the KARDS-304 card gate to a standalone dynamic save. Call inside the vault write
 * lock. Editing an existing record is always allowed.
 */
internal suspend fun saveDynamicDocumentGated(
    isNewRecord: Boolean,
    featureGate: FeatureGate,
    save: suspend () -> Unit
): SaveOutcome {
    if (isNewRecord && !featureGate.canAddCard()) return SaveOutcome.PRO_REQUIRED
    save()
    return SaveOutcome.SAVED
}

internal fun resolveBarcodeScanMode(scanAction: String?): BarcodeScanMode = when (scanAction) {
    "qr" -> BarcodeScanMode.QR_CODE
    "pdf417" -> BarcodeScanMode.PDF417
    else -> BarcodeScanMode.ALL_FORMATS
}

/** Result of routing a scanned payload through a declarative structured capture engine. */
internal data class StructuredScanOutcome(
    val appliedFields: Map<String, String> = emptyMap(),
    val rejected: Boolean = false
)

private fun structuredEngineForScanAction(scanAction: String?): String? = when (scanAction) {
    "pdf417" -> CAPTURE_ENGINE_AAMVA_PDF417
    "qr" -> CAPTURE_ENGINE_AADHAAR_SECURE_QR
    else -> null
}

/**
 * Routes a scanned barcode payload through a structured engine permitted by [docType]
 * (for example AAMVA PDF417 for driver licenses) and returns only values for declared
 * fields. Returns a rejected outcome when the structured engine yields no usable fields.
 * Returns an empty, non-rejected outcome for passthrough scan actions so the caller keeps
 * the single-field behavior. Never logs raw payloads or field values.
 */
internal fun resolveStructuredScanFields(
    docType: ResolvedDocumentType,
    scanAction: String?,
    payload: String,
    barcodeFormat: String?,
    router: DocumentCaptureRouter
): StructuredScanOutcome {
    val engineId = structuredEngineForScanAction(scanAction) ?: return StructuredScanOutcome()
    if (engineId !in docType.effectiveCaptureModes) return StructuredScanOutcome()
    val result = router.route(
        docType = docType,
        request = CaptureRequest(
            preferredEngine = engineId,
            rawPayload = payload,
            barcodeFormat = barcodeFormat
        )
    )
    if (result.engine != engineId) return StructuredScanOutcome()
    val declaredKeys = docType.definition.fields.mapTo(mutableSetOf()) { it.key }
    val usable = result.fields
        .filterKeys { it in declaredKeys }
        .filter { (key, value) ->
            value.isNotBlank() && isValidScannedFieldValue(docType, key, value)
        }
    return if (usable.isEmpty()) {
        StructuredScanOutcome(rejected = true)
    } else {
        StructuredScanOutcome(appliedFields = usable)
    }
}

/**
 * Returns `true` when [docType] declares the declarative ICAO MRZ capture engine.
 */
internal fun supportsMrzCapture(docType: ResolvedDocumentType): Boolean =
    CAPTURE_ENGINE_ICAO_MRZ in docType.effectiveCaptureModes

/**
 * Routes OCR text through the `icao_mrz` capture engine when permitted by [docType] and
 * returns only non-blank values for declared fields. Never logs raw OCR text or field values.
 */
internal fun resolveMrzScanFields(
    docType: ResolvedDocumentType,
    ocrText: String,
    router: DocumentCaptureRouter
): Map<String, String> {
    if (!supportsMrzCapture(docType) || ocrText.isBlank()) return emptyMap()
    val result = router.route(
        docType = docType,
        request = CaptureRequest(
            preferredEngine = CAPTURE_ENGINE_ICAO_MRZ,
            ocrText = ocrText
        )
    )
    if (result.engine != CAPTURE_ENGINE_ICAO_MRZ) return emptyMap()
    val declaredKeys = docType.definition.fields.mapTo(mutableSetOf()) { it.key }
    return result.fields
        .filterKeys { it in declaredKeys }
        .filter { (key, value) ->
            value.isNotBlank() && isValidScannedFieldValue(docType, key, value)
        }
}

/**
 * Formats a zero-PII snackbar summary after merging NFC-read fields into form state.
 * Never includes actual field values.
 */
internal fun formatNfcMergeMessage(
    result: com.impactflowlabs.cardkeeper.capture.NfcMergeResult,
    needsCvvReminder: Boolean
): String {
    val base = when {
        result.totalUpdated == 0 -> "NFC values already match the form."
        result.replacedCount > 0 ->
            "Updated ${result.totalUpdated} field(s) from NFC (${result.replacedCount} replaced)."

        else -> "Filled ${result.addedCount} field(s) from NFC."
    }
    return if (needsCvvReminder) "$base Add CVV manually or scan back photo." else base
}

/**
 * Generically validates a field-level scanned barcode payload against any `validate` (`rule = "regex"`)
 * steps declared for [fieldKey] in [docType]'s extraction pipeline. Returns `true` when no regex
 * validator is declared (passthrough fields). Never logs raw scanned values.
 */
internal fun isValidScannedFieldValue(
    docType: ResolvedDocumentType,
    fieldKey: String,
    value: String
): Boolean {
    val spec = parseExtractionSpec(docType) ?: return true
    val regexValidators = spec.extractions[fieldKey]
        ?.steps
        ?.filterIsInstance<PipelineStep.Validate>()
        ?.filter { it.rule.equals("regex", ignoreCase = true) }
        .orEmpty()
    if (regexValidators.isEmpty()) return true
    return regexValidators.all { step -> ValidateEvaluator.isValid(value, step) }
}

/**
 * Normalizes a raw scanned barcode/QR payload for [fieldKey] with the field's declarative
 * extraction pipeline: `regex` steps extract and strip the value from a longer payload, then
 * every `validate` step must accept it. Falls back to the uppercased value for
 * case-insensitive IDs. Returns the trimmed payload unchanged when the field has no
 * extraction spec, or `null` when the payload does not match the declared format.
 * Never logs raw scanned values.
 */
internal fun normalizeScannedFieldValue(
    docType: ResolvedDocumentType,
    fieldKey: String,
    payload: String
): String? {
    val trimmed = payload.trim()
    if (trimmed.isEmpty()) return null
    val spec = parseExtractionSpec(docType) ?: return trimmed
    val steps = spec.extractions[fieldKey]?.steps.orEmpty()
    var candidate = trimmed
    for (step in steps.filterIsInstance<PipelineStep.RegexMatch>()) {
        val extracted = RegexExtractor.extractAll(candidate, step)
        if (extracted.isNotEmpty()) candidate = extracted.first()
    }
    val validators = steps.filterIsInstance<PipelineStep.Validate>()
    if (validators.isEmpty()) return candidate
    val isValid = { value: String -> validators.all { step -> ValidateEvaluator.isValid(value, step) } }
    if (isValid(candidate)) return candidate
    val upper = candidate.uppercase()
    if (upper != candidate && isValid(upper)) return upper
    return null
}

private fun parseExtractionSpec(docType: ResolvedDocumentType) =
    docType.definition.extractions?.let { rawExtractions ->
        runCatching {
            val envelope = buildJsonObject {
                put("schemaVersion", JsonPrimitive(docType.definition.extractionSchemaVersion))
                put("extractions", rawExtractions)
            }
            PipelineJsonParser.parse(envelope.toString())
        }.getOrNull()
    }

/**
 * Picks the saved payment-card document type from the declarative `card_funding_type`
 * extraction: `Debit` saves as Debit Card and `Credit` saves as Credit Card. Applies in both
 * directions so the scanned card decides the type, not the Add Item tile. Falls back to
 * [docType] when the funding type is unknown or the target type is unavailable.
 */
internal fun resolveFundingDocumentType(
    docType: ResolvedDocumentType,
    fieldValues: Map<String, String>,
    availableTypes: Map<String, ResolvedDocumentType>
): ResolvedDocumentType {
    if (docType.qualifiedTypeId != "global:credit_card" &&
        docType.qualifiedTypeId != "global:debit_card"
    ) {
        return docType
    }
    val targetSlug = when (fieldValues["card_funding_type"].orEmpty().trim().lowercase()) {
        "debit" -> "debit_card"
        "credit" -> "credit_card"
        else -> return docType
    }
    val targetId = "${docType.packId}:$targetSlug"
    if (targetId == docType.qualifiedTypeId) return docType
    return availableTypes[targetId] ?: docType
}

internal fun buildDisplayTitle(
    docType: ResolvedDocumentType,
    fieldValues: Map<String, String>,
    localeTag: String
): String {
    val typeLabel = docType.localizedDisplayName(localeTag)
    val labelValue = docType.orderedFields()
        .firstOrNull { !it.sensitive && it.inputType == "text" && !fieldValues[it.key].isNullOrBlank() }
        ?.let { fieldValues[it.key]?.trim() }
    return if (!labelValue.isNullOrBlank()) "$typeLabel ($labelValue)" else typeLabel
}

/**
 * Resolves the persisted category for a dynamic save. Custom cards map their free-text
 * category field onto the 4 allowed categories; a blank field preserves the existing
 * record's category instead of silently moving it to Finance.
 */
internal fun resolveSavedDynamicCategory(
    qualifiedTypeId: String,
    definitionCategory: String,
    fieldValues: Map<String, String>,
    existingRecord: DocumentRecord?
): String {
    if (qualifiedTypeId != "custom:card") return definitionCategory
    val rawCategory = fieldValues["category"]?.takeIf { it.isNotBlank() }
        ?: existingRecord?.category
    return CustomCardCategories.normalize(rawCategory).lowercase()
}

/**
 * Extracts UTC start-of-day epoch milliseconds from the first declarative expiry date field
 * declared by [docType]. Expiry fields are identified by `inputType == "date"` plus a key
 * containing `expir` or a common validity suffix (`valid_until`, `valid_till`, `valid_to`,
 * `valid_through`); custom templates should prefer explicit `expiry` naming.
 * Returns `null` when no expiry field exists or the value is unparseable.
 */
internal fun extractExpiryEpochMs(
    docType: ResolvedDocumentType,
    fieldValues: Map<String, String>
): Long? {
    val expiryField = docType.definition.fields.firstOrNull { field ->
        field.inputType == "date" && isExpiryDateFieldKey(field.key)
    } ?: return null
    val rawValue = fieldValues[expiryField.key]?.takeIf { it.isNotBlank() } ?: return null
    val parsed = parseExpiryDate(rawValue) ?: return null
    return parsed.atStartOfDayIn(TimeZone.UTC).toEpochMilliseconds()
}

/** Returns all front, back, and multipage extra image refs persisted on [record]. */
internal fun documentImageRefs(record: DocumentRecord): Set<String> = buildSet {
    record.frontImageRef?.takeIf { it.isNotBlank() }?.let(::add)
    record.backImageRef?.takeIf { it.isNotBlank() }?.let(::add)
    addAll(record.extraImageRefs())
}

/** Returns previously persisted image refs that are no longer referenced by [updated]. */
internal fun obsoleteDocumentImagePaths(
    existing: DocumentRecord?,
    updated: DocumentRecord
): List<String> {
    if (existing == null) return emptyList()
    return (documentImageRefs(existing) - documentImageRefs(updated)).toList()
}

/**
 * Deletes an in-session replacement image that was never persisted to the database.
 * Restricted to the app's private `card_images` directory and reference-checked.
 */
internal fun discardUnpersistedSessionImage(
    path: String?,
    existing: DocumentRecord?,
    imageDirectory: File
) {
    if (path.isNullOrBlank()) return
    val persistedRefs = existing?.allImageRefs().orEmpty()
        .mapTo(mutableSetOf()) { canonicalImageKey(it, imageDirectory) }
    deleteOwnedImageIfUnreferenced(path, imageDirectory, persistedRefs)
}

/**
 * Deletes every path in [sessionPaths] that resides inside [imageDirectory] and is not
 * currently referenced by any persisted record. Serialized through [vaultWriteLock] when
 * available so cleanup on back/dispose cannot race with an in-flight save or restore.
 */
internal suspend fun cleanupUnpersistedSessionImages(
    sessionPaths: Set<String>,
    imageDirectory: File,
    vaultWriteLock: VaultWriteLock? = null,
    loadReferencedPaths: suspend () -> Set<String>
): Int {
    if (sessionPaths.isEmpty()) return 0
    val block: suspend () -> Int = {
        val loaded = try {
            loadReferencedPaths()
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (_: Exception) {
            // Fail closed: never delete images if persisted references cannot be loaded.
            null
        }
        if (loaded == null) {
            0
        } else {
            val referenced = loaded
                .mapTo(mutableSetOf()) { canonicalImageKey(it, imageDirectory) }
            sessionPaths.count { path ->
                deleteOwnedImageIfUnreferenced(path, imageDirectory, referenced)
            }
        }
    }
    return if (vaultWriteLock != null) vaultWriteLock.runExclusively(block) else block()
}

/**
 * Deletes unpersisted session images off the composition scope so leaving the screen cancels
 * neither the DB lookup nor the file cleanup, and serializes the work with vault writes.
 */
internal fun scheduleSessionImageCleanup(
    sessionPaths: Set<String>,
    imageDirectory: File,
    vaultWriteLock: VaultWriteLock?,
    repository: DocumentRecordRepository?
) {
    if (sessionPaths.isEmpty()) return
    CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
        cleanupUnpersistedSessionImages(
            sessionPaths = sessionPaths,
            imageDirectory = imageDirectory,
            vaultWriteLock = vaultWriteLock,
            loadReferencedPaths = {
                val activeRepo = repository
                    ?: throw IllegalStateException("Document repository unavailable for image cleanup")
                activeRepo.getAll().flatMap { it.allImageRefs() }.toSet()
            }
        )
    }
}

/** Serializes the document type definition as a self-contained schema snapshot for future rendering. */
internal fun encodeSchemaSnapshot(docType: ResolvedDocumentType): String? =
    runCatching { Json.encodeToString(docType.definition) }.getOrNull()
