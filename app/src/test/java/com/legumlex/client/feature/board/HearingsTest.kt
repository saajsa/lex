package com.legumlex.client.feature.board

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/** REQ-163 B: the hearing cards, the price question and the Details rows. */
class HearingsTest {
    private val today = LocalDate.of(2026, 12, 30)
    private fun order(id: Int, date: String?, state: String = "on_file", vararg extra: Pair<String, Any?>) = mapOf("id" to id.toDouble(), "date" to date, "state" to state, *extra)
    private fun record(listings: List<Map<String, Any?>> = emptyList(), orders: List<Map<String, Any?>> = emptyList()) =
        parseRecord(mapOf("record_loaded" to true, "listings" to listings, "orders" to orders))
    private fun hc(vararg listings: Map<String, Any?>, extra: Map<String, Any?> = emptyMap()) = parseHighCourt(mapOf("held" to false, "listings" to listings.toList()) + extra)!!
    private fun entry(date: String, item: String = "", dropped: Boolean = false) = mapOf("date" to date, "item" to item, "dropped" to dropped)

    @Test fun districtCards() {
        val r = record(
            listOf(mapOf("date" to "2026-12-04", "purpose" to "Evidence", "next_date" to "2027-01-06", "next_purpose" to "Arguments"),
                mapOf("date" to "2026-10-14", "purpose" to "")),
            listOf(order(1, "2026-12-04", "available"), order(2, "2026-12-04"), order(3, "2025-09-02"), order(4, null)),
        )
        val rows = hearingRows(r, null, "2027-01-06", today)
        assertEquals(listOf("Arguments", "Evidence", "Hearing", "Order", "Order"), rows.map { it.title })
        assertEquals(listOf("In 7 Days", "Heard", "Heard", "Heard", null), rows.map { it.status })
        assertEquals(listOf(2027, 2026, null, 2025, null), rows.map { it.year })
        assertTrue(rows[0].upcoming && rows[0].prefix && rows[0].next && rows[0].lit)
        assertEquals(HearingTone.Ink, rows[0].tone); assertEquals(HearingTone.Green, rows[1].tone)
        assertEquals(listOf(1, 2), rows[1].orders.map { it.id })
        assertFalse(rows[2].lit)                                  // nothing opens: greyed
        assertNull(rows.last().date); assertEquals(listOf(4), rows.last().orders.map { it.id })
        assertEquals("6 January 2027, Arguments, Next Hearing, In 7 Days", hearingSpeech(rows[0], null))
    }

    @Test fun theNextDateRedRuleAndPassedDate() {
        val none = record()
        assertEquals("Next Hearing", hearingRows(none, null, "2027-02-01", today).single().title)
        assertEquals(HearingTone.Red, hearingRows(none, null, "2027-01-01", today).single().tone)
        assertEquals("Tomorrow", hearingRows(none, null, "2026-12-31", today).single().status)
        assertEquals("Today", hearingRows(none, null, "2026-12-30", today).single().status)
        assertEquals(HearingTone.Red, hearingRows(none, null, "2027-02-01", today, moved = true).single().tone)
        val past = hearingRows(none, null, "2026-12-01", today).single()
        assertEquals("Hearing", past.title); assertEquals("No New Date Yet", past.status); assertEquals(HearingTone.Red, past.tone)
        assertTrue(past.next && !past.upcoming && !past.prefix)
    }

    @Test fun highCourtCards() {
        val h = hc(entry("2026-12-17", "214"), entry("2026-11-26", "108"), entry("2026-11-09", "131", dropped = true), entry("2026-11-02", ""))
        val r = record(listings = listOf(mapOf("date" to "2026-12-17")),
            orders = listOf(order(1, "2026-11-26", "available"), order(2, "2026-10-21"), order(3, "2026-10-21", "available"), order(4, "2026-10-01", extra = arrayOf("court_hides" to true))))
        val rows = hearingRows(r, h, "2027-01-12", today)
        assertEquals(listOf("Next Hearing", "Item No. 214", "Item No. 108", "Item No. 131", "Hearing", "Order", "Order"), rows.map { it.title })
        assertEquals(listOf("In 13 Days", "Heard", "Heard", "Not Listed", "Listed", "Heard", "Heard"), rows.map { it.status })
        assertEquals(HearingTone.Red, rows[3].tone); assertFalse(rows[3].lit); assertFalse(rows[0].prefix)
        assertEquals(listOf(2, 3), rows[5].orders.map { it.id })          // two orders of one day, no listing
        assertTrue(rows[6].orders.isEmpty()); assertFalse(rows[6].lit)    // the court does not show it: no icon
    }

    @Test fun heldShowsNothingAndHiddenNamesNoOrders() {
        val r = record(orders = listOf(order(1, "2026-11-26")))
        assertTrue(hearingRows(r, hc(entry("2026-11-26", "1"), extra = mapOf("held" to true)), "2027-01-12", today).isEmpty())
        assertTrue(hearingRows(r, hc(entry("2026-11-26", "1"), extra = mapOf("names_hidden" to true)), null, today).all { it.orders.isEmpty() })
    }

    @Test fun thePriceIsAskedOnlyWhenItCosts() {
        fun price(included: Boolean, credits: Int) = mapOf("included" to included, "credits" to credits.toDouble(), "label" to "x")
        fun o(vararg extra: Pair<String, Any?>) = parseCourtOrder(order(1, null, "available", *extra))
        assertEquals(4, fetchAsk(o("price" to price(false, 4), "cost" to 4.0), null))
        assertNull(fetchAsk(o("price" to price(true, 0)), 4))
        assertNull(fetchAsk(o("price" to price(false, 0)), 4))            // No Charge
        assertEquals(4, fetchAsk(o("cost" to 4.0), null))                 // no price sent: the cost, district too
        assertEquals(2, fetchAsk(o(), 2))
        assertNull(fetchAsk(o(), null))
        assertNull(fetchAsk(parseCourtOrder(order(1, null, "on_file", "price" to price(false, 4))), 4))
    }

    @Test fun detailsRows() {
        val c = parseCase(mapOf("id" to 1.0, "case_no" to "CR/1/2026", "cnr" to "PHHC010000012026", "petitioner" to "X",
            "high_court" to mapOf("facts" to listOf(mapOf("label" to "Court", "value" to "High Court"), mapOf("label" to "District", "value" to "Y")))))
        assertEquals(listOf("Case Number" to "CR/1/2026", "Court" to "High Court"), detailRows(c, today))   // the server's facts only
        val d = parseCase(mapOf("id" to 1.0, "cnr" to "PBLD010012342026", "petitioner" to "X", "stage" to "Evidence", "next_date" to "2027-01-06", "source" to "cnr"))
        assertEquals(listOf("Petitioner", "Stage", "CNR", "Next Date"), detailRows(d, today).map { it.first })
    }
}
