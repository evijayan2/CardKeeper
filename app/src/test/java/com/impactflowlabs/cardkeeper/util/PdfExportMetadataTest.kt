package com.impactflowlabs.cardkeeper.util

import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test
import java.util.Locale
import java.util.TimeZone

class PdfExportMetadataTest {

    @Test
    fun `buildPdfExportMetadata formats timestamp timezone and locale region`() {
        val fixedMillis = 1766605346000L // 2025-12-24 19:42:26 UTC
        val usMetadata = buildPdfExportMetadata(
            itemTitle = "Passport",
            nowMillis = fixedMillis,
            timeZone = TimeZone.getTimeZone("UTC"),
            locale = Locale.US
        )
        val deMetadata = buildPdfExportMetadata(
            itemTitle = "Passport",
            nowMillis = fixedMillis,
            timeZone = TimeZone.getTimeZone("UTC"),
            locale = Locale.GERMANY
        )

        assertThat(usMetadata.title).isEqualTo("Kards Secure Export: Passport")
        assertThat(usMetadata.exportedAtMillis).isEqualTo(fixedMillis)
        assertThat(usMetadata.exportedAtFormatted).contains("Dec 24, 2025")
        assertThat(usMetadata.exportedAtFormatted).contains("UTC")
        assertThat(deMetadata.exportedAtFormatted).contains("24.12.2025")
        assertThat(deMetadata.exportedAtFormatted).contains("UTC")
        assertThat(usMetadata.exportedAtFormatted).isNotEqualTo(deMetadata.exportedAtFormatted)
        assertThat(usMetadata.timeZoneId).isEqualTo("UTC")
        assertThat(usMetadata.regionLabel).isEqualTo("United States (US)")
        assertThat(usMetadata.locationLabel).isNull()
    }

    @Test
    fun `buildPdfExportMetadata trims optional locationLabel and ignores blanks`() {
        val withLocation = buildPdfExportMetadata(
            itemTitle = "Card",
            timeZone = TimeZone.getTimeZone("UTC"),
            locale = Locale.US,
            locationLabel = "  New York, US  "
        )
        assertThat(withLocation.locationLabel).isEqualTo("New York, US")

        val withBlankLocation = buildPdfExportMetadata(
            itemTitle = "Card",
            timeZone = TimeZone.getTimeZone("UTC"),
            locale = Locale.US,
            locationLabel = "   "
        )
        assertThat(withBlankLocation.locationLabel).isNull()
    }

    @Test
    fun `buildPdfExportMetadata omits regionLabel when locale has no country`() {
        val metadata = buildPdfExportMetadata(
            itemTitle = "Card",
            timeZone = TimeZone.getTimeZone("UTC"),
            locale = Locale.ENGLISH
        )
        assertThat(metadata.regionLabel).isNull()
    }
}
