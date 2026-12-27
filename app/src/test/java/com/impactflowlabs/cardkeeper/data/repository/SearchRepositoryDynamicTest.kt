package com.impactflowlabs.cardkeeper.data.repository

import com.google.common.truth.Truth.assertThat
import com.impactflowlabs.cardkeeper.data.model.DocumentRecord
import com.impactflowlabs.cardkeeper.ui.search.matchesCategoryFilter
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test

class SearchRepositoryDynamicTest {

    private fun buildRepository(docs: List<DocumentRecord>): SearchRepository = SearchRepository(
        financialRepository = mockk {
            every { searchAccounts(any()) } returns flowOf(emptyList())
            every { allAccounts } returns flowOf(emptyList())
        },
        identityRepository = mockk {
            every { searchDocuments(any()) } returns flowOf(emptyList())
            every { allDocuments } returns flowOf(emptyList())
        },
        passportRepository = mockk {
            every { searchPassports(any()) } returns flowOf(emptyList())
            every { allPassports } returns flowOf(emptyList())
        },
        greenCardRepository = mockk {
            every { searchGreenCards(any()) } returns flowOf(emptyList())
            every { allGreenCards } returns flowOf(emptyList())
        },
        aadharCardRepository = mockk {
            every { searchAadharCards(any()) } returns flowOf(emptyList())
            every { allAadharCards } returns flowOf(emptyList())
        },
        rewardCardRepository = mockk {
            every { searchRewardCards(any()) } returns flowOf(emptyList())
            every { getAllRewardCards() } returns flowOf(emptyList())
        },
        giftCardRepository = mockk {
            every { searchGiftCards(any()) } returns flowOf(emptyList())
            every { getAllGiftCards() } returns flowOf(emptyList())
        },
        panCardRepository = mockk {
            every { searchPanCards(any()) } returns flowOf(emptyList())
            every { allPanCards } returns flowOf(emptyList())
        },
        customCardRepository = mockk {
            every { searchCustomCards(any()) } returns flowOf(emptyList())
            every { getAllCustomCards() } returns flowOf(emptyList())
        },
        documentRecordRepository = mockk {
            every { observeAll() } returns flowOf(docs)
        }
    )

    @Test
    fun `search matches dynamic metadata and decoded tags, skips legacy duplicates, and avoids sensitive fieldsJson`() = runTest {
        val dynamic = DocumentRecord(
            id = "doc:voter-42",
            qualifiedTypeId = "in:voter_id",
            packId = "in",
            category = "identity",
            displayTitle = "Voter ID (Mumbai)",
            fieldsJson = """{"epic_number":"SECRETXYZ999"}""",
            folderName = "Elections",
            tagsJson = """["civic"]""",
            createdAt = 1L,
            updatedAt = 2L
        )
        val legacyMirror = DocumentRecord(
            id = "legacy:pan:7",
            qualifiedTypeId = "in:pan",
            packId = "in",
            category = "identity",
            displayTitle = "Legacy Mirror Mumbai",
            fieldsJson = "{}",
            createdAt = 1L,
            updatedAt = 2L
        )
        val repo = buildRepository(listOf(dynamic, legacyMirror))

        val byTitle = repo.search("Mumbai").first()
        assertThat(byTitle).hasSize(1)
        assertThat(byTitle.single().recordId).isEqualTo("doc:voter-42")
        assertThat(byTitle.single().category).isEqualTo("identity")
        assertThat(matchesCategoryFilter(byTitle.single(), "Identity")).isTrue()
        assertThat(matchesCategoryFilter(byTitle.single(), "Finance")).isFalse()

        val byTag = repo.search("civic").first()
        assertThat(byTag.map { it.recordId }).containsExactly("doc:voter-42")

        val byRawJsonSyntax = repo.search("[\"civic\"]").first()
        assertThat(byRawJsonSyntax).isEmpty()

        val bySensitiveValue = repo.search("SECRETXYZ999").first()
        assertThat(bySensitiveValue).isEmpty()
    }
}
