package com.impactflowlabs.cardkeeper.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.impactflowlabs.cardkeeper.data.model.DocumentRecord
import com.impactflowlabs.cardkeeper.data.model.isStandaloneRecord
import com.impactflowlabs.cardkeeper.data.repository.DocumentRecordRepository
import com.impactflowlabs.cardkeeper.util.DEFAULT_EXPIRING_SOON_DAYS
import com.impactflowlabs.cardkeeper.util.DEFAULT_EXPIRY_LATER_DAYS
import com.impactflowlabs.cardkeeper.ui.home.buildDynamicListText
import com.impactflowlabs.cardkeeper.util.expiringSoonWindowDays
import com.impactflowlabs.cardkeeper.util.formatDocumentTypeLabel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.datetime.Clock
import kotlinx.datetime.Instant
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.daysUntil
import kotlinx.datetime.toLocalDateTime
import kotlinx.datetime.todayIn

enum class ExpiryStatus {
    EXPIRED,
    EXPIRING_SOON, // 0..soonWindowDays (user reminder lead time, minimum 30)
    EXPIRING_LATER // beyond the soon window, up to 90 days
}

data class DocumentExpiryItem(
    val id: String,
    val title: String,
    val subtitle: String,
    val expiryDateStr: String,
    val daysRemaining: Int,
    val status: ExpiryStatus,
    val navigationRoute: String, // e.g. "view_document/doc:123"
    val titleAccessory: String? = null
)

class ExpirationsViewModel(
    private val documentRecordRepository: DocumentRecordRepository,
    reminderDays: Flow<List<Int>> = flowOf(emptyList())
) : ViewModel() {

    val allExpirations: StateFlow<List<DocumentExpiryItem>> =
        combine(documentRecordRepository.observeAll(), reminderDays) { records, reminders ->
            buildDocumentExpiryItems(
                records = records,
                today = Clock.System.todayIn(TimeZone.currentSystemDefault()),
                soonWindowDays = expiringSoonWindowDays(reminders)
            )
        }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5_000),
                initialValue = emptyList()
            )
}

internal fun buildDocumentExpiryItems(
    records: List<DocumentRecord>,
    today: LocalDate,
    soonWindowDays: Int = DEFAULT_EXPIRING_SOON_DAYS
): List<DocumentExpiryItem> {
    val soonWindow = soonWindowDays.coerceAtLeast(0)
    val laterWindow = maxOf(DEFAULT_EXPIRY_LATER_DAYS, soonWindow)
    val items = mutableListOf<DocumentExpiryItem>()
    records
        .asSequence()
        .filter { it.isStandaloneRecord() }
        .forEach { record ->
            val expiryEpochMs = record.expiryEpochMs ?: return@forEach
            val expiryDate = Instant.fromEpochMilliseconds(expiryEpochMs)
                .toLocalDateTime(TimeZone.UTC)
                .date
            val daysRemaining = today.daysUntil(expiryDate)
            val status = when {
                daysRemaining < 0 -> ExpiryStatus.EXPIRED
                daysRemaining <= soonWindow -> ExpiryStatus.EXPIRING_SOON
                daysRemaining <= laterWindow -> ExpiryStatus.EXPIRING_LATER
                else -> null // Omit documents far in the future (>90 days)
            } ?: return@forEach
            val typeLabel = formatDocumentTypeLabel(record.qualifiedTypeId, fallback = "Document")
            // Reuse the Home list formatting instead of the raw "Type (Name)" displayTitle:
            // issuer/holder as the heading, account label trailing in smaller type, and the
            // holder + number line alongside the document type.
            val listText = buildDynamicListText(record, docType = null)
            val details = listText.subtitle?.takeIf { !it.equals(listText.title, ignoreCase = true) }
            val subtitle = listOfNotNull(typeLabel, details)
                .distinctBy { it.lowercase() }
                .joinToString(" • ")
                .ifBlank { "$typeLabel • ${record.packId.uppercase()}" }
            items.add(
                DocumentExpiryItem(
                    id = record.id,
                    title = listText.title,
                    titleAccessory = listText.titleAccessory,
                    subtitle = subtitle,
                    expiryDateStr = expiryDate.toString(),
                    daysRemaining = daysRemaining,
                    status = status,
                    navigationRoute = "view_document/${record.id}"
                )
            )
        }
    return items.sortedBy { it.daysRemaining }
}
