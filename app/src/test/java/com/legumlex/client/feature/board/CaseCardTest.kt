package com.legumlex.client.feature.board

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** The case page head of 20 Dec 2026 (owner): the case card's helpers and the hearing row's business line. */
class CaseCardTest {
    @Test fun cnrReadsInItsParts() {
        assertEquals("PBPT 02 000077 2024", cnrGrouped("PBPT020000772024"))
        assertEquals("PBPT 02 000077 2024", cnrGrouped("PBPT02 0000772024"))
        assertEquals("HAND-12", cnrGrouped("HAND-12"))          // any other form is left as it is
    }

    @Test fun nextCaseFollowsTheDiary() {
        assertEquals(7, nextAfter(listOf(3, 9, 7, 1), 9))
        assertNull(nextAfter(listOf(3, 9, 7, 1), 1))              // last on the page
        assertNull(nextAfter(listOf(3, 9), 5))                    // not on it
    }

    @Test fun partiesShrinkThenStop() {
        assertEquals(28 to 2, PARTY_STEPS.first()); assertEquals(16 to 3, PARTY_STEPS.last())
        assertEquals(1, nextPartyStep(0, overflowed = true))
        assertEquals(0, nextPartyStep(0, overflowed = false))
        assertEquals(PARTY_STEPS.lastIndex, nextPartyStep(PARTY_STEPS.lastIndex, overflowed = true))
    }

    @Test fun aHearingCarriesItsBusiness() {
        val today = java.time.LocalDate.of(2026, 12, 20)
        val rec = parseRecord(mapOf("listings" to listOf(
            mapOf("date" to "2026-12-17", "purpose" to "Issues", "business" to "  Issues framed.  ", "next_date" to "2026-12-21", "next_purpose" to "Issues"),
            mapOf("date" to "2026-11-03", "purpose" to "Evidence", "business" to ""),
        )))
        val rows = timelineRows(rec, "2026-12-21", today)
        assertEquals("UPCOMING", rows[0].eyebrow); assertNull(rows[0].business)
        assertEquals("Issues framed.", rows[1].business); assertNull(rows[1].meta)
        assertNull(rows[2].business)                              // blank is no line
    }
}
