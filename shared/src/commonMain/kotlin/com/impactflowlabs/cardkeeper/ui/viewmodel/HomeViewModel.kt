package com.impactflowlabs.cardkeeper.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.impactflowlabs.cardkeeper.data.model.DocumentRecord
import com.impactflowlabs.cardkeeper.data.model.isStandaloneRecord
import com.impactflowlabs.cardkeeper.data.repository.DocumentRecordRepository
import com.impactflowlabs.cardkeeper.util.DEFAULT_EXPIRING_SOON_DAYS
import com.impactflowlabs.cardkeeper.util.DateNormalizer
import com.impactflowlabs.cardkeeper.util.EXPIRY_FIELD_KEYS
import com.impactflowlabs.cardkeeper.util.expiringSoonWindowDays
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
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
 * Collects standalone document records expiring within `0..reminderWindowDays` of [today],
 * sorted by soonest expiry.
 */
fun findExpiringSoonItems(
    dynamicDocuments: List<DocumentRecord>,
    today: LocalDate = Clock.System.todayIn(TimeZone.currentSystemDefault()),
    reminderWindowDays: Int = DEFAULT_EXPIRING_SOON_DAYS
): List<ExpiringItem> {
    val windowDays = reminderWindowDays.coerceAtLeast(0)
    val result = mutableListOf<ExpiringItem>()
    dynamicDocuments
        .asSequence()
        .filter { it.isStandaloneRecord() }
        .forEach { doc ->
            val fields = runCatching { doc.fieldsMap() }.getOrDefault(emptyMap())
            val expiryDate = doc.expiryEpochMs
                ?.let { Instant.fromEpochMilliseconds(it).toLocalDateTime(TimeZone.UTC).date }
                ?: EXPIRY_FIELD_KEYS.firstNotNullOfOrNull { key ->
                    fields[key]?.takeIf { it.isNotBlank() }?.let(::parseExpiryDate)
                }
                ?: return@forEach
            val daysRemaining = today.daysUntil(expiryDate)
            if (daysRemaining in 0..windowDays) {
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

/** Maximum number of cards in the pinned "Active Trip" strip (KARDS-307). */
const val MAX_PINNED_DOCUMENTS: Int = 4

/** Snackbar copy shown when a user tries to pin more than [MAX_PINNED_DOCUMENTS]. */
const val PIN_LIMIT_MESSAGE: String = "You can pin up to 4 cards to Active Trip."

/**
 * Returns the standalone pinned cards for Home, capped at [MAX_PINNED_DOCUMENTS]
 * and ordered by title so the strip stays stable between snapshots.
 */
fun pinnedDocumentsForHome(documents: List<DocumentRecord>): List<DocumentRecord> =
    documents
        .asSequence()
        .filter { it.isStandaloneRecord() && it.isPinned }
        .sortedBy { it.displayTitle }
        .take(MAX_PINNED_DOCUMENTS)
        .toList()

/** One snapshot of Home data, so the card lists and the expiry banner never disagree. */
data class HomeUiState(
    val dynamicDocuments: List<DocumentRecord> = emptyList(),
    val expiringSoonItems: List<ExpiringItem> = emptyList(),
    val pinnedDocuments: List<DocumentRecord> = emptyList(),
    val expiringSoonWindowDays: Int = DEFAULT_EXPIRING_SOON_DAYS
)

class HomeViewModel(
    private val documentRecordRepository: DocumentRecordRepository,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    reminderDays: Flow<List<Int>> = flowOf(emptyList())
) : ViewModel() {

    val uiState: StateFlow<HomeUiState> =
        combine(documentRecordRepository.observeAll(), reminderDays) { records, reminders ->
            val dynamicDocuments = records.filter { it.isStandaloneRecord() }
            val windowDays = expiringSoonWindowDays(reminders)
            HomeUiState(
                dynamicDocuments = dynamicDocuments,
                expiringSoonItems = findExpiringSoonItems(
                    dynamicDocuments = dynamicDocuments,
                    reminderWindowDays = windowDays
                ),
                pinnedDocuments = pinnedDocumentsForHome(dynamicDocuments),
                expiringSoonWindowDays = windowDays
            )
        }
            .stateIn(viewModelScope, SharingStarted.Eagerly, HomeUiState())

    /**
     * Pins or unpins [record]. Returns `false` without writing when pinning would exceed the
     * [MAX_PINNED_DOCUMENTS] cap; unpinning is always allowed.
     */
    fun togglePin(record: DocumentRecord): Boolean {
        val pin = !record.isPinned
        if (pin && uiState.value.pinnedDocuments.size >= MAX_PINNED_DOCUMENTS) {
            return false
        }
        viewModelScope.launch {
            withContext(ioDispatcher) { documentRecordRepository.setPinned(record.id, pin) }
        }
        return true
    }
}
