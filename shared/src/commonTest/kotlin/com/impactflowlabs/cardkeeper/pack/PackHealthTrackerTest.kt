package com.impactflowlabs.cardkeeper.pack

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PackHealthTrackerTest {

    @Test
    fun `transitions between Untested, Verified, and Needs Update accurately`() {
        val tracker = PackHealthTracker()
        assertEquals(PackHealthStatus.UNTESTED, tracker.getEntry("in:aadhaar").status)

        tracker.recordSuccess("in:aadhaar", matchedAtEpochMs = 1000L)
        val afterSuccess = tracker.getEntry("in:aadhaar")
        assertEquals(PackHealthStatus.VERIFIED, afterSuccess.status)
        assertEquals(1, afterSuccess.scanSuccesses)
        assertEquals(0, afterSuccess.consecutiveFailures)

        tracker.recordFailure("in:aadhaar", listOf("crop", "regex"))
        tracker.recordFailure("in:aadhaar", listOf("validate"))
        assertEquals(PackHealthStatus.VERIFIED, tracker.getEntry("in:aadhaar").status)

        tracker.recordFailure("in:aadhaar", listOf("validate"))
        assertEquals(PackHealthStatus.NEEDS_UPDATE, tracker.getEntry("in:aadhaar").status)
        assertEquals(listOf("validate"), tracker.getEntry("in:aadhaar").lastFailedSteps)

        tracker.recordSuccess("in:aadhaar", matchedAtEpochMs = 2000L)
        assertEquals(PackHealthStatus.VERIFIED, tracker.getEntry("in:aadhaar").status)
        assertEquals(0, tracker.getEntry("in:aadhaar").consecutiveFailures)
    }

    @Test
    fun `resetPack clears only the disabled pack entries`() {
        val tracker = PackHealthTracker()
        tracker.recordSuccess("in:pan", 10L)
        tracker.recordSuccess("us:drivers_license", 20L)

        tracker.resetPack("in")
        assertTrue(tracker.entriesForPack("in").isEmpty())
        assertEquals(1, tracker.entriesForPack("us").size)
    }

    @Test
    fun `buildLayoutChangeIssueUrl contains only metadata and drops unsafe PII strings`() {
        val url = buildLayoutChangeIssueUrl(
            packId = "in",
            qualifiedTypeId = "in:pan",
            packVersion = "1.0.0",
            failedStepNames = listOf("regex", "ABCDE1234F", "John Doe", "validate")
        )
        assertTrue(url.contains("in%3Apan"))
        assertTrue(url.contains("1.0.0"))
        assertTrue(url.contains("regex"))
        assertTrue(url.contains("validate"))
        assertFalse(url.contains("ABCDE1234F"))
        assertFalse(url.contains("John"))
    }
}
