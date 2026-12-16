package com.legumlex.client.feature.board

import com.legumlex.client.feature.home.EntranceState
import com.legumlex.client.feature.home.WorkspaceWall
import com.legumlex.client.feature.home.entranceState
import com.legumlex.client.feature.home.parseWalls
import com.legumlex.client.feature.home.subscribeState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** REQ-103: the counsel wall and offer from credit_view, the wall's release line, and the client walls. */
class WallTest {
    private val moshi = com.squareup.moshi.Moshi.Builder().build().adapter(Map::class.java)
    @Suppress("UNCHECKED_CAST")
    private fun obj(j: String) = moshi.fromJson(j) as Map<String, Any?>
    private fun view(j: String) = parseCreditView(moshi.fromJson(j))

    @Test fun wallStaysWhileDepositSheetIsOpen() {
        assertTrue(wallShown(walled = false, depositHeld = true))
        assertTrue(wallShown(walled = true, depositHeld = false))
        assertFalse(wallShown(walled = false, depositHeld = false))
    }

    @Test fun wallAndFirstLoadMatchedParse() {
        val v = view("""{"state":"exhausted","trial":null,"paywall":null,"import_gate":null,"wall":true,"wall_below":50,"offer":null,"first_load_matched":true}""")
        assertTrue(v.wall); assertEquals(50, v.wallBelow); assertTrue(v.firstLoadMatched)
        assertEquals("+500 Matched", matchedLine(500))
    }

    @Test fun olderServerHasNoWallNoMatch() {
        val v = view("""{"state":"low","trial":null,"paywall":null,"import_gate":null}""")
        assertFalse(v.wall); assertFalse(v.firstLoadMatched); assertEquals(50, v.wallBelow)
        assertTrue(parseCreditView(null) === CreditView.UNKNOWN)
    }

    @Test fun refusalBodyCarriesFirstLoadMatched() {
        val p = parsePaywallBody("""{"code":"insufficient_credits","title":"Buy Credits","line":"x","message":"m","action":"buy_credits","first_load_matched":true}""")!!
        assertTrue(p.firstLoadMatched)
    }

    @Test fun creditsDataCarriesPerHearingAndMatch() {
        val d = parseCredits(obj("""{"balance":10,"first_load_matched":true,"per_hearing":{"active":true,"credits":5,"from":"2026-12-13"},"costs":{}}"""))
        assertTrue(d.firstLoadMatched); assertTrue(d.perHearing!!.active); assertEquals(5, d.perHearing!!.credits)
    }

    @Test fun walletParsesAndWords() {
        val d = parseCredits(obj("""{"balance":1240,"costs":{},"card":{"name":"A Counsel","enrolment":""},
            "quick_load":[{"credits":50,"price":59,"matched":50},{"credits":1000,"price":1100.5,"matched":0}],
            "recent_spends":[{"label":"State v. Rao","case_id":null,"date":"2026-12-10","credits":3}],
            "forecast":{"month_end":"2026-12-31","spent":400,"expected":1240,"short_by":50}}"""))
        assertEquals("", d.card!!.enrolment); assertEquals(2, d.quickLoad.size); assertEquals(50, d.quickLoad[0].matched)
        assertNull(d.recentSpends[0].caseId); assertEquals("\u22123", spendText(d.recentSpends[0].credits))
        assertEquals("By 31 Dec \u00b7 1,240", forecastSlot(d.forecast!!)); assertEquals("Load 50 More", pillLabel(d.forecast)); assertEquals("Load Credits", pillLabel(null)); assertEquals(50, d.forecast!!.shortBy)
        assertEquals("+50 Matched", quickMatched(d.quickLoad[0])); assertNull(quickMatched(d.quickLoad[1])); assertEquals("\u20b959", quickPrice(QuickLoad(50, 59.0, 0))); assertEquals("\u20b91,100.50", quickPrice(d.quickLoad[1]))
        assertNull(parseCredits(mapOf<String, Any?>("balance" to 1.0)).card)
    }

    @Test fun packAndYearsParseAndSelectionIsOneChoice() {
        val d = parseCredits(obj("""{"balance":1,"costs":{},"card":{"name":"A","enrolment":"X","years":11},
            "quick_load":[{"credits":50,"price":59,"matched":50,"pack":null},{"credits":100,"price":118,"matched":0},{"credits":500,"price":590,"matched":0,"pack":"starter"}]}"""))
        assertEquals(11, d.card!!.years); assertEquals("11 Years", yearsSlot(11)); assertEquals("1 Year", yearsSlot(1)); assertNull(yearsSlot(null))
        assertNull(d.quickLoad[0].pack); assertNull(d.quickLoad[1].pack); assertEquals("starter", d.quickLoad[2].pack)
        val q = d.quickLoad
        val pack = QuickSel().tap(q[2]); assertEquals(500, pack.ring); assertEquals("starter", pack.pack)
        assertEquals(pack, pack.typed("", q))                    // the clear a pack tap makes keeps the pack
        assertEquals(QuickSel(50, null), pack.typed("50", q))      // typing 50 selects the 50 circle, no pack
        assertEquals(QuickSel(null, null), pack.typed("75", q))    // any other amount: no ring, no pack
        assertEquals(QuickSel(null, null), QuickSel(50, null).typed("", q))
        assertEquals("About 7 Credits By 31 Dec", forecastLine(Forecast("2026-12-31", 0, 7, 0)))
        assertEquals("\u20b92,360 \u00b7 +2,100 Matched", packSummary(PackBuy("practice", 2100, 2360.0), true)); assertEquals("\u20b9590", packSummary(PackBuy("starter", 500, 590.0), false))
        assertEquals("Load 500 Credits", loadLabel(500)); assertEquals("Load Credits", loadLabel(null))
    }

    // LexCard is a disabled Surface unless it has onClick: a Modifier.clickable on it never fires (the History row did nothing).
    @Test fun historyRowOpensTheSheetThroughLexCardOnClick() {
        val src = java.io.File("src/main/java/com/legumlex/client/feature/board/BoardCreditsScreen.kt").takeIf { it.isFile }?.readText() ?: return
        assertTrue(src.contains("LexCard(onClick = { showHistory = true })"))
        assertFalse(src.contains("LexCard(Modifier.clickable"))
    }

    @Test fun gaugeFillsByWhatIsStillExpected() {
        val f = Forecast("2026-12-31", 400, 1000, 50)                  // 600 still expected
        assertEquals(0.5f, gaugeFill(300, f), 0.001f); assertEquals(1f, gaugeFill(900, f), 0.001f); assertEquals(0f, gaugeFill(0, f), 0.001f)
        assertEquals(1f, gaugeFill(5, Forecast("2026-12-31", 10, 10, 0)), 0.001f)   // nothing more expected
        assertEquals("Short By 50 For 31 Dec", gaugeCaption(f)); assertEquals("Covers 31 Dec", gaugeCaption(f.copy(shortBy = 0)))
    }

    // The card outline is one closed chain: every arc starts where the previous segment ended, and the notch's top edge is horizontal.
    @Test fun notchOutlineIsContinuousAndItsTopIsLevel() {
        for ((w, h) in listOf(328f * 2.625f to 207f * 2.625f, 360f to 227f)) {
            val nw = 138f; val nh = 38f
            var px = 0f; var py = 0f; var first = true; var topY = -1f; val topYs = mutableListOf<Float>()
            fun at(x: Float, y: Float) { if (!first) { assertEquals("x", px, x, 0.01f); assertEquals("y", py, y, 0.01f) } }
            buildNotch(w, h, 20f, nw, nh, 12f, 20f, { x, y -> px = x; py = y; first = false }, { x, y -> if (py == y && y == h - nh) topYs.add(y); px = x; py = y }) { l, t, r, b, s0, sw ->
                val cx = (l + r) / 2; val cy = (t + b) / 2; val rx = (r - l) / 2; val ry = (b - t) / 2
                fun pt(a: Double) = (cx + rx * Math.cos(Math.toRadians(a))).toFloat() to (cy + ry * Math.sin(Math.toRadians(a))).toFloat()
                val st = pt(s0.toDouble()); val en = pt((s0 + sw).toDouble())
                at(st.first, st.second); px = en.first; py = en.second
            }
            assertEquals(1, topYs.size)                      // the one horizontal run at y = h - nh
            assertEquals(h - nh, topYs[0], 0.01f)
            assertEquals(20f, px, 0.01f); assertEquals(0f, py, 0.01f)   // the chain ends where it began (r, 0)
        }
    }

    @Test fun depositKeypadLimitsAndMatching() {
        val c = CustomLoad(50, 5000, 1.18)
        assertEquals("1", keypad("", '1')); assertEquals("", keypad("", '0')); assertEquals("10", keypad("1", '0')); assertEquals("1234567", keypad("1234567", '8'))
        assertEquals("12", keypad("123", '<')); assertEquals("", keypad("", '<')); assertEquals("5", keypad("5", 'x'))
        assertNull(depositAmount("49", c)); assertEquals(50, depositAmount("50", c)); assertEquals(5000, depositAmount("5000", c)); assertNull(depositAmount("5001", c)); assertNull(depositAmount("", c))
        assertEquals(100, matchedFor(100, true)); assertEquals(0, matchedFor(100, false))
        assertEquals("\u20b959", depositPrice(59.0)); assertEquals("\u20b9590.50", depositPrice(590.5))
    }

    @Test fun swipeCommitsAtEightyFivePercent() {
        assertFalse(swipeCommits(0.84f)); assertTrue(swipeCommits(0.85f)); assertTrue(swipeCommits(1f)); assertFalse(swipeCommits(0f))
    }

    @Test fun depositStateMapsTheCheckoutsOwnOutcomes() {
        assertEquals(DepositState.Amount, depositState(false, null, false, false))
        assertEquals(DepositState.Processing, depositState(false, null, true, false))     // the checkout call
        assertEquals(DepositState.Processing, depositState(false, null, false, true))     // the pay page is open
        assertEquals(DepositState.Loaded, depositState(true, null, false, false))         // paid
        assertEquals(DepositState.NotLoaded(FAILED_NOTE), depositState(false, FAILED_NOTE, false, true))
        assertEquals(DepositState.NotLoaded(EXPIRED_NOTE), depositState(false, EXPIRED_NOTE, false, false))
        assertEquals(DepositState.NotLoaded("We'll add the credits once the payment clears."), depositState(false, PENDING_NOTE, false, true))
        assertEquals(DepositState.NotLoaded(NO_BROWSER_NOTE), depositState(false, NO_BROWSER_NOTE, false, false))
    }

    @Test fun aHandCaseWithAnEmptyCnrHasNone() {
        assertFalse(parseCase(mapOf("id" to 1.0, "cnr" to "")).hasCnr)
        assertTrue(parseCase(mapOf("id" to 1.0, "cnr" to "PBLD010000012026")).hasCnr)
    }

    @Test fun wallReleasesAtTheLine() {
        assertFalse(wallReleased(49, 50)); assertTrue(wallReleased(50, 50)); assertTrue(wallReleased(100, 50))
    }

    @Test fun primaryBuysTheChosenPackElseTheFirst() {
        val a = PaywallPack("a", "A", 500, 590.0, ""); val b = PaywallPack("b", "B", 2100, 2360.0, "")
        assertEquals("b", wallPick(listOf(a, b), "b")!!.key)
        assertEquals("a", wallPick(listOf(a, b), null)!!.key)
        assertNull(wallPick(emptyList(), null)); assertNull(wallPick(listOf(a, b), ""))
    }

    private val walls = parseWalls(moshi.fromJson("""{"projects":{"title":"Projects","lines":["Lead line","Row one","Row two"],"info":"Longer.","cta":"Subscribe","state":"none"},
        "registry":{"title":"Registry","lines":["Lead"],"info":"","cta":"Subscribe","state":"requested"},"bogus":{"lines":["x"]}}"""))

    @Test fun clientWallsParse() {
        assertEquals(setOf("projects", "registry"), walls.keys)
        val p = walls["projects"]!!
        assertEquals(listOf("Lead line", "Row one", "Row two"), p.lines); assertEquals("Subscribe", p.cta); assertFalse(p.requested)
        assertTrue(walls["registry"]!!.requested)
        assertTrue(parseWalls(null).isEmpty()); assertTrue(parseWalls(emptyMap<String, Any?>()).isEmpty())
    }

    @Test fun cardStateMatrix() {
        val on = setOf("litigation", "projects", "registry")
        assertEquals(EntranceState.Active, entranceState("projects", listOf("projects"), on, walls))
        assertEquals(EntranceState.Wall, entranceState("projects", listOf("projects"), setOf("litigation"), walls))
        assertEquals(EntranceState.Wall, entranceState("registry", emptyList(), on, walls))
        // an old server sends no walls: inactive, as before
        assertEquals(EntranceState.Inactive, entranceState("projects", emptyList(), on, emptyMap<String, WorkspaceWall>()))
        assertEquals(EntranceState.Inactive, entranceState("litigation", emptyList(), on, walls))
    }

    @Test fun subscribeReplyState() {
        assertEquals("requested", subscribeState(mapOf("status" to true, "data" to mapOf("state" to "requested"))))
        assertNull(subscribeState(mapOf("status" to true)))
    }

    // ---- REQ-103 Amendment 1: custom load ----

    private val cu = CustomLoad(50, 5000, 1.18)

    @Test fun customLoadParsesAndHidesOnOlderServer() {
        val v = view("""{"state":"ok","wall":true,"custom_min":50,"custom_max":5000,"per_credit":1.18}""")
        assertEquals(cu, v.custom)
        assertNull(view("""{"state":"ok","wall":true}""").custom)
        assertNull(view("""{"state":"ok","custom_min":null,"custom_max":null,"per_credit":null}""").custom)
    }

    @Test fun customAmountBounds() {
        assertNull(customCredits("49", cu)); assertEquals(50, customCredits("50", cu))
        assertEquals(5000, customCredits("5000", cu)); assertNull(customCredits("5001", cu))
        assertNull(customCredits("abc", cu)); assertNull(customCredits("12.5", cu)); assertNull(customCredits("", cu)); assertNull(customCredits("-60", cu))
        assertEquals(123, customCredits(" 123 ", cu))
    }

    @Test fun customPriceIsRoundedLikeTheServer() {
        assertEquals(145.14, customPrice(cu, 123), 0.0001)
        assertEquals(59.0, customPrice(cu, 50), 0.0001)
        assertEquals(5900.0, customPrice(cu, 5000), 0.0001)
        assertEquals(0.01, customPrice(CustomLoad(1, 10, 0.005), 1), 0.0001)   // half rounds up, as PHP round()
        val k = customPack(cu, 123); assertEquals("custom", k.key); assertEquals(123, k.credits); assertEquals(145.14, k.price, 0.0001)
    }

    @Test fun meterLevel() {
        assertEquals(0f, meterFill(0, 50), 0f); assertEquals(0.5f, meterFill(50, 50), 0f); assertEquals(1f, meterFill(150, 50), 0f)
    }

    // ---- REQ-103 Amendment 1: Litigation wall ----

    @Test fun litigationWallParses() {
        val w = parseWalls(moshi.fromJson("""{"litigation":{"key":"litigation","title":"Litigation","lines":["Lead","Row"],"info":"More.","state":"none",
            "actions":[{"key":"ask_advocate","label":"Ask","kind":"enquiry"},{"key":"digital_office","label":"Digital Office","kind":"office"},
            {"key":"book_advocate","label":"Book","kind":"booking"},{"key":"x","label":"Odd","kind":"teleport"},{"key":"y","label":"","kind":"enquiry"}]},
            "projects":{"key":"projects","title":"Projects","lines":["L"],"info":"","cta":"Subscribe","actions":[],"state":"none"}}"""))
        val l = w["litigation"]!!
        assertEquals(listOf("enquiry", "office", "booking"), l.actions.map { it.kind })
        assertEquals(listOf("Ask", "Digital Office", "Book"), l.actions.map { it.label })
        assertEquals("", l.cta)   // no Subscribe for Litigation
        assertEquals("Subscribe", w["projects"]!!.cta); assertTrue(w["projects"]!!.actions.isEmpty())
        assertEquals(EntranceState.Wall, entranceState("litigation", listOf("projects"), setOf("litigation", "projects"), w))
    }

    @Test fun litigationWallWithNoActionsStillParses() {
        val w = parseWalls(moshi.fromJson("""{"litigation":{"title":"Litigation","lines":["Lead"],"info":"","actions":[],"state":"none"}}"""))
        assertTrue(w["litigation"]!!.actions.isEmpty()); assertEquals("", w["litigation"]!!.cta)
    }

    @Test fun artPerWall() {
        assertEquals(WallArtKind.Litigation, wallArtFor("litigation")); assertEquals(WallArtKind.Projects, wallArtFor("projects"))
        assertEquals(WallArtKind.Registry, wallArtFor("registry")); assertNull(wallArtFor("bogus"))
        assertEquals(0f, phase(0.1f, 0.2f, 0.4f), 0f); assertEquals(0.5f, phase(0.3f, 0.2f, 0.4f), 0.0001f); assertEquals(1f, phase(0.9f, 0.2f, 0.4f), 0f)
    }

    @Test fun trayTokensFollowTheBalance() {
        // min(5, ceil(5 x balance / line)): none at 0
        assertEquals(0, wallTokens(0, 50)); assertEquals(1, wallTokens(1, 50)); assertEquals(1, wallTokens(10, 50)); assertEquals(3, wallTokens(25, 50))
        assertEquals(5, wallTokens(50, 50)); assertEquals(5, wallTokens(150, 50))
    }

    @Test fun buttonTextShrinksToTheFloorThenStops() {
        assertEquals(13f, fitStep(14f)); assertEquals(13f, fitStep(13.5f)); assertNull(fitStep(13f))
        var s = 14f; var steps = 0
        while (true) { s = fitStep(s) ?: break; steps++ }
        assertEquals(13f, s, 0f); assertEquals(1, steps)
    }

    @Test fun notLoadedReasonDropsARepeatOfTheTitle() {
        val t = "Payment Not Completed"
        assertNull(depositReasonLine(t, "Payment not completed."))
        assertEquals("Card declined.", depositReasonLine(t, "Payment not completed. Card declined."))
        assertEquals("Card declined.", depositReasonLine(t, "Card declined."))
    }
}
