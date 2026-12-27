package com.impactflowlabs.cardkeeper.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.impactflowlabs.cardkeeper.data.model.DocumentRecord
import com.impactflowlabs.cardkeeper.data.model.isStandaloneRecord
import com.impactflowlabs.cardkeeper.data.repository.DocumentRecordRepository
import com.impactflowlabs.cardkeeper.util.DateNormalizer
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.datetime.Clock
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.Instant
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.daysUntil
import kotlinx.datetime.minus
import kotlinx.datetime.toLocalDateTime
import kotlinx.datetime.todayIn

data class ExpiringItem(
    val id: Int = 0,
    val title: String,
    val daysRemaining: Int,
    val documentId: String
)

private val MONTH_YEAR_REGEX = Regex("""\d{1,2}/\d{2}""")

/**
 * Parses `MM/yy` (end of month) or any [DateNormalizer.parseStrict] date format into a [LocalDate].
 * Returns `null` for blank, null, or invalid date strings without throwing.
 */
fun parseExpiryDate(expiryDateStr: String?): LocalDate? {
    if (expiryDateStr.isNullOrBlank()) return null
    val trimmed = expiryDateStr.trim()
    return try {
        if (MONTH_YEAR_REGEX.matches(trimmed)) {
            val parts = trimmed.split("/")
            val month = parts[0].toIntOrNull() ?: return null
            if (month !in 1..12) return null
            val year = 2000 + (parts[1].toIntOrNull() ?: return null)
            val nextMonth = if (month == 12) 1 else month + 1
            val nextMonthYear = if (month == 12) year + 1 else year
            LocalDate(nextMonthYear, nextMonth, 1).minus(DatePeriod(days = 1))
        } else {
            runCatching { LocalDate.parse(trimmed) }.getOrNull()
                ?: DateNormalizer.parseStrict(trimmed)
        }
    } catch (_: Exception) {
        null
    }
}

/**
 * Collects standalone document records expiring within `0..30` days of [today],
 * sorted by soonest expiry.
 */
fun findExpiringSoonItems(
    dynamicDocuments: List<DocumentRecord>,
    today: LocalDate = Clock.System.todayIn(TimeZone.currentSystemDefault())
): List<ExpiringItem> {
    val result = mutableListOf<ExpiringItem>()
    dynamicDocuments
        .asSequence()
        .filter { it.isStandaloneRecord() }
        .forEach { doc ->
            val fields = runCatching { doc.fieldsMap() }.getOrDefault(emptyMap())
            val expiryDate = doc.expiryEpochMs
                ?.let { Instant.fromEpochMilliseconds(it).toLocalDateTime(TimeZone.UTC).date }
                ?: listOf(
                    "expiry_date",
                    "date_of_expiry",
                    "valid_until",
                    "valid_till",
                    "valid_to",
                    "valid_through"
                ).firstNotNullOfOrNull { key ->
                    fields[key]?.takeIf { it.isNotBlank() }?.let(::parseExpiryDate)
                }
                ?: return@forEach
            val daysRemaining = today.daysUntil(expiryDate)
            if (daysRemaining in 0..30) {
                result.add(
                    ExpiringItem(
                        title = doc.displayTitle,
                        daysRemaining = daysRemaining,
                        documentId = doc.id
                    )
                )
            }
        }
    return result.sortedBy { it.daysRemaining }
}

fun matchesOrganizationFilter(
    assignments: List<com.impactflowlabs.cardkeeper.data.model.OrganizationAssignment>,
    itemType: String,
    itemId: Int,
    folderName: String?,
    tagName: String?
): Boolean {
    val assignment = assignments.firstOrNull { it.itemType == itemType && it.itemId == itemId }
    val folderMatches = folderName == null || assignment?.folderName == folderName
    val tagMatches = tagName == null || assignment?.tags?.contains(tagName) == true
    return folderMatches && tagMatches
}

class HomeViewModel(
    documentRecordRepository: DocumentRecordRepository
) : ViewModel() {

    /** Standalone new-format document records shown across the Home tabs. */
    val dynamicDocuments: StateFlow<List<DocumentRecord>> =
        documentRecordRepository.observeAll()
            .map { records -> records.filter { it.isStandaloneRecord() } }
            .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val expiringSoonItems: StateFlow<List<ExpiringItem>> =
        documentRecordRepository.observeAll()
            .map { records -> findExpiringSoonItems(records.filter { it.isStandaloneRecord() }) }
            .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
}
