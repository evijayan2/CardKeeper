package com.impactflowlabs.cardkeeper.scanning

import android.graphics.Bitmap
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ChequeScannerTest {

    private val scanner = DynamicDocumentScanner(
        InstrumentationRegistry.getInstrumentation().targetContext
    )

    @After
    fun tearDown() {
        scanner.close()
    }

    @Test
    fun scan_should_extract_details_from_a_US_cheque() = runBlocking {
        val mockBitmap = Bitmap.createBitmap(100, 100, Bitmap.Config.ARGB_8888)
        try {
            val result = scanner.scan(DynamicDocumentScanner.TYPE_CHEQUE, mockBitmap)
            assertThat(result).isNotNull()
        } finally {
            mockBitmap.recycle()
        }
    }
}
