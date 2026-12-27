package com.legumlex.client.feature.board

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DateMarkTest {
    private val mark = "Not confirmed by the court"
    private val marked = mapOf("id" to 1.0, "next_date" to "2027-01-12", "date_mark" to mark, "stage" to "$mark · Arguments")
    private val plain = mapOf("id" to 2.0, "next_date" to "2027-01-12", "stage" to "Evidence")
    private fun range(vararg items: Map<String, Any?>) = parseRange(mapOf("days" to listOf(mapOf("date" to "2027-01-12", "items" to items.toList()))))

    @Test fun theMarkIsParsedAndShownOnce() {
        val c = parseCase(marked)
        assertEquals(mark, c.dateMark)
        assertEquals("Arguments", c.stage)
        assertEquals("", parseCase(marked + ("stage" to mark)).stage)
        assertNull(parseCase(plain).dateMark)
        assertNull(markedDateLine(parseCase(plain)))
    }

    @Test fun aDayWithOnlyAMarkedCase() {
        assertEquals("1 not confirmed by the court", daySubline(0, false, null, 1))
        assertEquals("1 not confirmed by the court in these days.", rangeSummary(range(marked)))
        val days = mapOf("days" to listOf(mapOf("date" to "2027-01-12", "listed" to 0.0, "not_confirmed" to 1.0)))
        assertEquals(1, parseDays(days, "not_confirmed")["2027-01-12"])
        val h = parseHome(mapOf("tiles" to mapOf("this_month" to mapOf("not_confirmed" to 1.0))))
        assertEquals("1 not confirmed by the court", busiestLine(h.tiles))
    }

    @Test fun aDayWithBoth() {
        assertEquals("1 case · 1 not confirmed by the court", daySubline(1, false, null, 1))
        assertEquals("1 listing in these days. The PDF leaves out the days with none. 1 not confirmed by the court.", rangeSummary(range(plain, marked)))
    }

    @Test fun withoutTheFieldsAsBefore() {
        assertEquals("0 cases", daySubline(0, false, null))
        assertEquals("Nothing listed yet", busiestLine(parseHome(emptyMap()).tiles))
        assertEquals("Evidence", parseCase(plain).stage)
        assertEquals("1 listing in these days. The PDF leaves out the days with none.", rangeSummary(range(plain)))
    }
}
