package com.impactflowlabs.cardkeeper.util

import android.content.Context
import com.google.common.truth.Truth.assertThat
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.encryption.InvalidPasswordException
import io.mockk.every
import io.mockk.just
import io.mockk.mockk
import io.mockk.mockkStatic
import io.mockk.runs
import io.mockk.unmockkStatic
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import java.io.ByteArrayOutputStream
import java.util.Base64
import java.util.Locale
import java.util.TimeZone

class PdfExportEncryptionTest {

    private lateinit var context: Context

    @BeforeEach
    fun setUp() {
        mockkStatic(PDFBoxResourceLoader::class)
        every { PDFBoxResourceLoader.init(any()) } just runs
        context = mockk(relaxed = true)
        every { context.applicationContext } returns context
    }

    @AfterEach
    fun tearDown() {
        unmockkStatic(PDFBoxResourceLoader::class)
    }

    @Test
    fun `generateOwnerPassword returns distinct random 32-byte base64 strings`() {
        val first = PdfExportSecurityConfig.generateOwnerPassword()
        val second = PdfExportSecurityConfig.generateOwnerPassword()

        assertThat(first).isNotEqualTo(second)
        assertThat(Base64.getDecoder().decode(first)).hasLength(32)
        assertThat(Base64.getDecoder().decode(second)).hasLength(32)
    }

    @Test
    fun `encryptPdfAes256InMemory rejects missing and wrong passwords`() {
        val plainPdf = createMinimalPdf()
        val userPassword = "test-export-password"
        val config = PdfExportSecurityConfig(userPassword = userPassword)

        val encrypted = encryptPdfAes256InMemory(context, plainPdf, config)

        assertThrows<InvalidPasswordException> {
            PDDocument.load(encrypted)
        }
        assertThrows<InvalidPasswordException> {
            PDDocument.load(encrypted, "wrong-password")
        }
    }

    @Test
    fun `encryptPdfAes256InMemory opens with user password and restricts permissions`() {
        val plainPdf = createMinimalPdf()
        val userPassword = "test-export-password"
        val config = PdfExportSecurityConfig(userPassword = userPassword)

        val encrypted = encryptPdfAes256InMemory(context, plainPdf, config)

        PDDocument.load(encrypted, userPassword).use { doc ->
            assertThat(doc.isEncrypted).isTrue()
            assertThat(doc.numberOfPages).isEqualTo(1)
            assertThat(doc.currentAccessPermission.canModify()).isFalse()
            assertThat(doc.currentAccessPermission.canExtractContent()).isFalse()
        }
    }

    @Test
    fun `applyPdfMetadataAndEncryptionInMemory preserves metadata inside encrypted PDF`() {
        val plainPdf = createMinimalPdf()
        val userPassword = "test-export-password"
        val fixedMillis = 1766605346000L
        val metadata = buildPdfExportMetadata(
            itemTitle = "Passport",
            nowMillis = fixedMillis,
            timeZone = TimeZone.getTimeZone("UTC"),
            locale = Locale.US,
            locationLabel = "New York, US"
        )
        val config = PdfExportSecurityConfig(userPassword = userPassword)

        val encrypted = applyPdfMetadataAndEncryptionInMemory(context, plainPdf, metadata, config)

        PDDocument.load(encrypted, userPassword).use { doc ->
            assertThat(doc.isEncrypted).isTrue()
            val info = doc.documentInformation
            assertThat(info.title).isEqualTo("Kards Secure Export: Passport")
            assertThat(info.creator).isEqualTo("Kards Secure Vault")
            assertThat(info.producer).isEqualTo("Kards Secure Vault")
            assertThat(info.getCustomMetadataValue("ExportTimeZone")).isEqualTo("UTC")
            assertThat(info.getCustomMetadataValue("ExportRegion")).isEqualTo("United States (US)")
            assertThat(info.getCustomMetadataValue("ExportLocation")).isEqualTo("New York, US")
        }
    }

    @Test
    fun `applyPdfMetadataAndEncryptionInMemory leaves PDF unencrypted when config is null or blank`() {
        val plainPdf = createMinimalPdf()
        val metadata = buildPdfExportMetadata(
            itemTitle = "Card",
            timeZone = TimeZone.getTimeZone("UTC"),
            locale = Locale.US
        )

        val nullConfigBytes = applyPdfMetadataAndEncryptionInMemory(context, plainPdf, metadata, config = null)
        val blankConfigBytes = applyPdfMetadataAndEncryptionInMemory(
            context,
            plainPdf,
            metadata,
            config = PdfExportSecurityConfig(userPassword = "   ")
        )

        PDDocument.load(nullConfigBytes).use { doc ->
            assertThat(doc.isEncrypted).isFalse()
            assertThat(doc.documentInformation.title).isEqualTo("Kards Secure Export: Card")
        }
        PDDocument.load(blankConfigBytes).use { doc ->
            assertThat(doc.isEncrypted).isFalse()
            assertThat(doc.documentInformation.title).isEqualTo("Kards Secure Export: Card")
        }
    }

    private fun createMinimalPdf(): ByteArray = PDDocument().use { doc ->
        doc.addPage(PDPage())
        ByteArrayOutputStream().use { out ->
            doc.save(out)
            out.toByteArray()
        }
    }
}
