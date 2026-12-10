package com.legumlex.client.feature.consultations

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

/** REQ-072 D5: resolved is Closed, Resolved, Released, Cancelled, Rejected or converted; status, not the clock, decides. */
class ConsultationCountsTest {
    private val now = LocalDateTime.of(2026, 12, 5, 16, 0)
    private fun status(
        raw: String = "Open", req: String = "approved", ack: Boolean = true, linked: Boolean = false,
        kind: ConsultationKind = ConsultationKind.values().first { it != ConsultationKind.DIGITAL_OFFICE },
        date: LocalDate? = null, time: LocalTime? = null,
    ) = deriveStatus("", raw, req, ack, linked, kind, 0, date, time, now)

    private val resolvedSet = setOf(ConsultationStatus.CLOSED, ConsultationStatus.COMPLETED, ConsultationStatus.CANCELLED,
        ConsultationStatus.DECLINED, ConsultationStatus.CONVERTED)

    @Test fun the_resolved_statuses() {
        listOf(status(raw = "Closed"), status(raw = "Resolved"), status(raw = "Released"), status(raw = "Cancelled"),
            status(req = "rejected"), status(raw = "Rejected"), status(raw = "Responded"), status(raw = "Answered"),
            status(raw = "Completed"), status(linked = true)).forEach { assertTrue("$it", it in resolvedSet) }
    }

    @Test fun an_open_one_is_not_resolved() {
        assertTrue(status() !in resolvedSet)
    }

    @Test fun a_video_session_past_its_hour_is_not_completed_by_the_clock() {
        val past = status(kind = ConsultationKind.DIGITAL_OFFICE, date = now.toLocalDate(), time = LocalTime.of(10, 0))
        assertTrue("$past", past !in resolvedSet)
        assertEquals(ConsultationStatus.COMPLETED,
            status(raw = "Closed", kind = ConsultationKind.DIGITAL_OFFICE, date = now.toLocalDate(), time = LocalTime.of(10, 0)))
    }

    @Test fun a_video_session_is_live_in_its_hour_and_scheduled_before_it() {
        val d = now.toLocalDate()
        assertEquals(ConsultationStatus.LIVE_NOW, status(kind = ConsultationKind.DIGITAL_OFFICE, date = d, time = LocalTime.of(15, 30)))
        assertEquals(ConsultationStatus.LIVE_NOW, status(kind = ConsultationKind.DIGITAL_OFFICE, date = d, time = LocalTime.of(16, 10)))
        assertEquals(ConsultationStatus.SCHEDULED, status(kind = ConsultationKind.DIGITAL_OFFICE, date = d, time = LocalTime.of(17, 0)))
    }

    @Test fun header_sets_add_up() {
        val s = SmartSections(emptyList(), emptyList(), emptyList(), emptyList(), emptyList())
        assertEquals(s.total, s.open + s.resolved)
    }
}
