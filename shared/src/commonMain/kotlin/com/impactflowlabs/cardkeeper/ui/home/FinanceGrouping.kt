package com.impactflowlabs.cardkeeper.ui.home

import com.impactflowlabs.cardkeeper.data.model.DocumentRecord
import com.impactflowlabs.cardkeeper.pack.ResolvedDocumentType

/**
 * Display groups for the Home Finance tab in canonical top-to-bottom order.
 */
enum class FinanceGroup(
    val key: String,
    val title: String
) {
    HEALTH_INSURANCE(
        key = "health_insurance",
        title = "Health Insurance"
    ),
    CREDIT_CARD(
        key = "credit_card",
        title = "Credit Cards"
    ),
    DEBIT_CARD(
        key = "debit_card",
        title = "Debit Cards"
    ),
    BANK_ACCOUNT(
        key = "bank_account",
        title = "Bank Accounts"
    ),
    OTHER(
        key = "other",
        title = "Other"
    )
}

/** Non-empty Finance section ready for rendering in a collapsible list. */
data class FinanceDocumentSection(
    val group: FinanceGroup,
    val documents: List<DocumentRecord>
)

/** Generic collapsible section used across all Home tabs. */
data class HomeDocumentSection(
    val key: String,
    val title: String,
    val documents: List<DocumentRecord>
)

private val INSURANCE_TYPE_SLUGS = setOf("health_insurance", "insurance_card", "insurance")
private val BANK_TYPE_SLUGS = setOf("bank_account", "cheque")
private val BANK_LEGACY_TYPES = setOf("BANK_ACCOUNT", "CHECKING", "SAVINGS")
private val CANONICAL_GROUP_ALIASES = mapOf(
    "drivers_license" to ("driver_license" to "Driver's License"),
    "driving_license" to ("driver_license" to "Driver's License"),
    "drivers_licence" to ("driver_license" to "Driver's License"),
    "driving_licence" to ("driver_license" to "Driver's License"),
    "driver_license" to ("driver_license" to "Driver's License"),
    "driver_licence" to ("driver_license" to "Driver's License")
)

/**
 * Classifies a Finance [record] into its [FinanceGroup], checking both `qualifiedTypeId`
 * and migrated `legacy_account_type` metadata so debit cards and bank accounts are grouped
 * accurately even when stored under `global:credit_card` or `global:cheque`.
 */
fun resolveFinanceGroup(record: DocumentRecord): FinanceGroup {
    val typeSlug = record.qualifiedTypeId.substringAfter(':', record.qualifiedTypeId).lowercase()
    val fields = runCatching { record.fieldsMap() }.getOrDefault(emptyMap())
    val legacyType = fields["legacy_account_type"]?.trim()?.uppercase().orEmpty()

    return when {
        typeSlug in INSURANCE_TYPE_SLUGS || legacyType == "INSURANCE" -> FinanceGroup.HEALTH_INSURANCE
        typeSlug == "debit_card" || legacyType == "DEBIT_CARD" -> FinanceGroup.DEBIT_CARD
        typeSlug in BANK_TYPE_SLUGS || legacyType in BANK_LEGACY_TYPES -> FinanceGroup.BANK_ACCOUNT
        typeSlug == "credit_card" || legacyType == "CREDIT_CARD" -> FinanceGroup.CREDIT_CARD
        else -> FinanceGroup.OTHER
    }
}

/**
 * Groups Finance [documents] in canonical order (`Health Insurance`, `Credit Cards`,
 * `Debit Cards`, `Bank Accounts`, `Other`), omitting empty groups.
 */
fun groupFinanceDocuments(documents: List<DocumentRecord>): List<FinanceDocumentSection> {
    if (documents.isEmpty()) return emptyList()
    val buckets = documents.groupBy(::resolveFinanceGroup)
    return FinanceGroup.entries.mapNotNull { group ->
        val items = buckets[group]?.takeIf { it.isNotEmpty() } ?: return@mapNotNull null
        FinanceDocumentSection(group = group, documents = items)
    }
}

/**
 * Groups [documents] for any Home tab category (`finance`, `identity`, `travel`, `rewards`).
 * - `finance` uses the canonical order (`Health Insurance`, `Credit Cards`, `Debit Cards`,
 *   `Bank Accounts`, `Other`).
 * - Other tabs group by localized document type name, merging identical display names across
 *   region packs (e.g. `global:rewards_card` and `in:rewards_card`) and sorting alphabetically.
 * Empty groups are omitted.
 */
fun groupTabDocuments(
    category: String,
    documents: List<DocumentRecord>,
    docTypesById: Map<String, ResolvedDocumentType> = emptyMap(),
    localeTag: String = "en"
): List<HomeDocumentSection> {
    if (documents.isEmpty()) return emptyList()
    if (category == "finance") {
        return groupFinanceDocuments(documents).map { section ->
            HomeDocumentSection(
                key = "finance:${section.group.key}",
                title = section.group.title,
                documents = section.documents
            )
        }
    }
    return documents
        .groupBy { doc -> resolveCanonicalGroupKey(doc, docTypesById[doc.qualifiedTypeId], localeTag) }
        .entries
        .map { (slug, items) ->
            val title = resolveGroupDisplayTitle(items, docTypesById, localeTag)
            HomeDocumentSection(
                key = "$category:$slug",
                title = title,
                documents = items
            )
        }
        .sortedBy { it.title.lowercase() }
}

private fun resolveCanonicalGroupKey(
    record: DocumentRecord,
    docType: ResolvedDocumentType?,
    localeTag: String
): String {
    val rawTypeSlug = record.qualifiedTypeId.substringAfter(':', record.qualifiedTypeId).lowercase()
    CANONICAL_GROUP_ALIASES[rawTypeSlug]?.let { return it.first }
    val title = docType?.localizedDisplayName(localeTag)?.trim()?.takeIf { it.isNotEmpty() }
        ?: humanizeSlug(rawTypeSlug)
    return normalizeGroupKey(title)
}

private fun resolveGroupDisplayTitle(
    items: List<DocumentRecord>,
    docTypesById: Map<String, ResolvedDocumentType>,
    localeTag: String
): String {
    items.firstNotNullOfOrNull { doc ->
        val rawTypeSlug = doc.qualifiedTypeId.substringAfter(':', doc.qualifiedTypeId).lowercase()
        CANONICAL_GROUP_ALIASES[rawTypeSlug]?.second
    }?.let { return it }
    return items
        .map { doc ->
            val rawTypeSlug = doc.qualifiedTypeId.substringAfter(':', doc.qualifiedTypeId).lowercase()
            docTypesById[doc.qualifiedTypeId]?.localizedDisplayName(localeTag)?.trim()?.takeIf { it.isNotEmpty() }
                ?: humanizeSlug(rawTypeSlug)
        }
        .distinct()
        .minByOrNull { it.lowercase() }
        ?: "Other"
}

private fun normalizeGroupKey(title: String): String {
    val tokens = title
        .lowercase()
        .replace("'", "")
        .replace("’", "")
        .replace(Regex("[^a-z0-9]+"), " ")
        .trim()
        .split(Regex("\\s+"))
        .filter { it.isNotEmpty() }
    if (tokens.isEmpty()) return "other"
    return tokens.joinToString("_") { token ->
        val standardized = token
            .replace("licence", "license")
            .replace("cheque", "check")
        if (standardized.length > 3 && standardized.endsWith('s') && !standardized.endsWith("ss")) {
            standardized.dropLast(1)
        } else {
            standardized
        }
    }
}

private fun humanizeSlug(rawSlug: String): String {
    val words = rawSlug.replace('_', ' ').trim()
    if (words.isEmpty()) return "Other"
    return words.split(Regex("\\s+")).joinToString(" ") { word ->
        word.replaceFirstChar { ch -> if (ch.isLowerCase()) ch.titlecase() else ch.toString() }
    }
}
