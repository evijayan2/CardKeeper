package com.impactflowlabs.cardkeeper.ui.viewmodel

import com.impactflowlabs.cardkeeper.data.model.DocumentRecord
import com.impactflowlabs.cardkeeper.util.expiringSoonWindowDays
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.plus
import kotlin.test.Test
import kotlin.test.assertEquals

class ExpirationsViewModelTest {

    private fun record(id: String, expiry: LocalDate) = DocumentRecord(
        id = id,
        qualifiedTypeId = "global:credit_card",
        packId = "global",
        category = "finance",
        displayTitle = "Card",
        fieldsJson = "{}",
        expiryEpochMs = expiry.atStartOfDayIn(TimeZone.UTC).toEpochMilliseconds(),
        createdAt = 1L,
        updatedAt = 1L
    )

    @Test
    fun `first reminder day of 40 moves a 34-day card from Later to Soon`() {
        val today = LocalDate(2026, 6, 1)
        val records = listOf(
            record("doc:soon", today.plus(DatePeriod(days = 34))),
            record("doc:later", today.plus(DatePeriod(days = 45))),
            record("doc:omitted", today.plus(DatePeriod(days = 95)))
        )

        val window = expiringSoonWindowDays(listOf(40, 11, 1))
        val items = buildDocumentExpiryItems(records = records, today = today, soonWindowDays = window)

        assertEquals(40, window)
        assertEquals(
            mapOf("doc:soon" to ExpiryStatus.EXPIRING_SOON, "doc:later" to ExpiryStatus.EXPIRING_LATER),
            items.associate { it.id to it.status }
        )
    }

    @Test
    fun `dashboard item uses list-style heading instead of raw displayTitle`() {
        val today = LocalDate(2026, 6, 1)
        val card = DocumentRecord(
            id = "doc:card",
            qualifiedTypeId = "global:credit_card",
            packId = "global",
            category = "finance",
            displayTitle = "Credit Card (John Doe)",
            fieldsJson = """{"card_number":"4111111111111111","cardholder_name":"John Doe","issuer":"Chase","account_name":"Sapphire Reserve","expiry_date":"08/29"}""",
            expiryEpochMs = today.plus(DatePeriod(days = 34)).atStartOfDayIn(TimeZone.UTC).toEpochMilliseconds(),
            createdAt = 1L,
            updatedAt = 1L
        )

        val item = buildDocumentExpiryItems(
            records = listOf(card),
            today = today,
            soonWindowDays = 40
        ).single()

        assertEquals("Chase", item.title)
        assertEquals("Sapphire Reserve", item.titleAccessory)
        assertEquals("Credit Card • John Doe • 1111", item.subtitle)
        assertEquals(ExpiryStatus.EXPIRING_SOON, item.status)
    }

    @Test
    fun `default window keeps the 30-day soon bucket`() {
        val today = LocalDate(2026, 6, 1)
        val records = listOf(
            record("doc:30", today.plus(DatePeriod(days = 30))),
            record("doc:34", today.plus(DatePeriod(days = 34)))
        )

        val window = expiringSoonWindowDays(listOf(21, 11, 1))
        val items = buildDocumentExpiryItems(records = records, today = today, soonWindowDays = window)

        assertEquals(30, window)
        assertEquals(
            mapOf("doc:30" to ExpiryStatus.EXPIRING_SOON, "doc:34" to ExpiryStatus.EXPIRING_LATER),
            items.associate { it.id to it.status }
        )
    }
}
