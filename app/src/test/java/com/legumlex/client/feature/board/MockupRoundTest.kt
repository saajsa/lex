package com.legumlex.client.feature.board

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate

/** The Home, Calendar and court-waiting changes of 20 Dec 2026 (owner, from the mock-up). */
class MockupRoundTest {
    @Test fun oneTickAYear() {
        assertEquals(14, yearTicks(14)); assertEquals(1, yearTicks(0)); assertEquals(MAX_YEAR_TICKS, yearTicks(52)); assertEquals(12, yearTicks(null))
        assertEquals("14 years at the Bar", yearsLine(14)); assertEquals("1 year at the Bar", yearsLine(1))
    }

    @Test fun theWeekTurnsOnADragOrAFlick() {
        assertEquals(1, weekTurns(-100f, 400f, 0f, 2f))          // past 22% to the left: the next week
        assertEquals(-1, weekTurns(100f, 400f, 0f, 2f))
        assertEquals(0, weekTurns(-60f, 400f, 0f, 2f))           // short and slow: springs back
        assertEquals(1, weekTurns(-30f, 400f, -1000f, 2f))       // a flick
        assertEquals(0, weekTurns(-30f, 0f, -1000f, 2f))         // not measured yet
    }

    @Test fun monthsAndDays() {
        val d = LocalDate.of(2026, 12, 20)
        assertEquals(LocalDate.of(2026, 11, 1), monthJump(d, -1)); assertEquals(LocalDate.of(2027, 1, 1), monthJump(d, 1))
        assertEquals(1, dayDirection(d, d.plusDays(3))); assertEquals(-1, dayDirection(d, d.minusDays(1))); assertEquals(0, dayDirection(null, d)); assertEquals(0, dayDirection(d, d))
    }

    @Test fun courtFailures() {
        assertEquals(CourtFail.NoAnswer, courtFail(java.net.SocketTimeoutException()))
        assertEquals(CourtFail.NoConnection, courtFail(java.net.UnknownHostException()))
        assertNull(courtFail(IllegalStateException("refused")))
        assertEquals("Nothing Charged", courtFailChip(CourtFail.NoConnection)); assertNull(courtFailChip(CourtFail.NoAnswer))
        assertEquals("Words from the server", courtFailText(CourtFail.ServerDown, "Words from the server").second)
        assertEquals("You Stopped Waiting", courtFailText(CourtFail.Stopped, null).first)
    }
}
