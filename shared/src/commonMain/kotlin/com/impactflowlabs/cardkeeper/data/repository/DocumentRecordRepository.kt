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
            schemaSnapshotJson = record.schemaSnapshotJson,
            folderName = record.folderName,
            tagsJson = record.tagsJson,
            createdAt = record.createdAt,
            updatedAt = record.updatedAt
        )
    }

    fun deleteById(id: String) {
        queries.enableSecureDelete()
        queries.deleteById(id)
    }

    fun countAll(): Long = queries.countAll().executeAsOne()

    fun countByPackId(packId: String): Long = queries.countByPackId(packId).executeAsOne()

    /** Enables `PRAGMA secure_delete = ON` before removing all records for [packId]. */
    fun deleteAllByPackId(packId: String) {
        queries.enableSecureDelete()
        queries.deleteAllByPackId(packId)
    }

    fun findExpiringBetween(startEpochMs: Long, endEpochMs: Long): List<DocumentRecord> =
        queries.findExpiringBetween(startEpochMs, endEpochMs) {
                id, profileId, qualifiedTypeId, packId, category, displayTitle,
                fieldsJson, barcodePayload, barcodeFormat, expiryEpochMs, reminderDaysJson,
                frontImageRef, backImageRef, schemaSnapshotJson, folderName, tagsJson,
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
                schemaSnapshotJson = schemaSnapshotJson,
                folderName = folderName,
                tagsJson = tagsJson,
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
        schemaSnapshotJson = row.schemaSnapshotJson,
        folderName = row.folderName,
        tagsJson = row.tagsJson,
        createdAt = row.createdAt,
        updatedAt = row.updatedAt
    )
}
