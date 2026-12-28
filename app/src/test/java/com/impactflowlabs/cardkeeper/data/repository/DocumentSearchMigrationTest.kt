package com.impactflowlabs.cardkeeper.data.repository

import app.cash.sqldelight.db.QueryResult
import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import com.google.common.truth.Truth.assertThat
import com.impactflowlabs.cardkeeper.SqlDelightDatabase
import com.impactflowlabs.cardkeeper.data.model.DocumentRecord
import org.junit.jupiter.api.Test

/** KARDS-308 checks that migration 36 creates and backfills the FTS5 index. */
class DocumentSearchMigrationTest {

    @Test
    fun `migration 36 backfills existing records without sensitive values`() {
        val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
        SqlDelightDatabase.Schema.create(driver)
        driver.execute(null, "DROP TABLE document_search_fts", 0)

        val database = SqlDelightDatabase(driver)
        val recordWithoutIndex = DocumentRecord(
            id = "doc:card-1",
            qualifiedTypeId = "global:credit_card",
            packId = "global",
            category = "finance",
            displayTitle = "Travel Card",
            fieldsJson = """{"issuer":"Chase","card_number":"4111111111111111"}""",
            createdAt = 1L,
            updatedAt = 1L
        )
        with(database.documentRecordQueries) {
            upsert(
                id = recordWithoutIndex.id,
                profileId = recordWithoutIndex.profileId,
                qualifiedTypeId = recordWithoutIndex.qualifiedTypeId,
                packId = recordWithoutIndex.packId,
                category = recordWithoutIndex.category,
                displayTitle = recordWithoutIndex.displayTitle,
                fieldsJson = recordWithoutIndex.fieldsJson,
                barcodePayload = null,
                barcodeFormat = null,
                expiryEpochMs = null,
                reminderDaysJson = null,
                frontImageRef = null,
                backImageRef = null,
                extraImageRefsJson = null,
                schemaSnapshotJson = null,
                folderName = null,
                tagsJson = null,
                isPinned = 0L,
                createdAt = 1L,
                updatedAt = 1L
            )
        }

        // SQLDelight migration 36 moves a v36 database (post-KARDS-307) to v37.
        SqlDelightDatabase.Schema.migrate(driver, 36, 37)

        assertThat(countMatches(driver, "\"chase\"*")).isEqualTo(1)
        assertThat(countMatches(driver, "\"4111111111111111\"*")).isEqualTo(0)
        assertThat(countMatches(driver, "\"travel\"*")).isEqualTo(1)
    }

    private fun countMatches(driver: JdbcSqliteDriver, query: String): Long =
        driver.executeQuery(
            identifier = null,
            sql = "SELECT COUNT(*) FROM document_search_fts WHERE document_search_fts MATCH ?",
            mapper = { cursor ->
                cursor.next()
                QueryResult.Value(cursor.getLong(0) ?: 0L)
            },
            parameters = 1,
            binders = { bindString(0, query) }
        ).value
}
