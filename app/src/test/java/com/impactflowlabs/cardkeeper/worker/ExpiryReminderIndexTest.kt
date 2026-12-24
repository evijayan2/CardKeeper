package com.impactflowlabs.cardkeeper.worker

import com.google.common.truth.Truth.assertThat
import com.impactflowlabs.cardkeeper.util.KeyManager
import org.junit.jupiter.api.Test
import java.time.LocalDate
import java.time.ZoneOffset

class ExpiryReminderIndexTest {

    @Test
    fun `evaluates zero-PII reminder messages even when vault key is locked`() {
        // Confirm vault key is absent (simulates background process death)
        KeyManager.lock()
        assertThat(KeyManager.cachedPassphrase).isNull()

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
}
