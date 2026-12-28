package com.impactflowlabs.cardkeeper.data.repository

import com.impactflowlabs.cardkeeper.data.model.DocumentSearchMatch
import com.impactflowlabs.cardkeeper.data.model.SearchResult
import com.impactflowlabs.cardkeeper.util.formatDocumentTypeLabel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map

/** Maximum number of tokens accepted from one search box value. */
private const val MAX_FTS_TOKENS = 10
private const val MAX_FTS_TOKEN_LENGTH = 64
private val FTS_TOKEN_SEPARATOR = Regex("[^\\p{L}\\p{N}]+")

private fun formatCategoryLabel(category: String): String = when (category) {
    "finance" -> "Finance"
    "identity" -> "Identity"
    "travel" -> "Travel"
    "rewards" -> "Rewards"
    else -> category.replaceFirstChar { it.uppercase() }
}

/**
 * Converts free-text input into a safe FTS5 prefix query. Returns `null` when the query has
 * no usable token, so callers never pass raw user text to MATCH.
 */
fun buildFtsMatchQuery(rawQuery: String): String? {
    if (rawQuery.isBlank()) return null
    val parts = FTS_TOKEN_SEPARATOR.split(rawQuery.lowercase())
    val builder = StringBuilder(rawQuery.length + 16)
    var count = 0
    for (part in parts) {
        if (part.isEmpty()) continue
        if (count > 0) builder.append(' ')
        builder.append('"')
        if (part.length > MAX_FTS_TOKEN_LENGTH) {
            builder.append(part, 0, MAX_FTS_TOKEN_LENGTH)
        } else {
            builder.append(part)
        }
        builder.append("\"*")
        count++
        if (count >= MAX_FTS_TOKENS) break
    }
    return if (count == 0) null else builder.toString()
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
        return documentRecordRepository.searchFts(ftsQuery).map { matches ->
            val typeLabels = HashMap<String, Pair<String, String>>()
            matches.map { match -> match.toSearchResult(typeLabels) }
        }
    }

    private fun DocumentSearchMatch.toSearchResult(
        typeCache: MutableMap<String, Pair<String, String>>
    ): SearchResult {
        val (typeLabel, originalType) = typeCache.getOrPut(qualifiedTypeId) {
            formatDocumentTypeLabel(qualifiedTypeId, fallback = "Document") to
                qualifiedTypeId.substringAfter(':').uppercase()
        }
        val subtitle = if (folderName.isNullOrBlank()) typeLabel else "$typeLabel • $folderName"
        return SearchResult(
            id = id,
            title = displayTitle,
            subtitle = subtitle,
            type = formatCategoryLabel(category),
            originalType = originalType,
            logoUrl = frontImageRef,
            recordId = id,
            category = category
        )
    }
}
