package com.legumlex.client.feature.counsel

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CounselSignUpLogicTest {
    @Test fun back_goes_one_step_and_leaves_from_the_ends() {
        assertEquals(CounselScreen.Mobile, counselBack(CounselScreen.Confirm))
        assertEquals(CounselScreen.Mobile, counselBack(CounselScreen.Code))
        assertEquals(CounselScreen.Practice, counselBack(CounselScreen.Mobile))
        assertEquals(CounselScreen.Enrol, counselBack(CounselScreen.Practice))
        listOf(CounselScreen.Intro, CounselScreen.Enrol, CounselScreen.Welcome, CounselScreen.Verify, CounselScreen.Sent).forEach { assertNull(counselBack(it)) }
    }

    @Test fun the_step_line_nodes_open_their_screens_and_never_google() {
        assertNull(counselNode(0))
        COUNSEL_STEPS.indices.drop(1).forEach { assertEquals(it, counselNode(it)!!.step) }
    }

    @Test fun each_outcome_offers_its_way() {
        listOf("client", "counsel", "pending").forEach { assertEquals(IntroWay.SignIn, introWay(it)) }
        assertEquals(IntroWay.ClientFirst, introWay("client_first"))
        assertEquals(IntroWay.Resubmit, introWay("rejected"))
        listOf("staff", "company", "new", "error").forEach { assertEquals(IntroWay.None, introWay(it)) }
    }

    @Test fun the_roll_answer_decides_the_next_screen() {
        val m = RollMatch("Asha Rao", "Kharar", "SAS Nagar", "Punjab")
        assertEquals(m, rollStep(RollAnswer(m, false, "")).hit)
        assertNull(rollStep(RollAnswer(m, true, "")).hit)
        assertEquals("not_on_roll", rollStep(RollAnswer(null, false, "")).choice)
        val f = mutableMapOf("full_name" to "Typed")
        rollFill(f, m, nameLocked = true)
        assertEquals("Typed", f["full_name"]); assertEquals("Punjab", f["state"]); assertEquals("SAS Nagar", f["district"])
    }

    @Test fun the_number_step_asks_for_what_is_missing() {
        assertEquals("Please give the State Bar Code, the Roll No. and the Year.", enrolProblem(mapOf("enrol_code" to "PH")))
        val f = mapOf("enrol_code" to "D", "enrol_number" to "12", "enrol_year" to "2019")
        assertEquals("Please name the state bar council.", enrolProblem(f))
        assertEquals("", enrolProblem(f + ("state_bar_council" to "Bar Council of Delhi")))
    }

    @Test fun a_refused_submit_goes_back_to_the_field() {
        assertEquals(CounselScreen.Enrol, refusedScreen("review", ""))
        assertEquals(CounselScreen.Practice, refusedScreen("submit", "pan_taken"))
        assertEquals(CounselScreen.Mobile, refusedScreen("submit", "phone_verify"))
        assertNull(refusedScreen("submit", ""))
        assertEquals("+91 98765 43210", shownPhone("+919876543210"))
    }
}
