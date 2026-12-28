package com.impactflowlabs.cardkeeper.ui.document

import com.impactflowlabs.cardkeeper.data.entity.CustomCardCategories
import com.impactflowlabs.cardkeeper.data.model.DocumentRecord
import com.impactflowlabs.cardkeeper.data.repository.DocumentRecordRepository
import com.impactflowlabs.cardkeeper.monetization.FeatureGate
import com.impactflowlabs.cardkeeper.monetization.SaveOutcome
import com.impactflowlabs.cardkeeper.pack.ResolvedDocumentType
import com.impactflowlabs.cardkeeper.pipeline.PipelineJsonParser
import com.impactflowlabs.cardkeeper.pipeline.PipelineStep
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
    val rawExtractions = docType.definition.extractions ?: return true
    val spec = runCatching {
        val envelope = buildJsonObject {
            put("schemaVersion", JsonPrimitive(docType.definition.extractionSchemaVersion))
            put("extractions", rawExtractions)
        }
        PipelineJsonParser.parse(envelope.toString())
    }.getOrNull() ?: return true

    val regexValidators = spec.extractions[fieldKey]
        ?.steps
        ?.filterIsInstance<PipelineStep.Validate>()
        ?.filter { it.rule.equals("regex", ignoreCase = true) }
        .orEmpty()
    if (regexValidators.isEmpty()) return true
    return regexValidators.all { step -> ValidateEvaluator.isValid(value, step) }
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
