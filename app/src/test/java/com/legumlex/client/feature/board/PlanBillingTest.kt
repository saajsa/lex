package com.legumlex.client.feature.board

import com.squareup.moshi.Moshi
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** REQ-118 phase 3: credit_view.plan parsing and state, the Play offer choice, and the purchase → server verify flow (fakes). */
class PlanBillingTest {
    private fun json(s: String): Any? = Moshi.Builder().build().adapter(Any::class.java).fromJson(s)

    private val trialPlay = """{"state":"ok","plan":{"code":"plan50","name":"Plan","price":399,"cases_cap":50,"cases_used":12,"status":"trial","source":"play",
        "period_end":"2027-01-01 10:00:00","trial_available":false,"trial_days":14,"live_cases":55,
        "play":{"product_id":"counsel_plan","base_plan_ids":{"plan50":"plan50-monthly","plan25":"plan25-monthly"},"offer_id":"trial14","obfuscated_account_id":"abc"},
        "catalog":[{"code":"plan50","name":"Plan","price":399,"cases_cap":50},{"code":"plan25","name":"Small","price":249,"cases_cap":25}]}}"""

    @Test fun parsesThePlanThePlayBlockAndTheCatalog() {
        val p = parseCreditView(json(trialPlay)).plan!!
        assertEquals("trial", p.status); assertTrue(p.isLive()); assertEquals("Free Trial", planBadge(p.status))
        assertEquals("plan50-monthly", p.play!!.basePlanIds["plan50"]); assertEquals("trial14", p.play!!.offerId); assertEquals("abc", p.play!!.accountId)
        assertEquals(listOf("plan50", "plan25"), p.catalog.map { it.code }); assertEquals(25, p.catalog[1].casesCap)
        assertEquals(5, planAbove(p)); assertEquals("1 Jan 2027", planDay(p.periodEnd))
    }

    @Test fun plansOffMeansNoPlanAndOlderServersParse() {
        assertNull(parseCreditView(json("""{"state":"ok","plan":null}""")).plan)
        assertNull(parseCreditView(json("""{"state":"ok"}""")).plan)
        val p = parsePlan(json("""{"status":"none","trial_available":true,"trial_days":14}"""))!!
        assertFalse(p.isLive()); assertNull(p.play); assertEquals(0, planAbove(p)); assertEquals("No Plan", planBadge("none"))
    }

    @Test fun badgesFollowTheWebAndUnknownShowsAsSent() {
        assertEquals(listOf("Active", "Payment Due", "On Hold", "Cancelled", "Ended", "Paused Later"),
            listOf("active", "grace", "on_hold", "cancelled", "expired", "paused_later").map(::planBadge))
        assertFalse(parsePlan(json("""{"status":"on_hold","cases_cap":50,"live_cases":60}"""))!!.let { it.isLive() || planAbove(it) > 0 })
    }

    @Test fun baseplanIdsAsAListMatchByCode() {
        val p = parsePlan(json("""{"status":"none","play":{"product_id":"counsel_plan","base_plan_ids":["plan50-monthly","plan25-monthly"]}}"""))!!
        assertEquals("plan25-monthly", p.play!!.basePlanIds["plan25"]); assertNull(p.play!!.offerId)
    }

    private val offers = listOf(PlayOffer("plan50-monthly", null, "t50", "₹399.00"), PlayOffer("plan50-monthly", "trial14", "t50trial", "₹399.00"), PlayOffer("plan25-monthly", null, "t25", "₹249.00"))

    @Test fun theTrialOfferOnlyWhileTheServerSaysSo() {
        assertEquals("t50", pickOffer(offers, "plan50-monthly", "trial14", trialAvailable = true)!!.token)   // never the trial on the 50-case plan
        assertEquals("t50", pickOffer(offers, "plan50-monthly", "trial14", trialAvailable = false)!!.token)
        assertEquals("t25", pickOffer(offers, "plan25-monthly", "trial14", trialAvailable = true)!!.token)   // Play has no trial here: the base plan
        assertNull(pickOffer(offers, "plan99-monthly", null, false))
    }

    @Test fun trialOnlyWithThe25CasePlanAndNothingMissing() {
        val play = ""","play":{"product_id":"c","base_plan_ids":["plan25-monthly"],"offer_id":"trial14"}"""
        val ok = parsePlan(json("""{"status":"none","trial_available":true$play}"""))!!
        assertTrue(ok.trialFor("plan25")); assertFalse(ok.trialFor("plan50"))
        val named = parsePlan(json("""{"status":"none","trial_available":true,"trial_plan":"plan50"$play}"""))!!
        assertFalse(named.trialFor("plan50")); assertEquals("plan25", named.trialCode())
        val needs = parsePlan(json("""{"status":"none","trial_available":true,"trial_needs":["verify","case"]$play}"""))!!
        assertEquals(listOf("verify", "case"), needs.trialNeeds); assertFalse(needs.trialFor("plan25"))
        assertTrue(parsePlan(json("""{"status":"none"}"""))!!.trialNeeds.isEmpty())
    }

    private class Fake(val answer: (String) -> Result<PlanView?>) : PlanVerifier {
        val sent = mutableListOf<Triple<String, String, String>>()
        override suspend fun verify(productId: String, basePlanId: String, token: String): Result<PlanView?> { sent += Triple(productId, basePlanId, token); return answer(token) }
    }

    private val active = parsePlan(json("""{"status":"active","source":"play","cases_cap":50}"""))

    @Test fun onlyPurchasedUnacknowledgedPlanPurchasesGoToTheServer() = runBlocking {
        val f = Fake { Result.success(active) }
        val r = verifyPurchases(listOf(
            PlayPurchase("a", listOf("counsel_plan"), purchased = true, acknowledged = false),
            PlayPurchase("pending", listOf("counsel_plan"), purchased = false, acknowledged = false),
            PlayPurchase("done", listOf("counsel_plan"), purchased = true, acknowledged = true),
            PlayPurchase("other", listOf("credits_100"), purchased = true, acknowledged = false),
        ), "counsel_plan", "plan50-monthly", f)
        assertEquals(listOf(Triple("counsel_plan", "plan50-monthly", "a")), f.sent)
        assertEquals("active", r!!.getOrNull()!!.status)
    }

    @Test fun nothingToSendIsNullAndAFailureIsKept() = runBlocking {
        assertNull(verifyPurchases(emptyList(), "counsel_plan", "", Fake { error("never") }))
        val f = Fake { t -> if (t == "bad") Result.failure(IllegalStateException("422 play_invalid")) else Result.success(active) }
        val r = verifyPurchases(listOf(PlayPurchase("bad", listOf("counsel_plan"), true, false), PlayPurchase("good", listOf("counsel_plan"), true, false)), "counsel_plan", "", f)
        assertEquals(2, f.sent.size); assertTrue(r!!.isFailure)
    }

    @Test fun subscribeRefusalAsCodeOrObjectAndWhoCancelsWhere() {
        assertEquals("verify_required", parsePlan(json("""{"status":"none","subscribe_refusal":"verify_required"}"""))!!.subscribeRefusal)
        val o = parsePlan(json("""{"status":"none","subscribe_refusal":{"code":"suspended","message":"Your account is suspended."}}"""))!!
        assertEquals("suspended", o.subscribeRefusal); assertEquals("Your account is suspended.", o.subscribeRefusalMessage)
        assertNull(parsePlan(json("""{"status":"none","subscribe_refusal":null}"""))!!.subscribeRefusal)
        fun p(st: String, src: String) = parsePlan(json("""{"status":"$st","source":"$src","cases_cap":50}"""))!!
        assertTrue(cancelInApp(p("trial", "trial"))); assertTrue(cancelInApp(p("active", "admin"))); assertTrue(cancelInApp(p("grace", "razorpay")))
        assertFalse(cancelInApp(p("active", "play"))); assertFalse(cancelInApp(p("cancelled", "trial")))
        val gone = parsePlan(json("""{"status":"active","source":"razorpay","cases_cap":50,"renews":false,"period_end":"2027-01-18"}"""))!!
        assertFalse(gone.renews); assertFalse(cancelInApp(gone)); assertTrue(p("active", "razorpay").renews)
        assertEquals("Cancel your plan? It stays until 18 Jan 2027 and does not renew.", cancelAsk(gone.copy(renews = true)))
        assertEquals("Cancel this plan? It ends now.", cancelAsk(p("active", "admin")))
    }

    @Test fun rupeesAsTheWebShowsThem() {
        assertEquals("₹399", planRupees(399.0)); assertEquals("₹249", planRupees(249.0))
        assertTrue(planRupees(399.5).startsWith("₹399.5"))
    }

    // REQ-118 A2: the Credits screen's Plan card
    private fun card(status: String, code: String? = "plan50", source: String? = "play", renews: Boolean = true, end: String? = "2027-01-18 10:00:00") =
        PlanView(code, if (code == "plan25") "Small" else "Plan", 399.0, 50, null, status, source, end, false, 14, null, emptyList(), null, renews = renews)

    @Test fun planCardLabelsAndLines() {
        card("active").let { assertEquals("Plan", planCardTitle(it)); assertEquals("Active", planCardState(it)); assertEquals("Renews 18 Jan 2027", planCardLine(it)); assertEquals("Change Plan", planCardButton(it)) }
        assertEquals("Upgrade", planCardButton(card("active", code = "plan25")))
        assertEquals("Ends 18 Jan 2027, Will Not Renew", planCardLine(card("active", renews = false)))
        assertEquals("Trial Ends 18 Jan 2027", planCardLine(card("trial", source = "trial")))
        assertEquals("Granted Until 18 Jan 2027", planCardLine(card("active", source = "admin")))
        assertEquals("Renews 18 Jan 2027", planCardLine(card("grace")))
        card("none", code = null, source = null, end = null).let {
            assertEquals("No Plan", planCardTitle(it)); assertNull(planCardState(it)); assertEquals("You Are On Credits", planCardLine(it)); assertEquals("More Plans", planCardButton(it))
        }
        card("expired").let { assertEquals("No Plan", planCardTitle(it)); assertEquals("Ended 18 Jan 2027", planCardLine(it)); assertEquals("More Plans", planCardButton(it)) }
        assertNull(planCardLine(card("on_hold")))
    }

    // REQ-118 A3: the paywall
    @Test fun paywallBenefitsButtonAndDisclosure() {
        assertEquals("Court Check For Up To 25 Cases", planBenefits(25).first())
        assertEquals(listOf("Results And Alerts", "One Free Import", "Extras On Credits"), planBenefits(50).drop(1))
        assertEquals("Start Free Trial", planCta(trial = true, name = "Plan", available = true))
        assertEquals("Subscribe To Small", planCta(trial = false, name = "Small", available = true))
        assertEquals("Not Available Just Now", planCta(trial = true, name = "Plan", available = false))
        val end = java.time.LocalDate.of(2027, 1, 1)
        assertEquals("Free until ${planDay(end)}, then ₹399 a month. Auto-renews monthly until you cancel. Cancel anytime in Google Play settings.", planDisclosure(true, "₹399", end))
        assertEquals("Auto-renews monthly until you cancel. Cancel anytime in Google Play settings.", planDisclosure(false, "₹399", end))
    }

    @Test fun trialBarShowsOnlyWhileTheTrialIsUnused() {
        assertEquals("Start Your 14-Day Free Trial", trialBarLine(parsePlan(json("""{"status":"none","trial_available":true,"trial_days":14}"""))))
        assertEquals("Start Your 7-Day Free Trial", trialBarLine(parsePlan(json("""{"status":"none","trial_available":true,"trial_days":7,"trial_needs":["case"]}"""))))
        assertNull(trialBarLine(parsePlan(json("""{"status":"none","trial_available":false,"trial_days":14}"""))))
        assertNull(trialBarLine(parsePlan(json("""{"status":"active","trial_available":true,"trial_days":14}"""))))
        // trial_open wins: open although trial_available is false (a new counsel who still lacks a case or verification); closed when false.
        assertEquals("Start Your 14-Day Free Trial", trialBarLine(parsePlan(json("""{"status":"none","trial_open":true,"trial_available":false,"trial_days":14}"""))))
        assertNull(trialBarLine(parsePlan(json("""{"status":"none","trial_open":false,"trial_available":true,"trial_days":14}"""))))
        assertNull(trialBarLine(null))
    }

    @Test fun openTrialShowsBadgeAndTheStepsTheServerListsOnly() {
        val p = parsePlan(json("""{"status":"none","trial_open":true,"trial_available":false,"trial_days":14,"trial_needs":["case","verify","other"]}"""))!!
        assertTrue(p.trialBadgeFor("plan25")); assertFalse(p.trialBadgeFor("plan50")); assertEquals(listOf("case", "verify"), p.trialStepsLeft())
        val ready = parsePlan(json("""{"status":"none","trial_open":true,"trial_available":true,"trial_days":14}"""))!!
        assertTrue(ready.trialBadgeFor("plan25")); assertEquals(emptyList<String>(), ready.trialStepsLeft())
        val closed = parsePlan(json("""{"status":"none","trial_open":false,"trial_available":false,"trial_days":14,"trial_needs":["case"]}"""))!!
        assertFalse(closed.trialBadgeFor("plan25")); assertEquals(emptyList<String>(), closed.trialStepsLeft())
    }

    @Test fun stateMissingBlocksOnlyAPaidSubscribe() {
        val p = parsePlan(json("""{"status":"none","state_missing":true,"trial_available":true}"""))!!
        assertTrue(p.stateMissing)
        assertTrue(planNeedsState(p, trial = false)); assertFalse(planNeedsState(p, trial = true))
        assertFalse(parsePlan(json("""{"status":"none"}"""))!!.stateMissing)
        assertFalse(planNeedsState(parsePlan(json("""{"status":"active","state_missing":true}"""))!!, trial = false))
    }
}
