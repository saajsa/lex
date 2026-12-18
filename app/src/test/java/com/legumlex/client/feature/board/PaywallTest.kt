package com.legumlex.client.feature.board

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** REQ-101: the paywall contract's parsing, the fallbacks when its fields are absent, and what the sheet's primary action is. */
class PaywallTest {
    private val buy = """{"status":false,"code":"insufficient_credits","message":"You need 4 credits.","title":"Buy Credits","line":"You have no credits",
        "cost":4,"balance":0,"action":"buy_credits","target":"https://x/board/credits",
        "packs":[{"key":"s","label":"Starter","credits":100,"price":118,"url":"https://x/p/s"},{"key":"b","label":"Big","credits":1000,"price":1000,"url":"https://x/p/b"}]}"""

    @Test fun buyCreditsRefusalCarriesPacksAndPricePerCredit() {
        val p = parsePaywallBody(buy)!!
        assertEquals("insufficient_credits", p.code)
        assertEquals("Buy Credits", p.title)
        assertEquals("You have no credits", p.line)
        assertEquals(4, p.cost); assertEquals(0, p.balance)
        assertEquals(2, p.packs.size)
        assertEquals(1.18, p.packs[0].perCredit, 0.0001)
        assertEquals(1.0, p.packs[1].perCredit, 0.0001)
    }

    @Test fun anOlderServerWithoutTheFieldsIsNotAPaywall() {
        assertNull(parsePaywallBody("""{"status":false,"code":"insufficient_credits","message":"Not enough credits."}"""))
        assertNull(parsePaywallBody("not json"))
        assertNull(parsePaywallBody(""))
    }

    @Test fun aRefusalOfAnotherKindIsNeverAPaywall() {
        // A title and an action on a code the web's component does not draw stay a plain refusal.
        assertNull(parsePaywallBody("""{"code":"duplicate","title":"Duplicate","action":"none","message":"Already there."}"""))
        // An action outside the contract is not trusted.
        assertNull(parsePaywallBody("""{"code":"insufficient_credits","title":"x","action":"wire_money"}"""))
    }

    @Test fun pendingApprovalHasNoActionAndNoTarget() {
        val p = parsePaywallBody("""{"code":"pending_approval","message":"Paid actions open once approved.","title":"Registration Under Review","line":"Paid actions open once you are approved","cost":null,"balance":null,"action":"none","target":""}""")!!
        assertNull(p.cost); assertNull(p.balance)
        assertEquals("none", p.action)
        assertEquals(Primary.None, primaryOf(p, true))
    }

    @Test fun lineFallsBackToTheMessage() {
        val p = parsePaywallBody("""{"code":"suspended","title":"Paid Actions Suspended","message":"Suspended by the firm.","action":"none"}""")!!
        assertEquals("Suspended by the firm.", p.line)
    }

    @Test fun noticeFeeCardHasNoCodeAndTakesTheCallersOwn() {
        val card = mapOf("title" to "Notice Fee Due", "line" to "Pay ₹2,999 to start your notice", "cost" to null, "balance" to null, "action" to "pay_invoice", "target" to "http://x/invoice/1/k")
        val p = parsePaywall(card, "notice_fee_due")!!
        assertEquals("notice_fee_due", p.code)
        assertEquals(Primary.Open("Pay Invoice", "http://x/invoice/1/k"), primaryOf(p, false))
    }

    @Test fun payInvoiceWithNoInvoiceYetOffersNothing() {
        val p = parsePaywall(mapOf("title" to "Notice Fee Due", "action" to "none", "target" to ""), "notice_fee_due")!!
        assertEquals(Primary.None, primaryOf(p, true))
    }

    @Test fun upgradePlanOnlyWhileRegistryIsOn() {
        val p = parsePaywallBody("""{"code":"plan_limit","title":"Plan Limit Reached","line":"3 of 3","message":"Upgrade.","action":"upgrade_plan","target":"https://x/mylex/profile#myxPlanCard"}""")!!
        assertEquals(Primary.Open("Upgrade Plan", "https://x/mylex/profile#myxPlanCard"), primaryOf(p, true))
        assertEquals(Primary.None, primaryOf(p, false))
    }

    // REQ-118: credits are bought on the website only: buy_credits has no action in the app and shows a plain title of its own.
    @Test fun buyCreditsHasNoActionAndAPlainTitle() {
        val p = parsePaywallBody(buy)!!
        assertEquals(Primary.None, primaryOf(p, true)); assertTrue(paywallSells(p)); assertEquals(CREDITS_SHORT_TITLE, paywallTitle(p))
        val gate = parsePaywall(mapOf("title" to "Import Opens With Your First Pack", "action" to "buy_credits", "code" to "import_needs_purchase"))!!
        assertEquals(Primary.None, primaryOf(gate, true)); assertEquals("Import Is Not Open Yet", paywallTitle(gate))
        val plan = parsePaywall(mapOf("title" to "Plan Limit Reached", "action" to "upgrade_plan", "code" to "plan_limit"))!!
        assertFalse(paywallSells(plan)); assertEquals("Plan Limit Reached", paywallTitle(plan))
    }

    @Test fun creditViewMapsTheServersState() {
        val v = parseCreditView(mapOf("state" to "exhausted", "trial" to null, "paywall" to mapOf("title" to "Buy Credits", "line" to "You have no credits", "action" to "buy_credits")))
        assertEquals(CreditState.Exhausted, v.state)
        assertNotNull(v.paywall); assertNull(v.importGate); assertNull(v.trial)
        assertEquals(CreditState.Low, parseCreditView(mapOf("state" to "low")).state)
        assertEquals(CreditState.Pending, parseCreditView(mapOf("state" to "pending")).state)
    }

    @Test fun creditViewAbsentIsUnknownAndShowsNothing() {
        assertTrue(parseCreditView(null) === CreditView.UNKNOWN)
        assertTrue(parseCreditView(emptyMap<String, Any?>()) === CreditView.UNKNOWN)
        assertEquals(CreditState.Ok, CreditView.UNKNOWN.state)
    }

    @Test fun trialAndImportGateComeFromTheServer() {
        val v = parseCreditView(mapOf(
            "state" to "ok", "trial" to mapOf("left" to 46, "expires_at" to "2027-12-13"),
            "import_gate" to mapOf("code" to "import_needs_purchase", "title" to "Import Opens With Your First Credit Pack", "action" to "buy_credits",
                "packs" to listOf(mapOf("key" to "s", "label" to "Starter", "credits" to 100, "price" to 118))),
        ))
        assertEquals(46, v.trial!!.left)
        assertEquals(1, v.importGate!!.packs.size)
        val line = trialLine(v.trial!!)
        assertEquals("Free Trial Ends 13 Dec 2027", line)
    }

    // Persona-shaped credit_view payloads, as dev sent them (REQ-101, read live 2026-12-13).
    private val pack = """{"key":"starter","label":"Starter","credits":500,"price":590,"url":"https://x/board/credits?buy=starter"}"""
    private fun view(json: String) = parseCreditView(moshi.fromJson(json))
    private val moshi = com.squareup.moshi.Moshi.Builder().build().adapter(Map::class.java)

    @Test fun counsel1Ok() {
        val v = view("""{"state":"ok","trial":null,"paywall":null,"import_gate":null}""")
        assertEquals(CreditState.Ok, v.state); assertNull(v.trial); assertNull(v.paywall); assertNull(v.importGate)
    }

    @Test fun counsel2LowCarriesTheBuyCreditsCard() {
        val v = view("""{"state":"low","trial":null,"paywall":{"success":false,"code":"insufficient_credits","balance":10,"title":"Buy Credits","line":"Your credits are running low","message":"Long text.","cost":null,"action":"buy_credits","target":"https://x/board/credits","packs":[$pack]},"import_gate":null}""")
        assertEquals(CreditState.Low, v.state)
        assertEquals("Your credits are running low", v.paywall!!.line)
        assertEquals(10, v.paywall!!.balance); assertNull(v.paywall!!.cost)
        assertEquals(Primary.None, primaryOf(v.paywall!!, true))
    }

    @Test fun counsel4TrialAndImportGate() {
        val v = view("""{"state":"ok","trial":{"left":50,"expires_at":"2027-12-13"},"paywall":null,"import_gate":{"success":false,"code":"import_needs_purchase","message":"Import Opens With Your First Credit Pack","title":"Import Opens With Your First Pack","line":"Buy your first pack to import cases","cost":null,"balance":50,"action":"buy_credits","target":"https://x/board/credits","packs":[$pack]}}""")
        assertEquals(50, v.trial!!.left)
        assertEquals("import_needs_purchase", v.importGate!!.code)
        assertEquals(1.18, v.importGate!!.packs[0].perCredit, 0.0001)
    }

    @Test fun counsel5PendingState() {
        assertEquals(CreditState.Pending, view("""{"state":"pending","trial":null,"paywall":null,"import_gate":null}""").state)
    }

    @Test fun counsel3ExhaustedState() {
        assertEquals(CreditState.Exhausted, view("""{"state":"exhausted","trial":null,"paywall":{"code":"insufficient_credits","title":"Buy Credits","line":"You have no credits","action":"buy_credits","balance":0},"import_gate":null}""").state)
    }
}
