package com.impactflowlabs.cardkeeper.ui.document

import android.content.Context
import android.util.Log
import com.impactflowlabs.cardkeeper.data.model.DocumentRecord
import com.impactflowlabs.cardkeeper.data.repository.DocumentRecordRepository
import com.impactflowlabs.cardkeeper.monetization.FeatureGate
import com.impactflowlabs.cardkeeper.monetization.SaveOutcome
import com.impactflowlabs.cardkeeper.pack.ResolvedDocumentType
import com.impactflowlabs.cardkeeper.ui.common.parseOrganizationTagsInput
import com.impactflowlabs.cardkeeper.util.VaultWriteLock
import com.impactflowlabs.cardkeeper.util.deleteUnreferencedImages
import com.impactflowlabs.cardkeeper.util.referencedImageKeys
import com.impactflowlabs.cardkeeper.worker.ExpiryIndexStore
import com.impactflowlabs.cardkeeper.worker.buildZeroPiiExpiryEntry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.util.UUID

/** Builds the persistable document record from the current Add/Edit form values. */
internal fun buildDynamicRecordForSave(
    targetType: ResolvedDocumentType,
    existingRecord: DocumentRecord?,
    fieldValues: Map<String, String>,
    localeTag: String,
    organizationFolder: String,
    organizationTagsText: String,
    frontImagePath: String?,
    backImagePath: String?,
    extraImagePaths: List<String>,
    barcodePayload: String?,
    barcodeFormat: String?,
    now: Long = System.currentTimeMillis()
): DocumentRecord {
    val isCustomCard = targetType.qualifiedTypeId == "custom:card"
    val savedCategory = resolveSavedDynamicCategory(
        qualifiedTypeId = targetType.qualifiedTypeId,
        definitionCategory = targetType.definition.category,
        fieldValues = fieldValues,
        existingRecord = existingRecord
    )
    val displayTitle = buildDisplayTitle(targetType, fieldValues, localeTag)
    val normalizedFolder = organizationFolder.trim().takeIf { it.isNotEmpty() }
    val normalizedTags = parseOrganizationTagsInput(organizationTagsText)
    val encodedTags = normalizedTags.takeIf { it.isNotEmpty() }?.let { Json.encodeToString(it) }
    val expiryEpochMs = extractExpiryEpochMs(targetType, fieldValues)
    // Leave null for new records so the user's Settings reminder schedule (global) applies;
    // only preserve a genuinely custom per-record schedule already stored on the record.
    val reminderDaysJson = if (expiryEpochMs != null) {
        existingRecord?.reminderDaysJson?.takeIf { it.isNotBlank() }
    } else {
        null
    }
    val schemaSnapshotJson = if (isCustomCard) {
        runCatching { customCardDocumentType(savedCategory) }
            .getOrNull()
            ?.let(::encodeSchemaSnapshot)
    } else {
        encodeSchemaSnapshot(targetType) ?: existingRecord?.schemaSnapshotJson
    }
    return DocumentRecord(
        id = existingRecord?.id ?: "doc:${UUID.randomUUID()}",
        profileId = existingRecord?.profileId ?: DocumentRecord.DEFAULT_PROFILE_ID,
        qualifiedTypeId = targetType.qualifiedTypeId,
        packId = targetType.packId,
        category = savedCategory,
        displayTitle = displayTitle,
        fieldsJson = DocumentRecord.encodeFields(fieldValues),
        frontImageRef = frontImagePath,
        backImageRef = backImagePath,
        extraImageRefsJson = DocumentRecord.encodeExtraImageRefs(extraImagePaths),
        barcodePayload = barcodePayload,
        barcodeFormat = barcodeFormat,
        expiryEpochMs = expiryEpochMs,
        reminderDaysJson = reminderDaysJson,
        schemaSnapshotJson = schemaSnapshotJson,
        folderName = normalizedFolder,
        tagsJson = encodedTags,
        isPinned = existingRecord?.isPinned ?: false,
        createdAt = existingRecord?.createdAt ?: now,
        updatedAt = now
    )
}

/**
 * Saves [record] under the card gate and vault write lock, deletes obsolete images, and
 * refreshes the expiry index. Returns [SaveOutcome.PRO_REQUIRED] without writing when gated.
 */
internal suspend fun saveDynamicRecord(
    record: DocumentRecord,
    isNewRecord: Boolean,
    featureGate: FeatureGate,
    repository: DocumentRecordRepository,
    imageDirectory: File,
    obsoleteImagePaths: List<String>,
    context: Context,
    safeTypeLabel: String,
    vaultWriteLock: VaultWriteLock?
): SaveOutcome = withContext(Dispatchers.IO) {
    val saveBlock: suspend () -> SaveOutcome = {
        saveDynamicDocumentGated(
            isNewRecord = isNewRecord,
            featureGate = featureGate
        ) {
            repository.upsert(record)
            val remainingRefs = referencedImageKeys(repository.getAll(), imageDirectory)
            deleteUnreferencedImages(obsoleteImagePaths, imageDirectory, remainingRefs)
            runCatching {
                val expiryStore = ExpiryIndexStore(context)
                val expiryEntry = buildZeroPiiExpiryEntry(record, overrideDisplayLabel = safeTypeLabel)
                if (expiryEntry != null) {
                    expiryStore.upsert(expiryEntry)
                } else {
                    expiryStore.removeByDocumentId(record.id)
                }
            }.onFailure { err ->
                Log.w(DYNAMIC_ADD_TAG, "Expiry index update failed: ${err.javaClass.simpleName}")
            }
        }
    }
    if (vaultWriteLock != null) vaultWriteLock.runExclusively(saveBlock) else saveBlock()
}
