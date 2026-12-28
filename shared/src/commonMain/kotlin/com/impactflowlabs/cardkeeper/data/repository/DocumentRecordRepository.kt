package com.impactflowlabs.cardkeeper.data.repository

import app.cash.sqldelight.coroutines.asFlow
import app.cash.sqldelight.coroutines.mapToList
import app.cash.sqldelight.db.QueryResult
import app.cash.sqldelight.db.SqlDriver
import com.impactflowlabs.cardkeeper.DocumentRecordQueries
import com.impactflowlabs.cardkeeper.Document_records
import com.impactflowlabs.cardkeeper.data.model.DocumentRecord
import com.impactflowlabs.cardkeeper.data.model.DocumentSearchMatch
import com.impactflowlabs.cardkeeper.util.KardsJson
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.serialization.decodeFromString

/** Non-sensitive field keys whose value is copied into the FTS `issuer` column. */
private val SEARCH_ISSUER_KEYS = listOf("issuer", "bank_name", "provider_name", "institution_name")

private const val FTS_SEARCH_SQL =
    "SELECT r.id, r.qualifiedTypeId, r.category, r.displayTitle, r.folderName, r.frontImageRef " +
        "FROM (" +
        "SELECT documentId FROM document_search_fts " +
        "WHERE document_search_fts MATCH ? AND documentId NOT LIKE 'legacy:%' " +
        "ORDER BY rank LIMIT 50" +
        ") f " +
        "JOIN document_records r ON r.id = f.documentId"

private val FTS_SEARCH_QUERY_ID = FTS_SEARCH_SQL.hashCode()

private fun parseSearchTags(tagsJson: String?): List<String> {
    val raw = tagsJson?.takeIf { it.isNotBlank() } ?: return emptyList()
    return runCatching { KardsJson.decodeFromString<List<String>>(raw) }
        .getOrDefault(emptyList())
        .filter { it.isNotBlank() }
}

private fun buildSearchTypeText(qualifiedTypeId: String): String = buildString {
    append(qualifiedTypeId.lowercase().replace(':', ' ').replace('_', ' '))
    if (qualifiedTypeId.contains("aadhaar", ignoreCase = true)) append(" aadhar")
    if (qualifiedTypeId.contains("green_card", ignoreCase = true)) append(" gc")
}

/**
 * Repository facade over SQLDelight [DocumentRecordQueries] supporting optional
 * `profileId` filtering, pack-scoped deletion with secure delete, and expiry queries.
 *
 * The optional [driver] backs the KARDS-308 zero-PII FTS5 metadata index. When it is
 * absent (unit tests with mocked queries), indexing and FTS search are skipped.
 */
class DocumentRecordRepository(
    private val queries: DocumentRecordQueries,
    private val driver: SqlDriver? = null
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
        runCatching { indexForSearch(record) }
    }

    fun setPinned(id: String, pinned: Boolean) {
        queries.setPinned(isPinned = if (pinned) 1L else 0L, id = id)
    }

    fun deleteById(id: String) {
        runCatching { deleteSearchIndexForId(id) }
        queries.deleteById(id)
    }

    /** Runs a zero-PII FTS5 prefix/full-text match and returns only search-list metadata. */
    fun searchFts(ftsQuery: String): Flow<List<DocumentSearchMatch>> = flow {
        val activeDriver = driver
        if (activeDriver == null) {
            emit(emptyList())
            return@flow
        }
        val matches = activeDriver.executeQuery(
            identifier = FTS_SEARCH_QUERY_ID,
            sql = FTS_SEARCH_SQL,
            mapper = { cursor ->
                val rows = mutableListOf<DocumentSearchMatch>()
                while (cursor.next().value) {
                    rows.add(
                        DocumentSearchMatch(
                            id = cursor.getString(0).orEmpty(),
                            qualifiedTypeId = cursor.getString(1).orEmpty(),
                            category = cursor.getString(2).orEmpty(),
                            displayTitle = cursor.getString(3).orEmpty(),
                            folderName = cursor.getString(4),
                            frontImageRef = cursor.getString(5)
                        )
                    )
                }
                QueryResult.Value(rows)
            },
            parameters = 1,
            binders = { bindString(0, ftsQuery) }
        ).value
        matches.sortBy { it.displayTitle }
        emit(matches)
    }.flowOn(Dispatchers.Default)

    fun countAll(): Long = queries.countAll().executeAsOne()

    fun countByPackId(packId: String): Long = queries.countByPackId(packId).executeAsOne()

    /** Removes all records for [packId] (`PRAGMA secure_delete = ON` is configured on the DB connection). */
    fun deleteAllByPackId(packId: String) {
        driver?.execute(
            identifier = null,
            sql = "DELETE FROM document_search_fts WHERE documentId IN " +
                "(SELECT id FROM document_records WHERE packId = ?)",
            parameters = 1,
            binders = { bindString(0, packId) }
        )
        queries.deleteAllByPackId(packId)
    }

    private fun deleteSearchIndexForId(id: String) {
        driver?.execute(
            identifier = null,
            sql = "DELETE FROM document_search_fts WHERE documentId = ?",
            parameters = 1,
            binders = { bindString(0, id) }
        )
    }

    /** Rewrites one FTS row from non-sensitive metadata only; never reads sensitive fields. */
    private fun indexForSearch(record: DocumentRecord) {
        val activeDriver = driver ?: return
        deleteSearchIndexForId(record.id)
        if (record.id.startsWith("legacy:")) return
        val fields = runCatching { record.fieldsMap() }.getOrDefault(emptyMap())
        val issuer = SEARCH_ISSUER_KEYS.firstNotNullOfOrNull { key ->
            fields[key]?.takeIf { it.isNotBlank() }
        }.orEmpty()
        activeDriver.execute(
            identifier = null,
            sql = "INSERT INTO document_search_fts(documentId, displayTitle, issuer, category, " +
                "profileName, folderName, tags, typeText) VALUES (?, ?, ?, ?, ?, ?, ?, ?)",
            parameters = 8,
            binders = {
                bindString(0, record.id)
                bindString(1, record.displayTitle)
                bindString(2, issuer)
                bindString(3, record.category)
                bindString(4, record.profileId)
                bindString(5, record.folderName.orEmpty())
                bindString(6, parseSearchTags(record.tagsJson).joinToString(" "))
                bindString(7, buildSearchTypeText(record.qualifiedTypeId))
            }
        )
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
