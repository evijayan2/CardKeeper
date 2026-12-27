package com.impactflowlabs.cardkeeper.data.repository

import com.impactflowlabs.cardkeeper.data.model.SearchResult
import com.impactflowlabs.cardkeeper.data.model.isStandaloneRecord
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json

private val searchMetadataJson = Json { ignoreUnknownKeys = true }

private fun parseSearchTags(tagsJson: String?): List<String> {
    val raw = tagsJson?.takeIf { it.isNotBlank() } ?: return emptyList()
    return runCatching { searchMetadataJson.decodeFromString<List<String>>(raw) }
        .getOrDefault(emptyList())
        .filter { it.isNotBlank() }
}

/**
 * Searches standalone new-format `document_records` by metadata only (title, type id,
 * category, pack, folder, and decoded tags). Field values are never inspected.
 */
class SearchRepository(
    private val documentRecordRepository: DocumentRecordRepository
) {
    fun search(query: String): Flow<List<SearchResult>> {
        val lowerQuery = query.lowercase().trim()
        if (lowerQuery.isBlank()) return documentRecordRepository.observeAll().map { emptyList() }
        return documentRecordRepository.observeAll().map { records ->
            records
                .filter { it.isStandaloneRecord() }
                .filter { matchesDynamicQuery(it, lowerQuery) }
                .map { it.toSearchResult() }
                .sortedBy { it.title }
        }
    }

    private fun matchesDynamicQuery(record: com.impactflowlabs.cardkeeper.data.model.DocumentRecord, lowerQuery: String): Boolean {
        val normalizedType = record.qualifiedTypeId
            .lowercase()
            .replace(':', ' ')
            .replace('_', ' ')
        val normalizedQuery = lowerQuery.replace('_', ' ')
        val typeMatches = normalizedType.contains(normalizedQuery) ||
            (lowerQuery.contains("aadhar") && normalizedType.contains("aadhaar")) ||
            (lowerQuery == "gc" && normalizedType.contains("green card"))
        return record.displayTitle.lowercase().contains(lowerQuery) ||
            record.qualifiedTypeId.lowercase().contains(lowerQuery) ||
            typeMatches ||
            record.category.lowercase().contains(lowerQuery) ||
            record.packId.lowercase().contains(lowerQuery) ||
            record.folderName?.lowercase()?.contains(lowerQuery) == true ||
            parseSearchTags(record.tagsJson).any { it.lowercase().contains(lowerQuery) }
    }

    private fun com.impactflowlabs.cardkeeper.data.model.DocumentRecord.toSearchResult(): SearchResult {
        val typeSlug = qualifiedTypeId.substringAfter(':')
        val typeLabel = typeSlug
            .split('_')
            .filter { it.isNotBlank() }
            .joinToString(" ") { part -> part.replaceFirstChar { it.uppercase() } }
            .ifBlank { "Document" }
        val categoryLabel = category.replaceFirstChar { it.uppercase() }
        return SearchResult(
            id = id.hashCode(),
            title = displayTitle,
            subtitle = listOfNotNull(
                typeLabel,
                folderName?.takeIf { it.isNotBlank() }
            ).joinToString(" • "),
            type = categoryLabel,
            originalType = typeSlug.uppercase(),
            logoUrl = frontImageRef,
            recordId = id,
            category = category
        )
    }
}
