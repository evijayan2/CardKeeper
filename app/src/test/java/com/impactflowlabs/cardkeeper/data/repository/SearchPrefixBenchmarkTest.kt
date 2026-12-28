package com.impactflowlabs.cardkeeper.data.repository

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import com.google.common.truth.Truth.assertThat
import com.impactflowlabs.cardkeeper.SqlDelightDatabase
import com.impactflowlabs.cardkeeper.data.model.DocumentRecord
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Test
import kotlin.system.measureNanoTime

/**
 * KARDS-308 latency check: a prefix search over 120 records must finish under 10 ms on the
 * JVM path shared by the Android repository.
 */
class SearchPrefixBenchmarkTest {

    private val recordCount = 120
    private val budgetNanos = 10_000_000L

    @Test
    fun `prefix search over 120 records stays under 10 ms`() = runBlocking {
        val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
        SqlDelightDatabase.Schema.create(driver)
        val database = SqlDelightDatabase(driver)
        val recordRepository = DocumentRecordRepository(database.documentRecordQueries, driver)
        repeat(recordCount) { index ->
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

        // Warm up the driver, FTS index and JIT before measuring.
        repeat(20) { search.search("card").first() }

        val samples = (1..100).map { measureNanoTime { search.search("card").first() } }
        val sorted = samples.sorted()
        val median = sorted[sorted.size / 2]
        val p95 = sorted[(sorted.size * 95) / 100]
        println(
            "KARDS-308 prefix search: median=${median / 1_000}us " +
                "p95=${p95 / 1_000}us max=${sorted.last() / 1_000}us"
        )

        assertThat(samples.count { it < budgetNanos }).isAtLeast(95)
        assertThat(median).isLessThan(budgetNanos)
    }
}
