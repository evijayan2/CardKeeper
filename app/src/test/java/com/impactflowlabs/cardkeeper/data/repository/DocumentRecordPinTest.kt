package com.impactflowlabs.cardkeeper.data.repository

import app.cash.sqldelight.Query
import com.google.common.truth.Truth.assertThat
import com.impactflowlabs.cardkeeper.DocumentRecordQueries
import com.impactflowlabs.cardkeeper.Document_records
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import org.junit.jupiter.api.Test

/** KARDS-307 persistence checks for the `isPinned` column. */
class DocumentRecordPinTest {

    @Test
    fun `setPinned writes a normalized integer flag`() {
        val queries: DocumentRecordQueries = mockk(relaxed = true)
        every { queries.setPinned(any(), any()) } returns Unit

        val repository = DocumentRecordRepository(queries)

        repository.setPinned("doc:1", pinned = true)
        repository.setPinned("doc:2", pinned = false)

        verify(exactly = 1) { queries.setPinned(1L, "doc:1") }
        verify(exactly = 1) { queries.setPinned(0L, "doc:2") }
    }

    @Test
    fun `toDomain maps a stored pinned row back to the domain flag`() {
        val row = documentRecordRow(isPinned = 1L)
        val query: Query<Document_records> = mockk {
            every { executeAsOneOrNull() } returns row
        }
        val queries: DocumentRecordQueries = mockk {
            every { getById("doc:1") } returns query
        }

        val repository = DocumentRecordRepository(queries)

        assertThat(repository.getById("doc:1")?.isPinned).isTrue()
    }

    @Test
    fun `toDomain treats an unpinned row as false`() {
        val row = documentRecordRow(isPinned = 0L)
        val query: Query<Document_records> = mockk {
            every { executeAsOneOrNull() } returns row
        }
        val queries: DocumentRecordQueries = mockk {
            every { getById("doc:1") } returns query
        }

        val repository = DocumentRecordRepository(queries)

        assertThat(repository.getById("doc:1")?.isPinned).isFalse()
    }

    private fun documentRecordRow(isPinned: Long) = Document_records(
        id = "doc:1",
        profileId = "self",
        qualifiedTypeId = "global:credit_card",
        packId = "global",
        category = "finance",
        displayTitle = "Travel Card",
        fieldsJson = "{}",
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
        isPinned = isPinned,
        createdAt = 1L,
        updatedAt = 1L
    )
}
