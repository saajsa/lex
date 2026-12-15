package com.legumlex.client.feature.board

import com.legumlex.client.data.auth.SessionEvents
import com.legumlex.client.feature.counsel.CounselReview
import com.legumlex.client.feature.counsel.districtFor
import com.legumlex.client.feature.counsel.reviewOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class Req112Test {
    private val lookup = CnrLookup("L1", 4, 20, CnrPreview("PBLD010012342026", "CC 5/2026", "CC", "A v B", "Ludhiana", "3", "", "2026-12-20", "Evidence"))

    @Test fun paid_lookup_round_trips_inside_its_window_only() {
        val at = 1_000_000L
        val s = PaidStash.encode(lookup, at)
        assertEquals(lookup, PaidStash.decode(s, at + 60_000))
        assertEquals(lookup.copy(case = lookup.case.copy(nextDate = null)), PaidStash.decode(PaidStash.encode(lookup.copy(case = lookup.case.copy(nextDate = null)), at), at))
        assertNull(PaidStash.decode(s, at + 101L * 60_000))   // the server's 2 h is not trusted to the edge
        assertNull(PaidStash.decode(s, at - 1))
        assertNull(PaidStash.decode(null, at)); assertNull(PaidStash.decode("junk", at))
    }

    @Test fun session_ended_while_opening_is_seen() {
        val t0 = System.currentTimeMillis()
        SessionEvents.end()
        assertTrue(SessionEvents.endedSince(t0))
        assertFalse(SessionEvents.endedSince(System.currentTimeMillis() + 5_000))
    }

    @Test fun chambers_never_send_a_blank_over_a_stored_value() {
        assertNull(chambersChanged("Ludhiana", "Ludhiana")); assertNull(chambersChanged("", "")); assertEquals("", chambersChanged("", "Ludhiana"))
        val f = chambersFields("a", chambersChanged("", ""), chambersChanged("141001", ""))
        assertEquals(mapOf("address" to "a", "zip" to "141001"), f)
    }

    @Test fun search_figures_come_from_the_server() {
        assertEquals("Search: 0.6 Credit · Repeat Within A Day Free", searchFooter(6))
        assertEquals("Search: Repeat Within A Day Free", searchFooter(null))
        assertEquals(6, CASE_NUMBER_STEPS.size); assertEquals(16, CNR_LENGTH)
    }

    @Test fun import_not_added_and_cap_are_shown() {
        val done = parseImportDone(mapOf("added" to 50.0, "total" to 50.0, "cnr_max" to 50.0, "not_added_count" to 70.0,
            "not_added" to listOf(mapOf("cnr" to "PB1", "reason" to "One import adds up to 50 cases."))))
        assertEquals("70 cases were not added (one import takes up to 50 new CNRs).\nPB1: One import adds up to 50 cases.", notAddedText(done))
        assertEquals("", notAddedText(parseImportDone(mapOf("added" to 1.0))))
        val p = parsePreview(mapOf("cnr_max" to 50.0, "over_limit" to 70.0, "refused" to 1.0, "cost" to mapOf("cases" to 50.0, "covers" to 10.0)))
        assertEquals(3, previewNotes(p).size)
        assertTrue(previewNotes(p).last().contains("10 of 50"))
        assertTrue(previewNotes(parsePreview(emptyMap())).isEmpty())
    }

    @Test fun alerts_carry_their_read_flag_and_default_to_read() {
        val a = parseAlerts(mapOf("items" to listOf(mapOf("id" to 1.0, "read" to false), mapOf("id" to 2.0, "read" to true), mapOf("id" to 3.0))))
        assertEquals(listOf(false, true, true), a.map { it.read })
    }

    @Test fun home_carries_the_account_state_when_sent() {
        val base = mapOf("profile" to mapOf("name" to "X"))
        assertFalse(parseHome(base).accountSent)
        val h = parseHome(base + ("account" to mapOf("state" to "pending", "title" to "T", "message" to "M")))
        assertTrue(h.accountSent); assertEquals("pending", h.account?.state)
        val cleared = parseHome(base + ("account" to emptyMap<String, Any?>()))
        assertTrue(cleared.accountSent); assertNull(cleared.account)
    }

    @Test fun where_you_practise_is_offered_only_when_the_server_sends_it() {
        val none = reviewOf(mapOf("state" to "Punjab"))
        assertTrue(none.districts.isEmpty()); assertEquals("", districtFor(none, "Punjab", "Moga"))
        val r = reviewOf(mapOf("state" to "Punjab", "district" to "Moga", "districts" to mapOf("Punjab" to listOf("Moga", "Ludhiana"), "Haryana" to listOf("Hisar"))))
        assertEquals("Moga", r.district); assertEquals("Moga", districtFor(r, "Punjab", "Moga"))
        assertEquals("", districtFor(r, "Haryana", "Moga"))   // a state change drops a district that no longer fits
    }

    @Test fun a_failed_approve_says_what_the_server_said() {
        assertEquals("Your response could not be sent. Please check your connection and try again.", com.legumlex.client.feature.notices.approveMessage(java.io.IOException()))
    }

    @Test fun a_chambers_profile_carries_the_stored_fields_when_sent() {
        val h = parseHome(mapOf("profile" to mapOf("address" to "214", "city" to "Ludhiana", "zip" to "141001")))
        assertEquals(Triple("214", "Ludhiana", "141001"), Triple(h.profile.address, h.profile.city, h.profile.zip))
    }
}
