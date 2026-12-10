package com.legumlex.client.feature.digital_office

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

/** REQ-072 D4: the banner counts down with no em dash, and shows no countdown once the turn has run out. */
class TurnLineTest {
    @Test fun counts_down_while_time_is_left() {
        assertEquals("Send your request: 4:59 left", turnLine(299))
        assertEquals("Send your request: 0:01 left", turnLine(1))
    }

    @Test fun expired_turn_shows_no_countdown() {
        assertEquals("Your turn has passed. Open to see the queue.", turnLine(0))
        assertFalse(turnLine(0).contains("0:00"))
    }

    @Test fun no_em_dash() { assertFalse(turnLine(120).contains("\u2014")) }

    @Test fun prompted_sheet_offers_sending_only_while_time_is_left() {
        val live = promptCopy(65)
        assertEquals("IT'S YOUR TURN", live.eyebrow); assertEquals("1:05 left to send your request", live.headline)
        assertEquals(true, live.canSend)
        val gone = promptCopy(0)
        assertEquals("TURN PASSED", gone.eyebrow); assertEquals("Your turn has passed", gone.headline)
        assertFalse(gone.canSend); assertFalse(gone.note.contains("If the window expires"))
    }
}
