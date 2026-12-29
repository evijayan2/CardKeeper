package com.impactflowlabs.cardkeeper.data.repository

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.cash.sqldelight.driver.android.AndroidSqliteDriver
import com.google.common.truth.Truth.assertThat
import com.impactflowlabs.cardkeeper.SqlDelightDatabase
import com.impactflowlabs.cardkeeper.data.model.DocumentRecord
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlin.system.measureNanoTime
import net.zetetic.database.sqlcipher.SupportOpenHelperFactory
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * KARDS-308 spike: SQLCipher 4.12.0 must support FTS5 and the zero-PII index must not
 * return a card number.
 */
@RunWith(AndroidJUnit4::class)
class DocumentSearchFtsInstrumentedTest {

    private val databaseName = "kards_fts_test_database"
    private lateinit var context: Context
    private lateinit var driver: AndroidSqliteDriver

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        context.deleteDatabase(databaseName)
        driver = AndroidSqliteDriver(
            schema = SqlDelightDatabase.Schema,
            context = context,
            name = databaseName,
            factory = SupportOpenHelperFactory(ByteArray(32))
        )
    }

    @After
    fun tearDown() {
        driver.close()
        context.deleteDatabase(databaseName)
    }

    @Test
    fun sqlCipherFts5IndexesMetadataOnlyAndStaysInSync() = runBlocking {
        val database = SqlDelightDatabase(driver)
        val repository = DocumentRecordRepository(database.documentRecordQueries, driver)
        val record = DocumentRecord(
            id = "doc:fts-1",
            qualifiedTypeId = "global:credit_card",
            packId = "global",
            category = "finance",
            displayTitle = "Travel Card",
            fieldsJson = """{"issuer":"Chase","card_number":"4111111111111111"}""",
            createdAt = 1L,
            updatedAt = 1L
        )

        repository.upsert(record)

        assertThat(repository.searchFts("\"chase\"*").first().map { it.id }).containsExactly(record.id)
        assertThat(repository.searchFts("\"4111111111111111\"*").first()).isEmpty()

        repository.upsert(record.copy(displayTitle = "Renamed Card", updatedAt = 2L))

        assertThat(repository.searchFts("\"travel\"*").first()).isEmpty()
        assertThat(repository.searchFts("\"renamed\"*").first().map { it.id }).containsExactly(record.id)

        repository.deleteById(record.id)

        assertThat(repository.searchFts("\"renamed\"*").first()).isEmpty()
    }

    @Test
    fun sqlCipherMigration36BackfillsExistingMetadata() = runBlocking {
        val database = SqlDelightDatabase(driver)
        database.documentRecordQueries.upsert(
            id = "doc:legacy-1",
            profileId = "self",
            qualifiedTypeId = "global:credit_card",
            packId = "global",
            category = "finance",
            displayTitle = "Legacy Travel Card",
            fieldsJson = """{"issuer":"Chase","card_number":"4111111111111111"}""",
            barcodePayload = null,
            barcodeFormat = null,
            expiryEpochMs = null,
            reminderDaysJson = null,
            frontImageRef = null,
            backImageRef = null,
            extraImageRefsJson = null,
            schemaSnapshotJson = null,
            folderName = "Travel",
            tagsJson = """["trip"]""",
            isPinned = 0L,
            createdAt = 1L,
            updatedAt = 1L
        )
        driver.execute(null, "DROP TABLE document_search_fts", 0)

        SqlDelightDatabase.Schema.migrate(driver, 36, 37)

        val repository = DocumentRecordRepository(database.documentRecordQueries, driver)
        assertThat(repository.searchFts("\"chase\"*").first().map { it.id })
            .containsExactly("doc:legacy-1")
        assertThat(repository.searchFts("\"trip\"*").first().map { it.id })
            .containsExactly("doc:legacy-1")
        assertThat(repository.searchFts("\"4111111111111111\"*").first()).isEmpty()
    }

    @Test
    fun prefixSearchOver120RecordsStaysUnder10MsOnSqlCipher() = runBlocking {
        val database = SqlDelightDatabase(driver)
        val recordRepository = DocumentRecordRepository(database.documentRecordQueries, driver)
        repeat(120) { index ->
            recordRepository.upsert(
                DocumentRecord(
                    id = "doc:bench-$index",
                    qualifiedTypeId = "global:credit_card",
                    packId = "global",
                    category = "finance",
                    displayTitle = "Card $index",
                    fieldsJson = """{"issuer":"Bank $index"}""",
                    folderName = "Folder",
                    tagsJson = """["travel"]""",
                    createdAt = 1L,
                    updatedAt = 1L
                )
            )
        }
        val search = SearchRepository(recordRepository)
        repeat(20) { search.search("card").first() }

        val args = InstrumentationRegistry.getArguments()
        val maxLatencyMs = args.getString("searchBenchMaxMs")?.toLongOrNull()?.takeIf { it > 0 } ?: 10L
        val minPassCount = args.getString("searchBenchMinPassCount")?.toIntOrNull()?.takeIf { it in 1..50 } ?: 45
        val maxLatencyNs = maxLatencyMs * 1_000_000L

        val samples = (1..50).map { measureNanoTime { search.search("card").first() } }
        val sorted = samples.sorted()
        val median = sorted[sorted.size / 2]
        println(
            "KARDS-308 SQLCipher prefix search: median=${median / 1_000}us " +
                "p95=${sorted[(sorted.size * 95) / 100] / 1_000}us max=${sorted.last() / 1_000}us " +
                "(budget=${maxLatencyMs}ms, minPass=$minPassCount/50)"
        )

        assertThat(median).isLessThan(maxLatencyNs)
        assertThat(samples.count { it < maxLatencyNs }).isAtLeast(minPassCount)
    }
}
