package com.legumlex.client.feature.counsel

import com.legumlex.client.feature.board.AccountNotice
import com.legumlex.client.feature.board.VerifyNeeds
import com.legumlex.client.feature.board.parseAccountNotice
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** REQ-116: the stages the server names, what each locks, the certificate endpoints' answer and the wizard's steps. */
class VerificationTest {
    private fun n(state: String) = AccountNotice(state, "T", "M")

    @Test fun the_account_notice_carries_each_stage() {
        for (s in listOf("unverified", "in_review", "verified")) {
            val a = parseAccountNotice(mapOf("state" to s, "code" to "pending_approval", "title" to "Verify Your Account", "message" to "Words."))
            assertEquals(s, a?.state); assertEquals("Verify Your Account", a?.title); assertEquals("Words.", a?.message)
        }
    }

    @Test fun unverified_and_in_review_lock_paid_actions_verified_does_not() {
        assertTrue(n("unverified").awaitsApproval()); assertTrue(n("in_review").awaitsApproval()); assertTrue(n("pending").awaitsApproval())
        assertFalse(n("verified").awaitsApproval()); assertFalse(n("suspended").awaitsApproval()); assertFalse(null.awaitsApproval())
    }

    @Test fun only_verified_draws_the_mark_and_only_unverified_offers_the_certificate() {
        assertTrue(n("verified").isVerified()); assertFalse(n("in_review").isVerified()); assertFalse(n("unverified").isVerified()); assertFalse(null.isVerified())
        assertTrue(n("unverified").canAddCertificate()); assertFalse(n("in_review").canAddCertificate()); assertFalse(n("verified").canAddCertificate())
    }

    @Test fun each_stage_names_its_own_lock_word() {
        assertEquals("Verify To Unlock", lockLabel("unverified"))
        assertEquals("Verification In Review", lockLabel("in_review"))
        assertEquals("Awaiting Approval", lockLabel("pending"))
        assertNull(lockLabel("verified")); assertNull(lockLabel(null))
    }

    @Test fun the_certificate_answer_is_parsed_and_null_when_there_is_none() {
        val v = verificationOf(mapOf("verification" to mapOf("state" to "in_review", "title" to "Verification In Review", "message" to "Checking.", "certificate" to true)))
        assertEquals(Verification("in_review", "Verification In Review", "Checking.", true), v)
        assertNull(verificationOf(mapOf("verification" to null)))
        assertNull(verificationOf(mapOf("verification" to mapOf("title" to "x"))))
        assertNull(verificationOf(null))
    }

    @Test fun a_stage_becomes_the_banner_state() {
        assertEquals(AccountNotice("unverified", "Verify Your Account", "Add it."), noticeFor(Verification("unverified", "Verify Your Account", "Add it.", false)))
        assertNull(noticeFor(null))
    }

    @Test fun verify_required_is_a_refusal_the_paywall_knows() {
        assertEquals("verify_required", CODE_VERIFY_REQUIRED)
        assertTrue("verify_required" in com.legumlex.client.feature.board.PAYWALL_CODES)
        val p = com.legumlex.client.feature.board.parsePaywall(mapOf("code" to "verify_required", "title" to "Verify Your Account", "line" to "Add your certificate.", "action" to "none"))
        assertEquals("verify_required", p?.code)
    }

    @Test fun the_wizard_has_no_pan_step_and_ends_on_an_optional_certificate() {
        assertEquals(listOf("Details", "Mobile", "Confirm", "Certificate"), Steps)
        assertFalse(Steps.any { it.contains("PAN", ignoreCase = true) })
        assertEquals(Steps.lastIndex, STEP_CERTIFICATE)
        assertTrue(STEP_DETAILS < STEP_MOBILE && STEP_MOBILE < STEP_CONFIRM && STEP_CONFIRM < STEP_CERTIFICATE)
    }

    @Test fun a_refusal_for_a_certificate_keeps_the_servers_words() {
        val e = CounselRefused("certificate", "", "That file is not a certificate.")
        assertEquals("That file is not a certificate.", e.counselRefusal("fallback").message)
        assertEquals(RefusalWay.None, refusalWay(e))
    }
}

/** REQ-116 A2: the New Test Lead bypass is reachable only behind BuildConfig.DEBUG, at every call site. */
class DevLeadDebugOnlyTest {
    private fun src(p: String) = java.io.File("src/main/java/com/legumlex/client/$p").readText()

    @Test fun the_call_sites_are_guarded_by_debug() {
        val repo = src("data/auth/AuthRepository.kt").substringAfter("fun signInDevLead")
        assertTrue(repo.indexOf("if (!com.legumlex.client.BuildConfig.DEBUG)") in 0 until repo.indexOf("devLeadSession"))
        val vm = src("feature/auth/LoginViewModel.kt").substringAfter("fun onDevLead")
        assertTrue(vm.indexOf("if (!com.legumlex.client.BuildConfig.DEBUG) return") in 0 until vm.indexOf("signInDevLead"))
        val screen = src("feature/auth/EntryScreen.kt")
        assertTrue(screen.contains("if (BuildConfig.DEBUG) entries + (\"New Test Lead\""))
        assertTrue(screen.contains("if (BuildConfig.DEBUG) DebugSignIns("))
        assertTrue(screen.contains("if (BuildConfig.DEBUG && devLead)"))
    }

    @Test fun nothing_else_calls_the_endpoint() {
        val users = java.io.File("src/main/java/com/legumlex/client").walkTopDown().filter { it.extension == "kt" && it.readText().contains("devLeadSession(") }.map { it.name }.sorted().toList()
        assertEquals(listOf("ApiService.kt", "AuthRepository.kt"), users)
    }
}
