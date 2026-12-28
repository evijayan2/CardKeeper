package com.impactflowlabs.cardkeeper.data.repository

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import com.google.common.truth.Truth.assertThat
import com.impactflowlabs.cardkeeper.SqlDelightDatabase
import com.impactflowlabs.cardkeeper.data.model.DocumentRecord
import com.impactflowlabs.cardkeeper.ui.search.matchesCategoryFilter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test

/** KARDS-308 end-to-end FTS5 search checks against an in-memory SQLite database. */
class SearchRepositoryDynamicTest {

    private fun newDatabase(): Pair<SqlDelightDatabase, DocumentRecordRepository> {
        val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
        SqlDelightDatabase.Schema.create(driver)
        val database = SqlDelightDatabase(driver)
        return database to DocumentRecordRepository(database.documentRecordQueries, driver)
    }

    private fun record(
        id: String,
        title: String,
        typeId: String = "global:credit_card",
        category: String = "finance",
        fieldsJson: String = "{}",
        folderName: String? = null,
        tagsJson: String? = null,
        profileId: String = "self"
    ) = DocumentRecord(
        id = id,
        profileId = profileId,
        qualifiedTypeId = typeId,
        packId = typeId.substringBefore(':'),
        category = category,
        displayTitle = title,
        fieldsJson = fieldsJson,
        folderName = folderName,
        tagsJson = tagsJson,
        createdAt = 1L,
        updatedAt = 2L
    )

    @Test
    fun `search matches metadata, tags, issuer and type text but never sensitive values`() = runTest {
        val dynamic = record(
            id = "doc:voter-42",
            title = "Voter ID (Mumbai)",
            typeId = "in:voter_id",
            category = "identity",
            fieldsJson = """{"epic_number":"SECRETXYZ999"}""",
            folderName = "Elections",
            tagsJson = """["civic"]"""
        )
        val legacyMirror = record(
            id = "legacy:pan:7",
            title = "Legacy Mirror Mumbai",
            typeId = "in:pan",
            category = "identity"
        )
        val creditCard = record(
            id = "doc:card-1",
            title = "Travel Card",
            fieldsJson = """{"issuer":"Chase","card_number":"4111111111111111"}"""
        )
        val repo = SearchRepository(newDatabase().second.apply {
            upsert(dynamic)
            upsert(legacyMirror)
            upsert(creditCard)
        })

        val byTitle = repo.search("Mumbai").first()
        assertThat(byTitle.map { it.recordId }).containsExactly("doc:voter-42")
        assertThat(byTitle.single().category).isEqualTo("identity")
        assertThat(matchesCategoryFilter(byTitle.single(), "Identity")).isTrue()
        assertThat(matchesCategoryFilter(byTitle.single(), "Finance")).isFalse()

        assertThat(repo.search("civic").first().map { it.recordId }).containsExactly("doc:voter-42")
        assertThat(repo.search("elections").first().map { it.recordId }).containsExactly("doc:voter-42")
        assertThat(repo.search("aadhar").first()).isEmpty()
        assertThat(repo.search("chase").first().map { it.recordId }).containsExactly("doc:card-1")

        assertThat(repo.search("SECRETXYZ999").first()).isEmpty()
        assertThat(repo.search("4111111111111111").first()).isEmpty()
    }

    @Test
    fun `search finds type synonyms and normalized type names`() = runTest {
        val aadhaar = record(
            id = "migrated:aadhaar:4",
            title = "Asha",
            typeId = "in:aadhaar",
            category = "identity"
        )
        val globalEntry = record(
            id = "doc:ge-1",
            title = "Global Entry",
            typeId = "us:global_entry",
            category = "travel"
        )
        val repo = SearchRepository(newDatabase().second.apply {
            upsert(aadhaar)
            upsert(globalEntry)
        })

        assertThat(repo.search("aadhar").first().map { it.recordId })
            .containsExactly("migrated:aadhaar:4")
        assertThat(repo.search("global entry").first().map { it.recordId })
            .containsExactly("doc:ge-1")
        assertThat(repo.search("travel").first().map { it.recordId })
            .containsExactly("doc:ge-1")
        assertThat(repo.search("gc").first()).isEmpty()
    }

    @Test
    fun `search follows record updates and deletes`() = runTest {
        val (database, recordRepository) = newDatabase()
        val repo = SearchRepository(recordRepository)
        val original = record(id = "doc:1", title = "Old Title")
        recordRepository.upsert(original)

        assertThat(repo.search("old").first().map { it.recordId }).containsExactly("doc:1")

        recordRepository.upsert(original.copy(displayTitle = "New Title", updatedAt = 3L))

        assertThat(repo.search("old").first()).isEmpty()
        assertThat(repo.search("new").first().map { it.recordId }).containsExactly("doc:1")

        recordRepository.deleteById("doc:1")

        assertThat(repo.search("new").first()).isEmpty()
        database.documentRecordQueries.countAll().executeAsOne().let { assertThat(it).isEqualTo(0L) }
    }

    @Test
    fun `deleting a pack removes its records from the search index`() = runTest {
        val (database, recordRepository) = newDatabase()
        val repo = SearchRepository(recordRepository)
        recordRepository.upsert(
            record(
                id = "doc:us-1",
                title = "Golden State License",
                typeId = "us:drivers_license",
                category = "identity"
            )
        )
        recordRepository.upsert(record(id = "doc:in-1", title = "Aadhaar", typeId = "in:aadhaar", category = "identity"))

        recordRepository.deleteAllByPackId("us")

        assertThat(repo.search("golden").first()).isEmpty()
        assertThat(repo.search("aadhaar").first().map { it.recordId }).containsExactly("doc:in-1")
        assertThat(database.documentRecordQueries.countByPackId("us").executeAsOne()).isEqualTo(0L)
    }

    @Test
    fun `buildFtsMatchQuery quotes tokens and rejects empty input`() {
        assertThat(buildFtsMatchQuery("  Chase   Bank ")).isEqualTo("\"chase\"* \"bank\"*")
        assertThat(buildFtsMatchQuery("\" OR 1=1 --")).isEqualTo("\"or\"* \"1\"* \"1\"*")
        assertThat(buildFtsMatchQuery("   ")).isNull()
        assertThat(buildFtsMatchQuery("[]()!")).isNull()
    }
}
