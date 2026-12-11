package com.impactflowlabs.cardkeeper.data.repository

import app.cash.sqldelight.coroutines.asFlow
import app.cash.sqldelight.coroutines.mapToList
import com.impactflowlabs.cardkeeper.SqlDelightDatabase
import com.impactflowlabs.cardkeeper.data.model.OrganizationAssignment
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

class OrganizationRepository(private val database: SqlDelightDatabase) {
    private val queries = database.organizationMetadataQueries
    private val json = Json { ignoreUnknownKeys = true }

    val allAssignments: Flow<List<OrganizationAssignment>> = queries.getAllOrganizationMetadata()
        .asFlow()
        .mapToList(Dispatchers.IO)
        .map { rows -> rows.map { row ->
            OrganizationAssignment(
                itemType = row.itemType,
                itemId = row.itemId.toInt(),
                folderName = row.folderName?.takeIf { it.isNotBlank() },
                tags = decodeTags(row.tags)
            )
        } }

    suspend fun getAssignment(itemType: String, itemId: Int): OrganizationAssignment? =
        queries.getOrganizationMetadata(itemType, itemId.toLong()).executeAsOneOrNull()?.let { row ->
            OrganizationAssignment(
                itemType = row.itemType,
                itemId = row.itemId.toInt(),
                folderName = row.folderName?.takeIf { it.isNotBlank() },
                tags = decodeTags(row.tags)
            )
        }

    suspend fun setAssignment(itemType: String, itemId: Int, folderName: String?, tags: List<String>) {
        val folder = folderName?.trim()?.takeIf { it.isNotBlank() }
        val normalizedTags = tags.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        if (folder == null && normalizedTags.isEmpty()) {
            queries.deleteOrganizationMetadata(itemType, itemId.toLong())
        } else {
            queries.upsertOrganizationMetadata(
                itemType = itemType,
                itemId = itemId.toLong(),
                folderName = folder,
                tags = json.encodeToString(normalizedTags)
            )
        }
    }

    suspend fun clear() {
        queries.clearOrganizationMetadata()
    }

    suspend fun replaceAssignments(assignments: List<OrganizationAssignment>) {
        database.transaction {
            queries.clearOrganizationMetadata()
            assignments.forEach { assignment ->
                val folder = assignment.folderName?.trim()?.takeIf { it.isNotBlank() }
                val tags = assignment.tags.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
                if (folder != null || tags.isNotEmpty()) {
                    queries.upsertOrganizationMetadata(
                        itemType = assignment.itemType,
                        itemId = assignment.itemId.toLong(),
                        folderName = folder,
                        tags = json.encodeToString(tags)
                    )
                }
            }
        }
    }

    suspend fun deleteAssignment(itemType: String, itemId: Int) {
        queries.deleteOrganizationMetadata(itemType, itemId.toLong())
    }

    private fun decodeTags(raw: String?): List<String> =
        if (raw.isNullOrBlank()) emptyList() else json.decodeFromString(raw)
}
