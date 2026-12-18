package com.legumlex.client.feature.counsel

import com.legumlex.client.feature.board.AccountNotice
import com.legumlex.client.feature.board.VerifyNeeds
import com.legumlex.client.feature.board.parseAccountNotice
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** REQ-116 A4: Verified needs the certificate and the PAN; the checklist, the notice's title and the PAN field. */
class VerifyPanTest {
    // --- REQ-116 A4: certificate and PAN ---

    private fun v(cert: Boolean, pan: Boolean, msg: String = "Add it.", state: String = if (cert && pan) "in_review" else "unverified") =
        Verification(state, "Verify Your Account", msg, cert, pan, needs = VerifyNeeds(!cert, !pan))

    @Test fun needs_and_pan_are_read_from_the_answer_and_the_notice() {
        val a = verificationOf(mapOf("verification" to mapOf("state" to "unverified", "title" to "T", "message" to "M", "certificate" to true, "pan" to false,
            "needs" to mapOf("certificate" to false, "pan" to true))))!!
        assertTrue(a.certificate); assertFalse(a.pan); assertEquals(VerifyNeeds(false, true), a.needs); assertEquals("", a.panShown)
        val masked = verificationOf(mapOf("verification" to mapOf("state" to "in_review", "pan" to "AAXXX1161K")))!!
        assertTrue(masked.pan); assertEquals("AAXXX1161K", masked.panShown)
        assertEquals(VerifyNeeds(true, true), parseAccountNotice(mapOf("state" to "unverified", "needs" to mapOf("certificate" to true, "pan" to true)))?.needs)
        assertNull(parseAccountNotice(mapOf("state" to "unverified"))?.needs)
        assertEquals(VerifyNeeds(false, true), noticeFor(a)?.needs)
    }

    @Test fun the_checklist_says_where_each_stands() {
        assertEquals(listOf("Needed", "Needed"), checklist(v(false, false)).map { it.status }); assertEquals("0 of 2", checkCount(checklist(v(false, false))))
        assertEquals(listOf("On File", "Needed"), checklist(v(true, false)).map { it.status }); assertEquals("1 of 2", checkCount(checklist(v(true, false))))
        assertEquals(listOf("Needed", "On File"), checklist(v(false, true)).map { it.status })
        assertEquals(listOf("In Review", "On File"), checklist(v(true, true)).map { it.status }); assertEquals("2 of 2", checkCount(checklist(v(true, true))))
        val refused = checklist(v(false, true, "Your certificate was not accepted: Not legible. Add your Bar Council certificate."))
        assertEquals("Not Accepted", refused[0].status); assertTrue(refused[0].refused); assertFalse(refused[0].done); assertEquals("1 of 2", checkCount(refused))
    }

    @Test fun the_notice_title_and_action_say_what_is_missing() {
        fun n(c: Boolean, p: Boolean, msg: String = "M") = AccountNotice("unverified", "Verify Your Account", msg, VerifyNeeds(c, p))
        assertEquals("Certificate And PAN Needed", verifyTitle(n(true, true))); assertEquals("Add Certificate And PAN", verifyAction(n(true, true)))
        assertEquals("Certificate Needed", verifyTitle(n(true, false))); assertEquals("Add Certificate", verifyAction(n(true, false)))
        assertEquals("PAN Needed", verifyTitle(n(false, true))); assertEquals("Add PAN", verifyAction(n(false, true)))
        assertEquals("Certificate Not Accepted", verifyTitle(n(true, false, "Your certificate was not accepted: blurred. Add your Bar Council certificate.")))
        // an older server without needs: the certificate, as before; other stages keep the server's title
        assertEquals("Certificate Needed", verifyTitle(AccountNotice("unverified", "Verify Your Account", "M"))); assertEquals("Add Certificate", verifyAction(null))
        assertEquals("Verification In Review", verifyTitle(AccountNotice("in_review", "Verification In Review", "M", VerifyNeeds(false, false))))
    }

    @Test fun a_rejected_certificate_keeps_the_account_open() {
        // A4: the server answers unverified (code pending_approval), never registration_rejected: the stage is Open and Verify is offered.
        val n = parseAccountNotice(mapOf("state" to "unverified", "code" to "pending_approval", "title" to "Verify Your Account",
            "message" to "Your certificate was not accepted: Not legible. Add your Bar Council certificate to verify your account.", "needs" to mapOf("certificate" to true, "pan" to false)))!!
        assertTrue(n.canAddCertificate()); assertTrue(n.awaitsApproval()); assertNull(com.legumlex.client.feature.board.shownNotice(n))
        assertEquals("Certificate Not Accepted", verifyTitle(n)); assertEquals("Add Certificate", verifyAction(n))
    }

    @Test fun the_pan_is_checked_like_the_server_and_is_optional() {
        assertEquals("", panProblem("")); assertEquals("", panProblem("ABCDE1234F")); assertEquals("", panProblem("abcde1234f"))
        assertEquals("The PAN should be ten characters, like ABCDE1234F.", panProblem("ABCDE1234"))
        assertEquals("The PAN should be ten characters, like ABCDE1234F.", panProblem("1234567890"))
        assertEquals(mapOf("pan_number" to "ABCDE1234F"), panField(mapOf("pan_number" to " abcde1234f ")))
        assertEquals(emptyMap<String, String>(), panField(mapOf("pan_number" to "")))
        val r = reviewOf(mapOf("pan_number" to "ABCDE1234F", "pan_locked" to true, "pan_asked" to true))
        assertEquals("ABCDE1234F", r.pan); assertTrue(r.panLocked); assertTrue(r.panAsked)
    }
}
