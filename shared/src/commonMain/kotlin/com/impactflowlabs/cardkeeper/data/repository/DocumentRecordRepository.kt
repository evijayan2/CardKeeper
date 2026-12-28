package com.impactflowlabs.cardkeeper.data.repository

import app.cash.sqldelight.coroutines.asFlow
import app.cash.sqldelight.coroutines.mapToList
import com.impactflowlabs.cardkeeper.DocumentRecordQueries
import com.impactflowlabs.cardkeeper.Document_records
import com.impactflowlabs.cardkeeper.data.model.DocumentRecord
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/**
 * Repository facade over SQLDelight [DocumentRecordQueries] supporting optional
 * `profileId` filtering, pack-scoped deletion with secure delete, and expiry queries.
 */
class DocumentRecordRepository(
    private val queries: DocumentRecordQueries
) {
    fun observeAll(profileId: String? = null): Flow<List<DocumentRecord>> {
        val query = if (profileId == null) queries.getAll() else queries.getAllByProfile(profileId)
        return query.asFlow().mapToList(Dispatchers.Default).map { rows -> rows.map(::toDomain) }
    }

    /** Returns a synchronous snapshot of all document records (used for reference-checked cleanup). */
    fun getAll(): List<DocumentRecord> = queries.getAll().executeAsList().map(::toDomain)

    fun getById(id: String): DocumentRecord? =
        queries.getById(id).executeAsOneOrNull()?.let(::toDomain)

    fun getByCategory(category: String, profileId: String? = null): List<DocumentRecord> {
        val rows = if (profileId == null) {
            queries.getByCategory(category).executeAsList()
        } else {
            queries.getByCategoryAndProfile(category, profileId).executeAsList()
        }
        return rows.map(::toDomain)
    }

    fun getByPackId(packId: String, profileId: String? = null): List<DocumentRecord> {
        val rows = if (profileId == null) {
            queries.getByPackId(packId).executeAsList()
        } else {
            queries.getByPackIdAndProfile(packId, profileId).executeAsList()
        }
        return rows.map(::toDomain)
    }

    fun upsert(record: DocumentRecord) {
        queries.upsert(
            id = record.id,
            profileId = record.profileId,
            qualifiedTypeId = record.qualifiedTypeId,
            packId = record.packId,
            category = record.category,
            displayTitle = record.displayTitle,
            fieldsJson = record.fieldsJson,
            barcodePayload = record.barcodePayload,
            barcodeFormat = record.barcodeFormat,
            expiryEpochMs = record.expiryEpochMs,
            reminderDaysJson = record.reminderDaysJson,
            frontImageRef = record.frontImageRef,
            backImageRef = record.backImageRef,
            extraImageRefsJson = record.extraImageRefsJson,
            schemaSnapshotJson = record.schemaSnapshotJson,
            folderName = record.folderName,
            tagsJson = record.tagsJson,
            isPinned = if (record.isPinned) 1L else 0L,
            createdAt = record.createdAt,
            updatedAt = record.updatedAt
        )
    }

    fun setPinned(id: String, pinned: Boolean) {
        queries.setPinned(isPinned = if (pinned) 1L else 0L, id = id)
    }

    fun deleteById(id: String) {
        queries.deleteById(id)
    }

    fun countAll(): Long = queries.countAll().executeAsOne()

    fun countByPackId(packId: String): Long = queries.countByPackId(packId).executeAsOne()

    /** Removes all records for [packId] (`PRAGMA secure_delete = ON` is configured on the DB connection). */
    fun deleteAllByPackId(packId: String) {
        queries.deleteAllByPackId(packId)
    }

    fun findExpiringBetween(startEpochMs: Long, endEpochMs: Long): List<DocumentRecord> =
        queries.findExpiringBetween(startEpochMs, endEpochMs) {
                id, profileId, qualifiedTypeId, packId, category, displayTitle,
                fieldsJson, barcodePayload, barcodeFormat, expiryEpochMs, reminderDaysJson,
                frontImageRef, backImageRef, extraImageRefsJson, schemaSnapshotJson, folderName, tagsJson, isPinned,
                createdAt, updatedAt ->
            DocumentRecord(
                id = id,
                profileId = profileId,
                qualifiedTypeId = qualifiedTypeId,
                packId = packId,
                category = category,
                displayTitle = displayTitle,
                fieldsJson = fieldsJson,
                barcodePayload = barcodePayload,
                barcodeFormat = barcodeFormat,
                expiryEpochMs = expiryEpochMs,
                reminderDaysJson = reminderDaysJson,
                frontImageRef = frontImageRef,
                backImageRef = backImageRef,
                extraImageRefsJson = extraImageRefsJson,
                schemaSnapshotJson = schemaSnapshotJson,
                folderName = folderName,
                tagsJson = tagsJson,
                isPinned = isPinned != 0L,
                createdAt = createdAt,
                updatedAt = updatedAt
            )
        }.executeAsList()

    private fun toDomain(row: Document_records): DocumentRecord = DocumentRecord(
        id = row.id,
        profileId = row.profileId,
        qualifiedTypeId = row.qualifiedTypeId,
        packId = row.packId,
        category = row.category,
        displayTitle = row.displayTitle,
        fieldsJson = row.fieldsJson,
        barcodePayload = row.barcodePayload,
        barcodeFormat = row.barcodeFormat,
        expiryEpochMs = row.expiryEpochMs,
        reminderDaysJson = row.reminderDaysJson,
        frontImageRef = row.frontImageRef,
        backImageRef = row.backImageRef,
        extraImageRefsJson = row.extraImageRefsJson,
        schemaSnapshotJson = row.schemaSnapshotJson,
        folderName = row.folderName,
        tagsJson = row.tagsJson,
        isPinned = row.isPinned != 0L,
        createdAt = row.createdAt,
        updatedAt = row.updatedAt
    )
}
