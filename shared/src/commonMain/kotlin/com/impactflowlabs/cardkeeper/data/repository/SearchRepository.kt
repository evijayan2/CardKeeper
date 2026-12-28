package com.impactflowlabs.cardkeeper.data.repository

import com.impactflowlabs.cardkeeper.data.model.SearchResult
import com.impactflowlabs.cardkeeper.data.model.isStandaloneRecord
import com.impactflowlabs.cardkeeper.util.formatDocumentTypeLabel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map

/** Maximum number of tokens accepted from one search box value. */
private const val MAX_FTS_TOKENS = 10
private const val MAX_FTS_TOKEN_LENGTH = 64

/**
 * Converts free-text input into a safe FTS5 prefix query. Returns `null` when the query has
 * no usable token, so callers never pass raw user text to MATCH.
 */
fun buildFtsMatchQuery(rawQuery: String): String? {
    val tokens = rawQuery
        .lowercase()
        .split(Regex("[^\\p{L}\\p{N}]+"))
        .asSequence()
        .map { it.take(MAX_FTS_TOKEN_LENGTH) }
        .filter { it.isNotBlank() }
        .take(MAX_FTS_TOKENS)
        .toList()
    if (tokens.isEmpty()) return null
    return tokens.joinToString(" ") { token -> "\"$token\"*" }
}

/**
 * Searches standalone new-format `document_records` through the KARDS-308 zero-PII FTS5
 * index. Only title, issuer, category, profile, folder, tags, and type text are indexed;
 * sensitive field values are never stored in the index.
 */
class SearchRepository(
    private val documentRecordRepository: DocumentRecordRepository
) {
    fun search(query: String): Flow<List<SearchResult>> {
        val ftsQuery = buildFtsMatchQuery(query) ?: return flowOf(emptyList())
        return documentRecordRepository.searchFts(ftsQuery).map { records ->
            records
                .filter { it.isStandaloneRecord() }
                .map { it.toSearchResult() }
                .sortedBy { it.title }
        }
    }

    private fun com.impactflowlabs.cardkeeper.data.model.DocumentRecord.toSearchResult(): SearchResult {
        val typeSlug = qualifiedTypeId.substringAfter(':')
        val typeLabel = formatDocumentTypeLabel(qualifiedTypeId, fallback = "Document")
        val categoryLabel = category.replaceFirstChar { it.uppercase() }
        return SearchResult(
            id = id,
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
