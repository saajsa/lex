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

    @Test fun aLivePlanComesFirstWithItsOwnPriceAlsoOffSale() {
        val cat = ""","catalog":[{"code":"starter","name":"Starter","price":199,"cases_cap":15},{"code":"full","name":"Full","price":599,"cases_cap":50}]"""
        val small = parsePlan(json("""{"status":"active","code":"plan25","name":"Small","price":249,"cases_cap":25$cat}"""))!!
        assertEquals(listOf("plan25", "starter", "full"), planList(small).map { it.code }); assertEquals(249.0, planList(small)[0].price, 0.0)
        assertEquals(listOf("starter", "full"), planList(small.copy(status = "expired")).map { it.code })
        assertEquals("Upgrade", planCardButton(small))
        assertTrue(priceAgrees(PlayOffer("b", null, "t", "₹249.00", 249_000_000), 249.0))
        assertFalse(priceAgrees(PlayOffer("b", null, "t", "₹299.00", 299_000_000), 249.0))
    }

    private val tiles = parsePlan(json("""{"status":"active","source":"play","cases_cap":25,"trial_terms":["14 days free."],
        "own":{"code":"plan25","name":"Small","price":249,"included":["Court Check For Up To 25 Cases"],"next":{"text":"Starter starts later."}},
        "plans":[
          {"code":"starter","name":"Starter","price":199,"price_text":"₹199 A Month","cases":15,"included":["Up To 15 Cases"],"base_plan_id":"b15","action":"change",
           "change":{"direction":"down","when":"next","mode":"WITHOUT_PRORATION","text":"₹50 less.","warning":"7 use credits."}},
          {"code":"standard","name":"Standard","price":299,"cases":25,"recommended":true,"base_plan_id":"b25","offer_id":"trial14","trial":{"days":14,"text":"14 Days Free"},"action":"buy"},
          {"code":"full","name":"Full","price":599,"cases":50,"base_plan_id":"b50","action":"change","change":{"direction":"up","when":"now","mode":"CHARGE_PRORATED_PRICE","text":"x"}},
          {"code":"x","name":"X","price":1,"cases":1,"base_plan_id":"bx","action":"later"}]}"""))!!

    @Test fun readsThePlansOwnAndChanges() {
        assertEquals(listOf("change", "buy", "none", "none"), tiles.plans!!.map { it.action })   // an unknown mode or action offers nothing
        assertEquals("WITHOUT_PRORATION", tiles.plans!![0].change!!.mode); assertEquals("7 use credits.", tiles.plans!![0].change!!.warning)
        assertEquals("Starter starts later.", tiles.own!!.next); assertEquals(249.0, tiles.own!!.price, 0.0); assertEquals(listOf("14 days free."), tiles.trialTerms)
        assertEquals("Upgrade", planCardButton(tiles))
        assertNull(parsePlan(json("""{"status":"none"}"""))!!.plans)                                // an older server
        assertTrue(parsePlan(json("""{"status":"none","plans":[],"own":null}"""))!!.plans!!.isEmpty())
    }

    private fun sub(token: String, account: String?) = PlayPurchase(token, listOf("p"), purchased = true, acknowledged = false, account = account)

    /** A made-up billing client: what Play holds, and whether the sheet opened and with which old token. */
    private fun press(held: List<PlayPurchase>, change: Boolean): Pair<String?, List<String?>> = runBlocking {
        val sheets = mutableListOf<String?>()
        openSheet({ held }, "p", "me", change) { sheets += it } to sheets
    }

    @Test fun anotherCounselsPlanOnThisGoogleAccountOpensNoSheetAndIsNeverSent() {
        listOf(false, true).forEach { change -> assertEquals((OTHER_COUNSEL + NOT_CHARGED) to emptyList<String?>(), press(listOf(sub("theirs", "them")), change)) }
        val f = Fake { Result.success(active) }
        assertNull(runBlocking { verifyPurchases(listOf(sub("theirs", "them")), "p", "", "me", f) })
        assertTrue(f.sent.isEmpty())
        assertTrue(otherCounsel(listOf(sub("theirs", "them")), "p", "me")); assertFalse(otherCounsel(listOf(sub("theirs", "them")), "credits", "me"))
    }

    @Test fun ownOrUnmarkedPurchasesGoOnAsBefore() {
        listOf("me", null, "").forEach { a -> assertEquals(null to listOf<String?>("mine"), press(listOf(sub("mine", a)), true)) }
        val f = Fake { Result.success(active) }
        runBlocking { verifyPurchases(listOf(sub("a", "me"), sub("b", null)), "p", "", "me", f) }
        assertEquals(listOf("a", "b"), f.sent.map { it.third })
    }

    @Test fun anEndedPlanIsBoughtAfreshWithNoOldToken() {
        assertEquals(null to listOf<String?>(null), press(emptyList(), false))
        assertEquals(CHANGE_AFTER_CANCEL to emptyList<String?>(), press(listOf(sub("old", "me")), false))   // still running: no second plan
        assertEquals(CANT_BUY to emptyList<String?>(), press(emptyList(), true))                 // nothing running to change
    }

    @Test fun waysAsSentUnknownModesLeftOutAndTheReason() {
        fun tile(change: String, action: String = "change", more: String = "") = parsePlan(json(
            """{"status":"active","test":true,"plans":[{"code":"full","action":"$action"$more,"change":$change}]}"""))!!
        val up = """{"direction":"up","when":"now","mode":"CHARGE_FULL_PRICE","text":"x","ways":[
            {"mode":"CHARGE_FULL_PRICE","label":"Full Price Now","text":"a"},{"mode":"WITHOUT_PRORATION","label":"At The Next Payment","text":"b"},
            {"mode":"CHARGE_PRORATED_PRICE","label":"Charge The Difference","text":"c"}]}"""
        assertTrue(tile(up).test)
        assertEquals(listOf("Full Price Now", "At The Next Payment"), tile(up).plans!![0].change!!.ways.map { it.label })
        assertEquals("none", tile("""{"direction":"up","when":"now","mode":"CHARGE_FULL_PRICE","ways":[{"mode":"NEW_ONE"}]}""").plans!![0].action)
        assertEquals("Not yet.", tile("null", "none", ""","reason":"Not yet."""").plans!![0].reason)
        assertNull(tile("null", "later", ""","reason":"Not yet."""").plans!![0].reason)
        assertFalse(parsePlan(json("""{"status":"none"}"""))!!.test)
        assertEquals("Google Play: DEVELOPER_ERROR. Invalid replacement", googleAnswer(5, "Invalid replacement"))
    }

    @Test fun runningPlansSellNoSecondOneUnlessTheServerOpensChanges() {
        listOf("trial", "active", "grace", "on_hold").forEach { assertTrue(parsePlan(json("""{"status":"$it","renews":false}"""))!!.running()) }
        listOf("none", "expired", "cancelled").forEach { assertFalse(parsePlan(json("""{"status":"$it"}"""))!!.running()) }
        assertFalse(tiles.changesOpen)                                                               // an older server sends change, not this
        assertTrue(parsePlan(json("""{"status":"active","changes_open":true}"""))!!.changesOpen)
    }

    @Test fun continueOnTheOwnCardNeedsAllTheServersWords() {
        fun own(c: String) = parsePlan(json("""{"status":"active","renews":false,"own":{"code":"plan25","name":"Small","price":249,"continue":$c},"plans":[]}"""))!!.own!!.again
        val full = """{"base_plan_id":"plan25-monthly","mode":"WITHOUT_PRORATION","button":"Continue Small","text":"Nothing is charged today.","warning":null}"""
        assertEquals(PlanContinue("plan25-monthly", "WITHOUT_PRORATION", "Continue Small", "Nothing is charged today.", null), own(full))   // off sale: no tile
        listOf("null", full.replace("WITHOUT_PRORATION", "CHARGE_FULL_PRICE"), full.replace("\"button\"", "\"b\""), full.replace("\"text\"", "\"t\""),
            full.replace("base_plan_id", "x")).forEach { assertNull(own(it)) }
        assertEquals("none", parsePlan(json("""{"status":"active","plans":[{"code":"standard","action":"continue"}]}"""))!!.plans!![0].action)
        assertEquals(null to listOf<String?>("mine"), press(listOf(sub("mine", "me")), true))              // the old token goes with it
        assertEquals((OTHER_COUNSEL + NOT_CHARGED) to emptyList<String?>(), press(listOf(sub("theirs", "them")), true))
    }

    @Test fun aTrialShowsOnlyWhenPlayHasItFree() {
        val t = tiles.plans!![1]
        val base = PlayOffer("b25", null, "t", "₹299.00", 299_000_000)
        val trial = base.copy(offerId = "trial14", token = "tt", free = true)
        tileSale(t, listOf(base, trial), true, false).let { assertEquals(Sale.OK, it.sale); assertTrue(it.trial); assertEquals("tt", it.offer!!.token); assertEquals("14 Days Free", it.badge) }
        listOf(listOf(base), listOf(base, trial.copy(free = false))).forEach { offers ->
            tileSale(t, offers, true, false).let { assertFalse(it.trial); assertNull(it.badge); assertEquals("t", it.offer!!.token) }
        }
        assertNull(tileSale(t.copy(offerId = null), listOf(base), true, stepsLeft = true).badge)    // never "Free" over a button that charges
        assertNull(tileSale(t, listOf(base, trial), true, stepsLeft = true).badge)
    }

    @Test fun anotherPriceOrCurrencyIsNotSold() {
        val t = tiles.plans!![1].copy(offerId = null)
        val base = PlayOffer("b25", null, "t", "₹299.00", 299_000_000)
        assertEquals(Sale.OTHER_PRICE, tileSale(t, listOf(base.copy(micros = 399_000_000)), true, false).sale)
        assertEquals(Sale.OTHER_PRICE, tileSale(t, listOf(base.copy(currency = "USD")), true, false).sale)
        assertEquals(Sale.NOT_IN_PLAY, tileSale(t, emptyList(), true, false).sale)
        assertEquals(Sale.CHECKING, tileSale(t, emptyList(), false, false).sale)
    }

    @Test fun oneRupeeFormatAndOtherCurrenciesAsGoogleWritesThem() {
        assertEquals("₹299", shownPrice("₹299.00", 299_000_000, "INR"))
        assertEquals("$3.99", shownPrice("$3.99", 3_990_000, "USD"))
    }

    @Test fun theCourtHeadingShowsTheTypeOnce() {
        assertEquals("CC/52/2025", courtHeading("CC", "52", "2025", "CC"))
        assertEquals("CC/52/2025 · Complaint Case", courtHeading("CC", "52", "2025", "Complaint Case"))
    }

    private fun offer(base: String, id: String?, token: String) = PlayOffer(base, id, token, "₹1.00", 1_000_000)
    private val offers = listOf(offer("plan50-monthly", null, "t50"), offer("plan50-monthly", "trial14", "t50trial"), offer("plan25-monthly", null, "t25"))

    @Test fun theTrialOfferOnlyWhileTheServerSaysSo() {
        assertEquals("t50trial", pickOffer(offers, "plan50-monthly", "trial14", trial = true)!!.token)   // the trial goes where the server puts it
        assertEquals("t50", pickOffer(offers, "plan50-monthly", "trial14", trial = false)!!.token)
        assertEquals("t25", pickOffer(offers, "plan25-monthly", "trial14", trial = true)!!.token)   // Play has no trial here: the base plan
        assertNull(pickOffer(offers, "plan99-monthly", null, false))
    }

    @Test fun trialOnTheServersPlanOnlyAndNothingMissing() {
        val play = ""","play":{"product_id":"c","base_plan_ids":{"plan25":"plan25-monthly"},"offer_id":"trial14"},"trial_plan":"plan25""""
        val ok = parsePlan(json("""{"status":"none","trial_available":true$play}"""))!!
        assertTrue(ok.trialFor("plan25")); assertFalse(ok.trialFor("plan50"))
        assertFalse(parsePlan(json("""{"status":"none","trial_available":true}"""))!!.trialBadgeFor("plan25"))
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
        ), "counsel_plan", "plan50-monthly", "me", f)
        assertEquals(listOf(Triple("counsel_plan", "plan50-monthly", "a")), f.sent)
        assertEquals("active", r!!.getOrNull()!!.status)
    }

    @Test fun nothingToSendIsNullAndAFailureIsKept() = runBlocking {
        assertNull(verifyPurchases(emptyList(), "counsel_plan", "", "me", Fake { error("never") }))
        val f = Fake { t -> if (t == "bad") Result.failure(IllegalStateException("422 play_invalid")) else Result.success(active) }
        val r = verifyPurchases(listOf(PlayPurchase("bad", listOf("counsel_plan"), true, false), PlayPurchase("good", listOf("counsel_plan"), true, false)), "counsel_plan", "", "me", f)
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
        PlanView(code, if (code == "plan25") "Small" else "Plan", 399.0, if (code == "plan25") 25 else 50, null, status, source, end, false, 14, null, listOf(PlanOffer("plan50", "Plan", 399.0, 50)), null, renews = renews)

    @Test fun planCardLabelsAndLines() {
        card("active").let { assertEquals("Plan", planCardTitle(it)); assertEquals("Active", planCardState(it)); assertEquals("Renews 18 Jan 2027", planCardLine(it)); assertEquals("Change Plan", planCardButton(it)) }
        assertEquals("Upgrade", planCardButton(card("active", code = "plan25")))
        assertEquals("Ends 18 Jan 2027, Will Not Renew", planCardLine(card("active", renews = false)))
        assertEquals("Trial Ends 18 Jan 2027", planCardLine(card("trial", source = "trial")))
        assertEquals("Granted Until 18 Jan 2027", planCardLine(card("active", source = "admin")))
        assertEquals("Your payment failed. Put it right in Google Play.", planCardLine(card("grace")))
        card("none", code = null, source = null, end = null).let {
            assertEquals("No Plan", planCardTitle(it)); assertNull(planCardState(it)); assertEquals("You Are On Credits", planCardLine(it)); assertEquals("More Plans", planCardButton(it))
        }
        card("expired").let { assertEquals("No Plan", planCardTitle(it)); assertEquals("Ended 18 Jan 2027", planCardLine(it)); assertEquals("More Plans", planCardButton(it)) }
        assertEquals("Your payment failed. Put it right in Google Play.", planCardLine(card("on_hold")))
        assertEquals("Your payment failed.", planCardLine(card("grace", source = "razorpay")))
        assertNull(paymentLine(card("active")))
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
        val p = parsePlan(json("""{"status":"none","trial_plan":"plan25","trial_open":true,"trial_available":false,"trial_days":14,"trial_needs":["case","verify","other"]}"""))!!
        assertTrue(p.trialBadgeFor("plan25")); assertFalse(p.trialBadgeFor("plan50")); assertEquals(listOf("case", "verify"), p.trialStepsLeft())
        val ready = parsePlan(json("""{"status":"none","trial_plan":"plan25","trial_open":true,"trial_available":true,"trial_days":14}"""))!!
        assertTrue(ready.trialBadgeFor("plan25")); assertEquals(emptyList<String>(), ready.trialStepsLeft())
        val closed = parsePlan(json("""{"status":"none","trial_plan":"plan25","trial_open":false,"trial_available":false,"trial_days":14,"trial_needs":["case"]}"""))!!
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
