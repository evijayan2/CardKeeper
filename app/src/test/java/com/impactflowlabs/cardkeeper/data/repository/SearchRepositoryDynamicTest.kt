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
        documentRecordRepository = mockk {
            every { observeAll() } returns flowOf(docs)
        }
    )

    @Test
    fun `search matches dynamic metadata and decoded tags, skips legacy mirrors, and avoids sensitive fieldsJson`() = runTest {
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

        val byTypeAlias = repo.search("aadhar").first()
        assertThat(byTypeAlias).isEmpty()

        val byRawJsonSyntax = repo.search("[\"civic\"]").first()
        assertThat(byRawJsonSyntax).isEmpty()

        val bySensitiveValue = repo.search("SECRETXYZ999").first()
        assertThat(bySensitiveValue).isEmpty()
    }

    @Test
    fun `search finds migrated records by type synonyms and normalized type names`() = runTest {
        val aadhaar = DocumentRecord(
            id = "migrated:aadhaar:4",
            qualifiedTypeId = "in:aadhaar",
            packId = "in",
            category = "identity",
            displayTitle = "Asha",
            fieldsJson = "{}",
            createdAt = 1L,
            updatedAt = 1L
        )
        val globalEntry = DocumentRecord(
            id = "doc:ge-1",
            qualifiedTypeId = "us:global_entry",
            packId = "us",
            category = "travel",
            displayTitle = "Global Entry",
            fieldsJson = "{}",
            createdAt = 1L,
            updatedAt = 1L
        )
        val repo = buildRepository(listOf(aadhaar, globalEntry))

        assertThat(repo.search("aadhar").first().map { it.recordId })
            .containsExactly("migrated:aadhaar:4")
        assertThat(repo.search("global entry").first().map { it.recordId })
            .containsExactly("doc:ge-1")
        assertThat(repo.search("travel").first().map { it.recordId })
            .containsExactly("doc:ge-1")
    }
}
