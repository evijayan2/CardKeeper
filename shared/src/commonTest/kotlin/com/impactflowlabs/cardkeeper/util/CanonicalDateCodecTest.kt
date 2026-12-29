package com.impactflowlabs.cardkeeper.util

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class CanonicalDateCodecTest {

    @Test
    fun `ambiguous date 05-08-1990 resolves distinctly across en_US, en_IN, in_IN, de_DE, ja_JP`() {
        assertEquals("1990-05-08", CanonicalDateCodec.parseToIso("05/08/1990", DateParseSource.SystemLocale("en_US")))
        assertEquals("1990-08-05", CanonicalDateCodec.parseToIso("05/08/1990", DateParseSource.SystemLocale("en_IN")))
        assertEquals("1990-08-05", CanonicalDateCodec.parseToIso("05/08/1990", DateParseSource.SystemLocale("in_IN")))
        assertEquals("1990-08-05", CanonicalDateCodec.parseToIso("05.08.1990", DateParseSource.SystemLocale("de_DE")))
        assertEquals("1990-05-08", CanonicalDateCodec.parseToIso("1990/05/08", DateParseSource.SystemLocale("ja_JP")))

        assertEquals("05/08/1990", CanonicalDateCodec.formatIsoForLocale("1990-05-08", "en_US"))
        assertEquals("08/05/1990", CanonicalDateCodec.formatIsoForLocale("1990-05-08", "en_IN"))
        assertEquals("08.05.1990", CanonicalDateCodec.formatIsoForLocale("1990-05-08", "de_DE"))
        assertEquals("1990/05/08", CanonicalDateCodec.formatIsoForLocale("1990-05-08", "ja_JP"))
    }

    @Test
    fun `US phone scanning India card and India phone scanning US card preserve exact calendar date`() {
        // US phone scans Indian Aadhaar/PAN showing 05/08/1990 (= 5 August 1990)
        val indiaCanonical = CanonicalDateCodec.parseToIso("05/08/1990", DateParseSource.IndiaDocument)
        assertEquals("1990-08-05", indiaCanonical)
        assertEquals("08/05/1990", CanonicalDateCodec.formatIsoForLocale(indiaCanonical!!, "en_US"))

        // India phone scans US license showing 05/08/1990 (= May 8, 1990)
        val usCanonical = CanonicalDateCodec.parseToIso("05/08/1990", DateParseSource.UsDocument)
        assertEquals("1990-05-08", usCanonical)
        assertEquals("08/05/1990", CanonicalDateCodec.formatIsoForLocale(usCanonical!!, "en_IN"))
    }

    @Test
    fun `parses ICAO MRZ yyMMdd and AAMVA PDF417 MMDDYYYY into canonical ISO-8601`() {
        assertEquals("1990-05-15", CanonicalDateCodec.parseToIso("900515", DateParseSource.IcaoMrz))
        assertEquals("2030-12-01", CanonicalDateCodec.parseToIso("301201", DateParseSource.IcaoMrz))
        assertEquals("1990-05-15", CanonicalDateCodec.parseToIso("05151990", DateParseSource.AamvaPdf417))
        assertNotNull(CanonicalDateCodec.isoToEpochMs("2030-12-01"))
    }

    @Test
    fun `payment card expiry MM-YY is explicitly exempt from reordering`() {
        assertTrue(CanonicalDateCodec.isPaymentCardExpiry("09/30"))
        assertEquals("09/30", CanonicalDateCodec.parseToIso("09/30", DateParseSource.IndiaDocument))
        assertEquals("09/30", CanonicalDateCodec.formatIsoForLocale("09/30", "en_IN"))
        assertEquals("09/30", CanonicalDateCodec.formatIsoForLocale("09/30", "de_DE"))
    }
}
