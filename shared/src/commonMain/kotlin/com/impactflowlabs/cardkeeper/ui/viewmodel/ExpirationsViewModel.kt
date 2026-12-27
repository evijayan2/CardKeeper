package com.impactflowlabs.cardkeeper.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.impactflowlabs.cardkeeper.data.model.DocumentRecord
import com.impactflowlabs.cardkeeper.data.model.isStandaloneRecord
import com.impactflowlabs.cardkeeper.data.repository.DocumentRecordRepository
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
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
    EXPIRING_SOON, // 0-30 days
    EXPIRING_LATER // 31-90 days
}

data class DocumentExpiryItem(
    val id: Int,
    val title: String,
    val subtitle: String,
    val expiryDateStr: String,
    val daysRemaining: Int,
    val status: ExpiryStatus,
    val navigationRoute: String // e.g. "view_document/doc:123"
)

class ExpirationsViewModel(
    private val documentRecordRepository: DocumentRecordRepository
) : ViewModel() {

    val allExpirations: StateFlow<List<DocumentExpiryItem>> =
        documentRecordRepository.observeAll()
            .map { records ->
                buildDocumentExpiryItems(
                    records = records,
                    today = Clock.System.todayIn(TimeZone.currentSystemDefault())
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
    today: LocalDate
): List<DocumentExpiryItem> {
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
                daysRemaining <= 30 -> ExpiryStatus.EXPIRING_SOON
                daysRemaining <= 90 -> ExpiryStatus.EXPIRING_LATER
                else -> null // Omit documents far in the future (>90 days)
            } ?: return@forEach
            val typeLabel = record.qualifiedTypeId.substringAfter(':')
                .split('_')
                .filter { it.isNotBlank() }
                .joinToString(" ") { part -> part.replaceFirstChar { it.uppercase() } }
                .ifBlank { "Document" }
            items.add(
                DocumentExpiryItem(
                    id = record.id.hashCode(),
                    title = record.displayTitle,
                    subtitle = "$typeLabel • ${record.packId.uppercase()}",
                    expiryDateStr = expiryDate.toString(),
                    daysRemaining = daysRemaining,
                    status = status,
                    navigationRoute = "view_document/${record.id}"
                )
            )
        }
    return items.sortedBy { it.daysRemaining }
}
