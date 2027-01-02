package com.legumlex.client.feature.associate

import com.legumlex.client.data.team.Sees
import com.legumlex.client.feature.board.BoardAlert
import com.legumlex.client.feature.board.parseHome
import com.legumlex.client.feature.board.RangeDay
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** REQ-184 B: a right not given, or a figure not sent, leaves its part out. */
class AssocHomeTest {
    private val today = LocalDate.parse("2027-01-02")
    private val home = parseHome(mapOf("tiles" to mapOf("diary" to mapOf("ongoing" to 14, "civil" to 10, "criminal" to 3, "ni" to 1), "this_month" to mapOf("hearings" to 5))))
    private val alerts = listOf(BoardAlert(1, "", "", "", "", "board", "2027-01-02 07:10:00", read = false))
    private fun kinds(sees: Sees) = assocTiles(sees, home, alerts, today).map { it.kind }

    @Test fun tiles_follow_the_rights() {
        assertEquals(listOf(AssocTileKind.Diary, AssocTileKind.Month, AssocTileKind.Alerts), kinds(Sees(true, true, false)))
        assertEquals(listOf(AssocTileKind.Diary, AssocTileKind.Alerts), kinds(Sees(true, false, false)))
        assertEquals(listOf(AssocTileKind.Month), kinds(Sees(false, true, false)))
        assertEquals("The latest: today, 7:10 AM", assocTiles(Sees(true, false, false), home, alerts, today).last().line)
    }

    @Test fun new_fields_are_optional() {
        assertNull(home.me); assertNull(home.datesMoved)
        val more = parseHome(mapOf("me" to mapOf("name" to "Rahul", "bar" to null), "tiles" to mapOf("dates_moved" to mapOf("count" to 1))))
        assertEquals("Rahul", more.me?.name); assertEquals("", more.me?.number); assertEquals(1, more.datesMoved)
        assertEquals("Dates Moved", assocTiles(Sees(true, false, false), more, null, today).last().title)
    }

    @Test fun the_ring_and_the_next_line() {
        val per = listedFrom(listOf(RangeDay("2027-01-03", emptyList())), today, 30)
        assertEquals(30, per.size)
        val one = List(30) { if (it == 1 || it == 20) 1 else 0 }
        assertEquals(listOf(RingTick.Week, RingTick.Hearing), ringTicks(one).take(2))
        assertEquals(RingTick.Later, ringTicks(one)[8]); assertEquals(RingTick.Hearing, ringTicks(one)[20])
        assertEquals("Next: tomorrow", nextLine(one, today)); assertEquals("Nothing listed", nextLine(per, today))
        assertEquals("12 Dec 2026", sinceWords("2026-12-12")); assertEquals("", sinceWords(null))
    }

    @Test fun a_right_taken_away_hides_what_was_read_under_it() {
        val days = listOf(RangeDay("2027-01-03", emptyList()))
        assertNull(shownDays(days, Sees(true, false, false)))
        assertEquals(days, shownDays(days, Sees(false, true, false)))
    }

    @Test fun beyond_the_week_the_date_is_given() {
        assertEquals("Next: 22 Jan 2027", nextLine(List(30) { if (it == 20) 1 else 0 }, today))
        assertEquals("Next: Friday", nextLine(List(30) { if (it == 6) 1 else 0 }, today))
    }

    @Test fun a_tile_the_server_left_out_is_not_shown() {
        val only = parseHome(mapOf("tiles" to mapOf("this_month" to mapOf("hearings" to 2))))
        assertEquals(listOf(AssocTileKind.Month), assocTiles(Sees(true, true, false), only, null, today).map { it.kind })
    }
}
