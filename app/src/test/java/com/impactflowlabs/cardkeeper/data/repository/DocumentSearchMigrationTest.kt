package com.impactflowlabs.cardkeeper.data.repository

import app.cash.sqldelight.db.QueryResult
import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import com.google.common.truth.Truth.assertThat
import com.impactflowlabs.cardkeeper.SqlDelightDatabase
import org.junit.jupiter.api.Test

/** KARDS-308 checks migration 36 (original) and migration 37 (rebuild/reindex). */
class DocumentSearchMigrationTest {

    @Test
    fun `existing v37 database upgraded by migration 37 drops stale rows and gains aliases and searchIssuer`() {
        val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
        SqlDelightDatabase.Schema.create(driver)
        driver.execute(null, "DROP TABLE document_search_fts", 0)

        val database = SqlDelightDatabase(driver)
        val multiIssuerSchema = """{
            "typeId":"custom_bank",
            "category":"finance",
            "displayName":"Custom Bank Card",
            "searchAliases":["holiday","vacation"],
            "fields":[
                {"key":"primary_bank","label":"Primary Bank","searchIssuer":true},
                {"key":"secondary_bank","label":"Secondary Bank","searchIssuer":true},
                {"key":"secret_code","label":"Secret","sensitive":true,"searchIssuer":true}
            ]
        }"""
        with(database.documentRecordQueries) {
            upsert(
                id = "doc:card-1",
                profileId = "self",
                qualifiedTypeId = "global:custom_bank",
                packId = "global",
                category = "finance",
                displayTitle = "Travel Card",
                fieldsJson = """{"primary_bank":"   ","secondary_bank":"Chase","secret_code":"TOPSECRET","card_number":"4111111111111111"}""",
                barcodePayload = null,
                barcodeFormat = null,
                expiryEpochMs = null,
                reminderDaysJson = null,
                frontImageRef = null,
                backImageRef = null,
                extraImageRefsJson = null,
                schemaSnapshotJson = multiIssuerSchema,
                folderName = "Trips",
                tagsJson = """["summer","beach"]""",
                isPinned = 0L,
                createdAt = 1L,
                updatedAt = 1L
            )
            upsert(
                id = "legacy:card:1",
                profileId = "self",
                qualifiedTypeId = "global:credit_card",
                packId = "global",
                category = "finance",
                displayTitle = "Legacy Mirror",
                fieldsJson = """{"issuer":"LegacyBank"}""",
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

        // First simulate a device already on v37 (original committed 36.sqm).
        SqlDelightDatabase.Schema.migrate(driver, 36, 37)
        assertThat(countMatches(driver, "\"self\"*")).isEqualTo(2)
        assertThat(countMatches(driver, "\"legacybank\"*")).isEqualTo(1)
        assertThat(countMatches(driver, "\"holiday\"*")).isEqualTo(0)

        // Now apply 37.sqm (v37 -> v38) to rebuild the index cleanly.
        SqlDelightDatabase.Schema.migrate(driver, 37, 38)

        assertThat(countMatches(driver, "\"chase\"*")).isEqualTo(1)
        assertThat(countMatches(driver, "\"holiday\"*")).isEqualTo(1)
        assertThat(countMatches(driver, "\"vacation\"*")).isEqualTo(1)
        assertThat(countMatches(driver, "\"summer\"*")).isEqualTo(1)
        assertThat(countMatches(driver, "\"travel\"*")).isEqualTo(1)
        assertThat(countMatches(driver, "\"self\"*")).isEqualTo(0)
        assertThat(countMatches(driver, "\"legacybank\"*")).isEqualTo(0)
        assertThat(countMatches(driver, "\"topsecret\"*")).isEqualTo(0)
        assertThat(countMatches(driver, "\"4111111111111111\"*")).isEqualTo(0)
    }

    @Test
    fun `migration 37 skips legacy rows and tolerates malformed fieldsJson`() {
        val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
        SqlDelightDatabase.Schema.create(driver)
        driver.execute(null, "DROP TABLE document_search_fts", 0)

        val database = SqlDelightDatabase(driver)
        with(database.documentRecordQueries) {
            upsert(
                id = "legacy:card:1",
                profileId = "self",
                qualifiedTypeId = "global:credit_card",
                packId = "global",
                category = "finance",
                displayTitle = "Legacy Mirror",
                fieldsJson = """{"issuer":"LegacyBank"}""",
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
            upsert(
                id = "doc:bad-json",
                profileId = "self",
                qualifiedTypeId = "global:credit_card",
                packId = "global",
                category = "finance",
                displayTitle = "Corrupt Fields Card",
                fieldsJson = "{not-valid-json",
                barcodePayload = null,
                barcodeFormat = null,
                expiryEpochMs = null,
                reminderDaysJson = null,
                frontImageRef = null,
                backImageRef = null,
                extraImageRefsJson = null,
                schemaSnapshotJson = null,
                folderName = null,
                tagsJson = """["ok"]""",
                isPinned = 0L,
                createdAt = 1L,
                updatedAt = 1L
            )
        }

        // Test 37.sqm directly (original committed 36.sqm lacks json_valid(fieldsJson)).
        SqlDelightDatabase.Schema.migrate(driver, 37, 38)

        assertThat(countMatches(driver, "\"legacybank\"*")).isEqualTo(0)
        assertThat(countMatches(driver, "\"corrupt\"*")).isEqualTo(1)
        assertThat(countMatches(driver, "\"ok\"*")).isEqualTo(1)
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
