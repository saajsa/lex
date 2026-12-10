package com.legumlex.client.feature.home

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

/** REQ-072 D3: "Now" only inside the event's window; after it, "Earlier Today". */
class TodayChipTest {
    private val day = LocalDate.of(2026, 12, 5)
    private fun at(h: Int, m: Int) = LocalDateTime.of(day, LocalTime.of(h, m))
    private fun hearing(t: LocalTime?) = NextEvent.Hearing(1, 2, "A v B", null, day, t, null, null)
    private fun appt(t: LocalTime?, end: LocalTime? = null, dur: Int? = null) =
        NextEvent.Appointment(1, null, null, null, day, t, end, dur, null, null, false, false)

    @Test fun hearing_counts_down_then_is_now_for_two_hours_then_earlier_today() {
        val h = hearing(LocalTime.of(10, 30))
        assertEquals("Today", todayChipLabel(h, at(8, 0)))
        assertEquals("In 30 Min", todayChipLabel(h, at(10, 0)))
        assertEquals("Now", todayChipLabel(h, at(10, 30)))
        assertEquals("Now", todayChipLabel(h, at(12, 29)))
        assertEquals("Earlier Today", todayChipLabel(h, at(12, 30)))
        assertEquals("Earlier Today", todayChipLabel(h, at(19, 54)))
    }

    @Test fun appointment_window_is_its_end_then_duration_then_an_hour() {
        assertEquals("Now", todayChipLabel(appt(LocalTime.of(15, 0), end = LocalTime.of(15, 30)), at(15, 29)))
        assertEquals("Earlier Today", todayChipLabel(appt(LocalTime.of(15, 0), end = LocalTime.of(15, 30)), at(15, 30)))
        assertEquals("Now", todayChipLabel(appt(LocalTime.of(15, 0), dur = 45), at(15, 44)))
        assertEquals("Earlier Today", todayChipLabel(appt(LocalTime.of(15, 0), dur = 45), at(15, 45)))
        assertEquals("Earlier Today", todayChipLabel(appt(LocalTime.of(15, 0)), at(16, 0)))
    }

    @Test fun no_time_never_says_now() {
        assertEquals("Today", todayChipLabel(hearing(null), at(23, 0)))
    }

    @Test fun last_seconds_before_start_say_one_minute() {
        assertEquals("In 1 Min", todayChipLabel(hearing(LocalTime.of(10, 0)), LocalDateTime.of(day, LocalTime.of(9, 59, 30))))
    }
}
