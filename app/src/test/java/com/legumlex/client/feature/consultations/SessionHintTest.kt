package com.legumlex.client.feature.consultations

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDateTime

/** REQ-072 W2-1: a video session's hint goes by the calendar date, not a 24-hour count. */
class SessionHintTest {
    private val now = LocalDateTime.of(2026, 12, 5, 22, 10)

    @Test fun tomorrow_evening_is_tomorrow_not_today() {
        assertEquals("Session tomorrow", sessionHint(LocalDateTime.of(2026, 12, 6, 20, 0), now))
    }
    @Test fun later_today() { assertEquals("Session today", sessionHint(LocalDateTime.of(2026, 12, 5, 23, 30), now)) }
    @Test fun within_the_hour() { assertEquals("Session starts in under an hour", sessionHint(LocalDateTime.of(2026, 12, 5, 22, 40), now)) }
    @Test fun started() { assertEquals("Session is live now", sessionHint(LocalDateTime.of(2026, 12, 5, 22, 0), now)) }
    @Test fun further_off_says_nothing() { assertNull(sessionHint(LocalDateTime.of(2026, 12, 7, 9, 0), now)) }
}
