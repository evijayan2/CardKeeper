package com.impactflowlabs.cardkeeper.data.repository

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import app.cash.turbine.test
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
        profileId: String = "self",
        schemaSnapshotJson: String? = null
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
        schemaSnapshotJson = schemaSnapshotJson,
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
            category = "identity",
            schemaSnapshotJson = """{"typeId":"aadhaar","category":"identity","displayName":"Aadhaar Card","searchAliases":["aadhar"]}"""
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
    fun `search flow stays live across upserts and deletes`() = runTest {
        val (_, recordRepository) = newDatabase()
        val repo = SearchRepository(recordRepository)

        repo.search("live").test {
            assertThat(awaitItem()).isEmpty()
            recordRepository.upsert(record(id = "doc:live", title = "Live Card"))
            assertThat(awaitItem().map { it.recordId }).containsExactly("doc:live")
            recordRepository.deleteById("doc:live")
            assertThat(awaitItem()).isEmpty()
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `declarative searchIssuer field is indexed and sensitive fields are not`() = runTest {
        val schema = """{"typeId":"credit_card","category":"finance","displayName":"Credit Card","fields":[{"key":"issuer","label":"Issuer","searchIssuer":true},{"key":"secret","label":"Secret","sensitive":true,"searchIssuer":true}]}"""
        val repo = SearchRepository(newDatabase().second.apply {
            upsert(record(
                id = "doc:bank",
                title = "Travel Card",
                fieldsJson = """{"issuer":"Chase","secret":"TOPSECRET"}""",
                schemaSnapshotJson = schema
            ))
        })

        assertThat(repo.search("chase").first().map { it.recordId }).containsExactly("doc:bank")
        assertThat(repo.search("TOPSECRET").first()).isEmpty()
    }

    @Test
    fun `profileId self is not indexed into profileName before Wave 3_1`() = runTest {
        val repo = SearchRepository(newDatabase().second.apply {
            upsert(record(id = "doc:self-test", title = "Travel Card", profileId = "self"))
        })

        assertThat(repo.search("self").first()).isEmpty()
    }

    @Test
    fun `search preserves FTS relevance order instead of sorting strictly by title`() = runTest {
        val recordRepository = newDatabase().second.apply {
            upsert(record(id = "doc:alpha", title = "Alpha Card", tagsJson = """["travel"]"""))
            upsert(record(id = "doc:zeta", title = "Zeta Travel Travel", tagsJson = """["other"]"""))
        }
        val repo = SearchRepository(recordRepository)

        assertThat(repo.search("travel").first().map { it.recordId })
            .containsExactly("doc:zeta", "doc:alpha")
            .inOrder()
    }

    @Test
    fun `searchIssuer falls through to second declared field when first is blank and matches SQL`() = runTest {
        val schema = """{"typeId":"custom_card","category":"finance","displayName":"Custom Card","fields":[{"key":"primary_bank","label":"Primary","searchIssuer":true},{"key":"secondary_bank","label":"Secondary","searchIssuer":true},{"key":"secret","label":"Secret","sensitive":true,"searchIssuer":true}]}"""
        val doc = record(
            id = "doc:parity",
            title = "Parity Card",
            fieldsJson = """{"primary_bank":"   ","secondary_bank":"Wells Fargo","secret":"TOPSECRET"}""",
            schemaSnapshotJson = schema
        )

        // Kotlin indexing path
        val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
        SqlDelightDatabase.Schema.create(driver)
        val database = SqlDelightDatabase(driver)
        val recordRepo = DocumentRecordRepository(database.documentRecordQueries, driver)
        val searchRepo = SearchRepository(recordRepo)
        recordRepo.upsert(doc)

        assertThat(searchRepo.search("wells").first().map { it.recordId }).containsExactly("doc:parity")
        assertThat(searchRepo.search("TOPSECRET").first()).isEmpty()

        // SQL migration 37 path must agree with Kotlin indexing
        SqlDelightDatabase.Schema.migrate(driver, 37, 38)
        assertThat(searchRepo.search("wells").first().map { it.recordId }).containsExactly("doc:parity")
        assertThat(searchRepo.search("TOPSECRET").first()).isEmpty()
    }

    @Test
    fun `upsert succeeds when FTS table is missing and reports step status only`() {
        val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
        SqlDelightDatabase.Schema.create(driver)
        driver.execute(null, "DROP TABLE document_search_fts", 0)
        val database = SqlDelightDatabase(driver)
        val statuses = mutableListOf<Pair<String, Boolean>>()
        val recordRepo = DocumentRecordRepository(
            queries = database.documentRecordQueries,
            driver = driver,
            onSearchIndexStatus = { step, ok -> statuses.add(step to ok) }
        )

        val saved = record(
            id = "doc:safe-save",
            title = "Must Save",
            fieldsJson = """{"card_number":"4111111111111111"}"""
        )
        recordRepo.upsert(saved)

        assertThat(recordRepo.getById("doc:safe-save")?.displayTitle).isEqualTo("Must Save")
        assertThat(statuses).containsExactly("fts_index_upsert" to false)
    }

    @Test
    fun `buildFtsMatchQuery quotes tokens and rejects empty input`() {
        assertThat(buildFtsMatchQuery("  Chase   Bank ")).isEqualTo("\"chase\"* \"bank\"*")
        assertThat(buildFtsMatchQuery("\" OR 1=1 --")).isEqualTo("\"or\"* \"1\"* \"1\"*")
        assertThat(buildFtsMatchQuery("   ")).isNull()
        assertThat(buildFtsMatchQuery("[]()!")).isNull()
    }
}
