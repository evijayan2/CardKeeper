package com.impactflowlabs.cardkeeper.ui.viewmodel

import app.cash.turbine.test
import com.google.common.truth.Truth.assertThat
import com.impactflowlabs.cardkeeper.data.model.DocumentRecord
import com.impactflowlabs.cardkeeper.data.repository.DocumentRecordRepository
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.datetime.Clock
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.plus
import kotlinx.datetime.todayIn
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

@ExperimentalCoroutinesApi
class HomeViewModelTest {

    @BeforeEach
    fun setup() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
    }

    private fun record(
        id: String,
        title: String = "Document",
        category: String = "travel",
        qualifiedTypeId: String = "global:passport",
        expiryEpochMs: Long? = null,
        fieldsJson: String = "{}",
        isPinned: Boolean = false
    ) = DocumentRecord(
        id = id,
        qualifiedTypeId = qualifiedTypeId,
        packId = qualifiedTypeId.substringBefore(':'),
        category = category,
        displayTitle = title,
        fieldsJson = fieldsJson,
        expiryEpochMs = expiryEpochMs,
        isPinned = isPinned,
        createdAt = 1L,
        updatedAt = 1L
    )

    @Test
    fun `uiState emits standalone records and filters legacy mirrors`() = runTest {
        val dynamic = record("doc:1", "Passport")
        val migrated = record("migrated:financial:2", "Card", "finance", "global:credit_card")
        val legacyMirror = record("legacy:financial:2", "Legacy Mirror", "finance", "global:credit_card")
        val repository: DocumentRecordRepository = mockk {
            every { observeAll() } returns flowOf(listOf(dynamic, migrated, legacyMirror))
        }

        val viewModel = HomeViewModel(repository)

        viewModel.uiState.test {
            assertThat(awaitItem().dynamicDocuments).containsExactly(dynamic, migrated).inOrder()
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `parseExpiryDate handles MM_yy end of month, standard formats, and invalid strings`() {
        assertThat(parseExpiryDate("02/26")).isEqualTo(LocalDate(2026, 2, 28))
        assertThat(parseExpiryDate("02/24")).isEqualTo(LocalDate(2024, 2, 29)) // leap year
        assertThat(parseExpiryDate("12/26")).isEqualTo(LocalDate(2026, 12, 31))
        assertThat(parseExpiryDate("2026-07-15")).isEqualTo(LocalDate(2026, 7, 15))
        assertThat(parseExpiryDate("07/15/2026")).isEqualTo(LocalDate(2026, 7, 15))
        assertThat(parseExpiryDate("15 Jul 2026")).isEqualTo(LocalDate(2026, 7, 15))
        assertThat(parseExpiryDate(null)).isNull()
        assertThat(parseExpiryDate("")).isNull()
        assertThat(parseExpiryDate("   ")).isNull()
        assertThat(parseExpiryDate("13/26")).isNull()
        assertThat(parseExpiryDate("not-a-date")).isNull()
    }

    @Test
    fun `findExpiringSoonItems includes dynamic records 0 to 30 days sorted and excludes past or far future`() {
        val today = LocalDate(2026, 6, 1)
        val passport = record(
            id = "migrated:passport:1",
            title = "Migrated Passport",
            expiryEpochMs = LocalDate(2026, 6, 11).atStartOfDayIn(TimeZone.UTC).toEpochMilliseconds()
        )
        val insurance = record(
            id = "migrated:insurance:2",
            title = "Migrated Insurance",
            category = "finance",
            qualifiedTypeId = "us:health_insurance",
            fieldsJson = DocumentRecord.encodeFields(mapOf("expiry_date" to "2026-06-21"))
        )
        val expiresToday = record(
            id = "migrated:financial:4",
            title = "Expires Today",
            category = "finance",
            qualifiedTypeId = "global:credit_card",
            expiryEpochMs = LocalDate(2026, 6, 1).atStartOfDayIn(TimeZone.UTC).toEpochMilliseconds()
        )
        val expired = record(
            id = "migrated:passport:3",
            title = "Expired",
            expiryEpochMs = LocalDate(2026, 5, 31).atStartOfDayIn(TimeZone.UTC).toEpochMilliseconds()
        )
        val farFuture = record(
            id = "migrated:passport:5",
            title = "Far Future",
            expiryEpochMs = LocalDate(2026, 7, 2).atStartOfDayIn(TimeZone.UTC).toEpochMilliseconds()
        )
        val legacyMirror = record(
            id = "legacy:passport:9",
            title = "Legacy Mirror",
            expiryEpochMs = LocalDate(2026, 6, 3).atStartOfDayIn(TimeZone.UTC).toEpochMilliseconds()
        )

        val result = findExpiringSoonItems(
            dynamicDocuments = listOf(insurance, expired, passport, farFuture, legacyMirror, expiresToday),
            today = today
        )

        assertThat(result).containsExactly(
            ExpiringItem(title = "Expires Today", daysRemaining = 0, documentId = "migrated:financial:4"),
            ExpiringItem(title = "Migrated Passport", daysRemaining = 10, documentId = "migrated:passport:1"),
            ExpiringItem(title = "Migrated Insurance", daysRemaining = 20, documentId = "migrated:insurance:2")
        ).inOrder()
    }

    @Test
    fun `expiring soon window extends to the user's first reminder day and surfaces banner items`() = runTest {
        val today = LocalDate(2026, 6, 1)
        val in34Days = record(
            id = "doc:card34",
            title = "Credit Card (John Doe)",
            category = "finance",
            qualifiedTypeId = "global:credit_card",
            expiryEpochMs = LocalDate(2026, 7, 5).atStartOfDayIn(TimeZone.UTC).toEpochMilliseconds()
        )
        val in45Days = record(
            id = "doc:passport45",
            title = "Passport",
            expiryEpochMs = LocalDate(2026, 7, 16).atStartOfDayIn(TimeZone.UTC).toEpochMilliseconds()
        )

        val result = findExpiringSoonItems(
            dynamicDocuments = listOf(in34Days, in45Days),
            today = today,
            reminderWindowDays = 40
        )
        assertThat(result).containsExactly(
            ExpiringItem(title = "Credit Card (John Doe)", daysRemaining = 34, documentId = "doc:card34")
        )

        val clockToday = Clock.System.todayIn(TimeZone.currentSystemDefault())
        val cardIn34 = record(
            id = "doc:card34",
            title = "Credit Card (John Doe)",
            category = "finance",
            qualifiedTypeId = "global:credit_card",
            expiryEpochMs = clockToday.plus(DatePeriod(days = 34)).atStartOfDayIn(TimeZone.UTC).toEpochMilliseconds()
        )
        val repository: DocumentRecordRepository = mockk {
            every { observeAll() } returns flowOf(listOf(cardIn34))
        }
        val viewModel = HomeViewModel(
            documentRecordRepository = repository,
            ioDispatcher = UnconfinedTestDispatcher(testScheduler),
            reminderDays = flowOf(listOf(40, 11, 1))
        )

        viewModel.uiState.test {
            val state = awaitItem()
            assertThat(state.expiringSoonWindowDays).isEqualTo(40)
            assertThat(state.expiringSoonItems.map { it.documentId }).contains("doc:card34")
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `uiState emits sorted expiring dynamic records`() = runTest {
        val today = Clock.System.todayIn(TimeZone.currentSystemDefault())
        val in5Days = record(
            id = "migrated:insurance:10",
            title = "Aetna",
            category = "finance",
            qualifiedTypeId = "us:health_insurance",
            expiryEpochMs = today.plus(DatePeriod(days = 5)).atStartOfDayIn(TimeZone.UTC).toEpochMilliseconds()
        )
        val in20Days = record(
            id = "migrated:passport:20",
            title = "Passport",
            expiryEpochMs = today.plus(DatePeriod(days = 20)).atStartOfDayIn(TimeZone.UTC).toEpochMilliseconds()
        )
        val farAway = record(
            id = "doc:far",
            title = "Far",
            expiryEpochMs = today.plus(DatePeriod(days = 90)).atStartOfDayIn(TimeZone.UTC).toEpochMilliseconds()
        )
        val repository: DocumentRecordRepository = mockk {
            every { observeAll() } returns flowOf(listOf(in20Days, farAway, in5Days))
        }

        val viewModel = HomeViewModel(repository)

        viewModel.uiState.test {
            assertThat(awaitItem().expiringSoonItems).containsExactly(
                ExpiringItem(title = "Aetna", daysRemaining = 5, documentId = "migrated:insurance:10"),
                ExpiringItem(title = "Passport", daysRemaining = 20, documentId = "migrated:passport:20")
            ).inOrder()
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `pinned documents are standalone, sorted by title, and capped at four`() {
        val pinned = (1..5).map { index ->
            record("doc:$index", title = "Pinned $index", isPinned = true)
        }
        val legacyPinned = record("legacy:passport:1", title = "Legacy", isPinned = true)
        val unpinned = record("doc:6", title = "Unpinned")

        val result = pinnedDocumentsForHome(pinned + legacyPinned + unpinned)

        assertThat(result.map { it.id }).containsExactly("doc:1", "doc:2", "doc:3", "doc:4").inOrder()
    }

    @Test
    fun `uiState exposes pinned documents from the repository flow`() = runTest {
        val pinned = record("doc:1", title = "Passport", isPinned = true)
        val repository: DocumentRecordRepository = mockk {
            every { observeAll() } returns flowOf(listOf(pinned))
        }

        val viewModel = HomeViewModel(repository)

        viewModel.uiState.test {
            assertThat(awaitItem().pinnedDocuments).containsExactly(pinned)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `togglePin writes the new state and rejects a fifth pinned card`() = runTest {
        val pinned = (1..4).map { index ->
            record("doc:$index", title = "Pinned $index", isPinned = true)
        }
        val candidate = record("doc:5", title = "Candidate")
        val repository: DocumentRecordRepository = mockk {
            every { observeAll() } returns flowOf(pinned + candidate)
            every { setPinned(any(), any()) } returns Unit
        }
        val viewModel = HomeViewModel(repository, UnconfinedTestDispatcher(testScheduler))

        viewModel.uiState.test {
            assertThat(awaitItem().pinnedDocuments).hasSize(4)
            assertThat(viewModel.togglePin(candidate)).isFalse()
            assertThat(viewModel.togglePin(pinned.first())).isTrue()
            cancelAndIgnoreRemainingEvents()
        }

        verify(exactly = 0) { repository.setPinned(candidate.id, true) }
        verify(exactly = 1) { repository.setPinned(pinned.first().id, false) }
    }

    @Test
    fun `pro users can pin up to ten cards and eleventh is rejected`() = runTest {
        val pinned = (1..9).map { index ->
            record("doc:$index", title = "Pinned ${index.toString().padStart(2, '0')}", isPinned = true)
        }
        val tenth = record("doc:10", title = "Card 10")
        val eleventh = record("doc:11", title = "Card 11")
        val repository: DocumentRecordRepository = mockk {
            every { observeAll() } returns flowOf(pinned + tenth + eleventh)
            every { setPinned(any(), any()) } returns Unit
        }
        val viewModel = HomeViewModel(
            documentRecordRepository = repository,
            ioDispatcher = UnconfinedTestDispatcher(testScheduler),
            isPro = flowOf(true)
        )

        viewModel.uiState.test {
            assertThat(awaitItem().pinnedDocuments).hasSize(9)
            assertThat(viewModel.togglePin(tenth, isPro = true)).isTrue()
            assertThat(viewModel.togglePin(eleventh, isPro = true)).isFalse()
            cancelAndIgnoreRemainingEvents()
        }

        verify(exactly = 1) { repository.setPinned(tenth.id, true) }
        verify(exactly = 0) { repository.setPinned(eleventh.id, true) }
    }

    @Test
    fun `rapid double pin when three are pinned blocks fifth before db re-emits`() = runTest {
        val pinned = (1..3).map { index ->
            record("doc:$index", title = "Pinned $index", isPinned = true)
        }
        val fourth = record("doc:4", title = "Card 4")
        val fifth = record("doc:5", title = "Card 5")
        val repository: DocumentRecordRepository = mockk {
            every { observeAll() } returns flowOf(pinned + fourth + fifth)
            every { setPinned(any(), any()) } returns Unit
        }
        val viewModel = HomeViewModel(repository, kotlinx.coroutines.test.StandardTestDispatcher(testScheduler))

        viewModel.uiState.test {
            assertThat(awaitItem().pinnedDocuments).hasSize(3)
            assertThat(viewModel.togglePin(fourth)).isTrue()
            assertThat(viewModel.togglePin(fifth)).isFalse()
            cancelAndIgnoreRemainingEvents()
        }

        verify(exactly = 0) { repository.setPinned(fifth.id, true) }
    }

    @Test
    fun `rapid double tap on same stale record toggles pin then unpin`() = runTest {
        val card = record("doc:1", title = "Passport", isPinned = false)
        val repository: DocumentRecordRepository = mockk {
            every { observeAll() } returns flowOf(listOf(card))
            every { setPinned(any(), any()) } returns Unit
        }
        val viewModel = HomeViewModel(repository, UnconfinedTestDispatcher(testScheduler))

        viewModel.uiState.test {
            assertThat(awaitItem().pinnedDocuments).isEmpty()
            // Both calls pass the same stale snapshot (isPinned = false).
            assertThat(viewModel.togglePin(card)).isTrue()
            assertThat(viewModel.togglePin(card)).isTrue()
            cancelAndIgnoreRemainingEvents()
        }

        verify(exactly = 1) { repository.setPinned(card.id, true) }
        verify(exactly = 1) { repository.setPinned(card.id, false) }
    }

    @Test
    fun `togglePin reports database failure without crashing and clears pending state`() = runTest {
        val pinned = (1..3).map { index ->
            record("doc:$index", title = "Pinned $index", isPinned = true)
        }
        val candidate = record("doc:4", title = "Candidate")
        val fifth = record("doc:5", title = "Fifth")
        val statuses = mutableListOf<Pair<String, Boolean>>()
        val repository: DocumentRecordRepository = mockk {
            every { observeAll() } returns flowOf(pinned + candidate + fifth)
            every { setPinned(candidate.id, true) } throws IllegalStateException("disk full")
            every { setPinned(fifth.id, true) } returns Unit
        }
        val viewModel = HomeViewModel(
            documentRecordRepository = repository,
            ioDispatcher = UnconfinedTestDispatcher(testScheduler),
            onPinStatus = { step, ok -> statuses.add(step to ok) }
        )

        viewModel.pinErrors.test {
            viewModel.uiState.test {
                assertThat(awaitItem().pinnedDocuments).hasSize(3)
                assertThat(viewModel.togglePin(candidate)).isTrue()
                // Pending pin for candidate must have rolled back after the failed write.
                assertThat(viewModel.togglePin(fifth)).isTrue()
                cancelAndIgnoreRemainingEvents()
            }
            assertThat(awaitItem()).isEqualTo(PIN_UPDATE_FAILED_MESSAGE)
            cancelAndIgnoreRemainingEvents()
        }

        assertThat(statuses).containsExactly("toggle_pin" to false)
        verify(exactly = 1) { repository.setPinned(fifth.id, true) }
    }
}
