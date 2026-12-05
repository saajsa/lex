package com.legumlex.client.feature.hearings

import com.legumlex.client.feature.cases.CaseOrder
import com.legumlex.client.feature.cases.ordersForHearing
import com.legumlex.client.feature.cases.parseOrder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/** REQ-067: an order belongs to a hearing by hearing_id first, by date only when it has none; old servers send neither. */
class HearingOrdersTest {
    private fun order(id: String, date: LocalDate?, hearingId: String?) = CaseOrder(
        id = id, date = date, type = "order", relief = null, summary = null, fullText = null, coram = null,
        nextDate = null, purposeNext = null, hasDocument = true, documentName = "Order", ocrStatus = "done", hearingId = hearingId,
    )

    private val d1 = LocalDate.of(2026, 11, 3)
    private val d2 = LocalDate.of(2026, 11, 20)

    @Test fun hearingIdWinsOverTheDate() {
        // Filed on hearing 7, but dated the day of hearing 9: it stays with 7.
        val o = order("1", d2, "7")
        assertEquals(listOf("1"), ordersForHearing(listOf(o), "7", d1).map { it.id })
        assertTrue(ordersForHearing(listOf(o), "9", d2).isEmpty())
    }

    @Test fun theDateIsTheFallbackForAnOrderOnTheCase() {
        val o = order("2", d1, null)
        assertEquals(listOf("2"), ordersForHearing(listOf(o), "7", d1).map { it.id })
        assertTrue(ordersForHearing(listOf(o), "7", d2).isEmpty())
        assertTrue(ordersForHearing(listOf(order("3", null, null)), "7", null).isEmpty())   // undated stays loose
    }

    @Test fun anOldServerWithoutHearingIdPairsByDate() {
        val o = parseOrder(mapOf("id" to "4", "order_date" to "2026-11-03", "has_document" to true))
        assertNull(o.hearingId)
        assertEquals(listOf("4"), ordersForHearing(listOf(o), "7", d1).map { it.id })
    }

    @Test fun hearingIdParsesFromJsonNumberStringOrNull() {
        assertEquals("12", parseOrder(mapOf("id" to "5", "hearing_id" to 12.0)).hearingId)   // Moshi's Double
        assertEquals("12", parseOrder(mapOf("id" to "5", "hearing_id" to "12")).hearingId)
        assertNull(parseOrder(mapOf("id" to "5", "hearing_id" to null)).hearingId)
    }

    @Test fun aHearingCarriesItsOrdersOrNone() {
        val h = parseHearing(mapOf("id" to "7", "date" to "2026-11-03",
            "orders" to listOf(mapOf("id" to "8", "order_date" to "2026-11-03", "hearing_id" to 7.0, "order_summary" to "Adjourned."))))
        assertEquals(1, h.orders.size)
        assertEquals("7", h.orders[0].hearingId)
        assertEquals("Adjourned.", h.orders[0].summary)
        assertTrue(parseHearing(mapOf("id" to "7")).orders.isEmpty())   // a server before REQ-067
    }
}
