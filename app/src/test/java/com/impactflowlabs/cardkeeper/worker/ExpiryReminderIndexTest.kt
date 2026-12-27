package com.impactflowlabs.cardkeeper.worker

import com.google.common.truth.Truth.assertThat
import com.impactflowlabs.cardkeeper.data.model.DocumentRecord
import com.impactflowlabs.cardkeeper.util.KeyManager
import org.junit.jupiter.api.Test
import java.time.LocalDate
import java.time.ZoneOffset

class ExpiryReminderIndexTest {

    @Test
    fun `evaluates zero-PII reminder messages even when vault key is locked`() {
        // Confirm vault key is absent (simulates background process death)
        KeyManager.lock()
        assertThat(KeyManager.isUnlocked()).isFalse()

        val today = LocalDate.of(2026, 12, 24)
        val entries = listOf(
            ExpiryIndexEntry(
                documentId = "doc-passport-1",
                packId = "global",
                displayLabel = "Passport",
                expiryEpochMs = today.plusDays(30).atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli(),
                reminderDays = listOf(30, 7, 0)
            ),
            ExpiryIndexEntry(
                documentId = "doc-us-dl-1",
                packId = "us",
                displayLabel = "Driver's License",
                expiryEpochMs = today.atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli(),
                reminderDays = listOf(30, 7, 0)
            ),
            ExpiryIndexEntry(
                documentId = "doc-in-dl-1",
                packId = "in",
                displayLabel = "Driving Licence",
                expiryEpochMs = today.plusDays(90).atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli(),
                reminderDays = listOf(30, 7, 0)
            )
        )

        val result = ExpiryReminderEvaluator.evaluate(entries, today)
        assertThat(result.badgeCount).isEqualTo(2)
        assertThat(result.dueMessages).containsExactly(
            "Passport expires in 30 days",
            "Driver's License expires TODAY"
        )
    }

    @Test
    fun `buildZeroPiiExpiryEntry uses type label or snapshot and never leaks displayTitle`() {
        val recordWithSnapshot = DocumentRecord(
            id = "doc:1",
            qualifiedTypeId = "us:drivers_license",
            packId = "us",
            category = "identity",
            displayTitle = "Driver's License (Jane Secret Doe)",
            fieldsJson = """{"doc_number":"D1234567"}""",
            expiryEpochMs = 1_900_000_000_000L,
            reminderDaysJson = "[14,3,0]",
            schemaSnapshotJson = """{"typeId":"drivers_license","category":"identity","displayName":"Driver's License"}""",
            createdAt = 1L,
            updatedAt = 1L
        )
        val entry = buildZeroPiiExpiryEntry(recordWithSnapshot)
        assertThat(entry).isNotNull()
        assertThat(entry!!.displayLabel).isEqualTo("Driver's License")
        assertThat(entry.displayLabel).doesNotContain("Jane")
        assertThat(entry.displayLabel).doesNotContain("Secret")
        assertThat(entry.reminderDays).containsExactly(14, 3, 0).inOrder()

        val recordWithoutSnapshot = recordWithSnapshot.copy(
            id = "doc:2",
            qualifiedTypeId = "in:voter_id",
            packId = "in",
            schemaSnapshotJson = null,
            reminderDaysJson = null
        )
        val fallbackEntry = buildZeroPiiExpiryEntry(recordWithoutSnapshot)
        assertThat(fallbackEntry!!.displayLabel).isEqualTo("Voter Id")
        assertThat(fallbackEntry.reminderDays).isEqualTo(ExpiryIndexEntry.DEFAULT_REMINDER_DAYS)
        assertThat(fallbackEntry.hasCustomReminderDays).isFalse()
        assertThat(entry.hasCustomReminderDays).isTrue()

        val noExpiry = recordWithSnapshot.copy(expiryEpochMs = null)
        assertThat(buildZeroPiiExpiryEntry(noExpiry)).isNull()
    }

    @Test
    fun `globalReminderDays applies to default entries while preserving custom per-record schedules`() {
        val today = LocalDate.of(2026, 12, 24)
        val entries = listOf(
            ExpiryIndexEntry(
                documentId = "doc-global-20",
                packId = "global",
                displayLabel = "Passport",
                expiryEpochMs = today.plusDays(20).atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli(),
                hasCustomReminderDays = false
            ),
            ExpiryIndexEntry(
                documentId = "doc-custom-20",
                packId = "us",
                displayLabel = "Driver's License",
                expiryEpochMs = today.plusDays(20).atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli(),
                reminderDays = listOf(14, 3, 0),
                hasCustomReminderDays = true
            ),
            ExpiryIndexEntry(
                documentId = "doc-custom-14",
                packId = "in",
                displayLabel = "Driving Licence",
                expiryEpochMs = today.plusDays(14).atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli(),
                reminderDays = listOf(14, 3, 0),
                hasCustomReminderDays = true
            )
        )

        val result = ExpiryReminderEvaluator.evaluate(
            entries = entries,
            today = today,
            globalReminderDays = listOf(20, 11, 1)
        )

        assertThat(result.dueMessages).containsExactly(
            "Passport expires in 20 days",
            "Driving Licence expires in 14 days"
        )
    }
}
