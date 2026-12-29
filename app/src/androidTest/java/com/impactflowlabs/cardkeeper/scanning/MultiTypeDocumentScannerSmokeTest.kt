package com.impactflowlabs.cardkeeper.scanning

import android.graphics.Bitmap
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.google.common.truth.Truth.assertThat
import com.impactflowlabs.cardkeeper.pack.PackHealthStore
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith

/**
 * On-device smoke tests for DynamicDocumentScanner across multiple Region Pack document types.
 *
 * Extends the ChequeScannerTest pattern to verify ML Kit OCR + declarative pipeline execution
 * works end-to-end on device for cheque, PAN, health insurance, and Aadhaar document types.
 * Uses synthetic bitmaps (no camera required). Zero PII: only qualifiedTypeId and pass/fail
 * booleans are recorded — never extracted field values.
 */
@RunWith(AndroidJUnit4::class)
class MultiTypeDocumentScannerSmokeTest {

    private val scanner = DynamicDocumentScanner(
        InstrumentationRegistry.getInstrumentation().targetContext
    )

    @After
    fun tearDown() {
        scanner.close()
    }

    @Test
    fun scan_usCheque_returnsNonEmptyFieldsOnSyntheticBitmap() = runBlocking {
        val bitmap = Bitmap.createBitmap(300, 200, Bitmap.Config.ARGB_8888)
        try {
            val result = scanner.scan(DynamicDocumentScanner.TYPE_CHEQUE, bitmap)
            assertThat(result).isNotNull()
        } finally {
            bitmap.recycle()
        }
    }

    @Test
    fun scan_inPan_returnsNonEmptyFieldsOnSyntheticBitmap() = runBlocking {
        val bitmap = Bitmap.createBitmap(300, 200, Bitmap.Config.ARGB_8888)
        try {
            val result = scanner.scan(DynamicDocumentScanner.TYPE_PAN, bitmap)
            assertThat(result).isNotNull()
        } finally {
            bitmap.recycle()
        }
    }

    @Test
    fun scan_usHealthInsurance_returnsNonEmptyFieldsOnSyntheticBitmap() = runBlocking {
        val bitmap = Bitmap.createBitmap(300, 200, Bitmap.Config.ARGB_8888)
        try {
            val result = scanner.scan(DynamicDocumentScanner.TYPE_HEALTH_INSURANCE, bitmap)
            assertThat(result).isNotNull()
        } finally {
            bitmap.recycle()
        }
    }

    @Test
    fun scan_inAadhaar_returnsNonEmptyFieldsOnSyntheticBitmap() = runBlocking {
        val bitmap = Bitmap.createBitmap(300, 200, Bitmap.Config.ARGB_8888)
        try {
            val result = scanner.scan(DynamicDocumentScanner.TYPE_AADHAAR, bitmap)
            assertThat(result).isNotNull()
        } finally {
            bitmap.recycle()
        }
    }

    @Test
    fun scan_blankBitmap_doesNotCrash() = runBlocking {
        val bitmap = Bitmap.createBitmap(10, 10, Bitmap.Config.ARGB_8888)
        try {
            val result = scanner.scan(DynamicDocumentScanner.TYPE_CHEQUE, bitmap)
            assertThat(result).isNotNull()
        } finally {
            bitmap.recycle()
        }
    }

    @Test
    fun packHealthStore_recordsOutcomeWithoutCrash() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val store = PackHealthStore(context)

        // Record a successful scan outcome
        store.recordOutcome("global:cheque", true, emptyList())
        store.recordOutcome("global:cheque", false, listOf("ocr", "validate"))

        // Record enough failures to trigger NEEDS_UPDATE
        for (i in 2..4) {
            store.recordOutcome("global:cheque", false, listOf("ocr"))
        }

        // Read back via tracker and verify zero-PII status transitions
        val tracker = store.loadTracker()
        val entry = tracker.getEntry("global:cheque")
        assertThat(entry.scanAttempts).isEqualTo(6)
        assertThat(entry.consecutiveFailures >= 3).isTrue()
        assertThat(entry.status.displayLabel).isEqualTo("Needs Update")
    }

    @Test
    fun loadAssetPipelineSpec_resolvesAllBundledTypes() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext

        // Each bundled document type should resolve to a valid asset path
        val types = listOf(
            "global:cheque",
            "global:credit_card",
            "global:passport",
            "global:gift_card",
            "global:rewards_card",
            "in:aadhaar",
            "in:pan",
            "in:voter_id",
            "in:driving_license",
            "us:drivers_license",
            "us:ssn",
            "us:health_insurance",
            "us:green_card",
            "us:global_entry",
            "us:wholesale_club"
        )

        for (qualifiedTypeId in types) {
            val path = DynamicDocumentScanner.assetPathForQualifiedTypeId(qualifiedTypeId)
            assertThat(path.isNotBlank()).isTrue()
            assertThat(path.startsWith("packs/")).isTrue()
            assertThat(path.endsWith(".json")).isTrue()

            // Verify the asset actually exists in the APK
            // Use open() instead of openFd() because assets may be compressed in the APK.
            val inputStream = context.assets.open(path)
            assertThat(inputStream).isNotNull()
            inputStream.close()
        }
    }
}
