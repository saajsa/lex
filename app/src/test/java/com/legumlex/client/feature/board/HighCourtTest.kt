package com.legumlex.client.feature.board

import com.squareup.moshi.Moshi
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** REQ-144: the High Court fields, read with and without (an older server), and the words. */
class HighCourtTest {
    private val adapter = Moshi.Builder().build().adapter(Map::class.java)

    @Suppress("UNCHECKED_CAST")
    private fun read(json: String): Map<String, Any?> = adapter.fromJson(json) as Map<String, Any?>

    private val old = """{"id":1,"cnr":"PBLD010012342026","title":"A v. B","next_date":null,"morning_check":true,"orders":[{"id":5,"state":"available","cost":9}]}"""

    @Test fun olderServerGivesNothingNew() {
        val c = parseCase(read(old))
        assertNull(c.dateText); assertNull(c.unconfirmed); assertNull(c.highCourt); assertNull(c.readPrice); assertNull(c.lastChecked); assertFalse(c.namesHidden)
        assertNull(dateWords(c)); assertNull(readPrice(c))
        assertEquals("No Next Date", nextLine(c, java.time.LocalDate.of(2026, 12, 26)))
        val o = c.record.orders.single()
        assertNull(o.price); assertFalse(o.courtHides); assertEquals(5, o.openId)
        assertEquals("Fetch (9 Credits)", fetchLabel(o))
        assertEquals(" This costs 2 credits.", readCostLine(null, 2))
    }

    @Test fun highCourtCase() {
        val c = parseCase(read("""{"id":2,"cnr":"PHHC019900002099","next_date":null,"date_text":"Judgment Reserved","names_hidden":false,
            "last_checked":{"text":"Last Checked 26 Dec 2026, 10:23 PM","source_label":"The High Court's Website"},
            "high_court":{"state":"reserved","held":false,"names_hidden":false,"court_check":{"stopped":true,"text":"The case is decided."},
              "facts":[{"label":"Status","value":"Judgment Reserved","strong":true}],"say":"We check.",
              "cards":[{"name":"Connected Cases","rows":[{"title":"CR-9018-2026","line":"Order of 17 Dec 2026","case_id":7}]},{"name":"Advocates","rows":[]}],
              "listings":[{"date":"2026-12-22","list":"URGENT","item":"119","bench":"HON'BLE MR. JUSTICE ZELAL XELAL","dropped":true}]},
            "orders":[{"id":10,"state":"on_file","pages":1,"price":{"included":true,"credits":0,"label":"Included","note":""}},
              {"id":11,"state":"available","cost":9,"one_file":true,"copy_id":10},{"id":12,"state":"available","court_hides":true}]}"""))
        val hc = c.highCourt!!
        assertEquals("Judgment Reserved", nextLine(c, java.time.LocalDate.of(2026, 12, 26)))
        assertEquals("Judgment Reserved", noNextDate(c))
        assertTrue(hc.checkStopped); assertEquals(1, hc.cards.size); assertEquals(7, hc.cards[0].rows[0].caseId)
        assertEquals("Urgent List · Item 119 · No Longer Listed", listingLine(hc.listings[0]))
        assertEquals("Hon'ble Mr. Justice Zelal Xelal", courtCase(hc.listings[0].bench))
        val (a, b, x) = c.record.orders
        assertEquals("Included", a.price?.label)
        assertEquals(10, b.openId); assertTrue(b.fetched)
        assertTrue(x.courtHides)
        assertEquals("Kept, 1 page", hcOrderState(a))
    }

    @Test fun notConfirmed() {
        val c = parseCase(read("""{"id":3,"cnr":"PBLD010012342026","next_date":null,"date_unconfirmed":{"date":"2027-01-12","text":"Court's copy of 16 Nov 2026 says 12 Jan 2027."}}"""))
        assertEquals("Not confirmed yet", dateWords(c))
        assertEquals("Not confirmed yet. Court's copy of 16 Nov 2026 says 12 Jan 2027.", noNextDate(c))
        assertEquals("No Charge", readPrice(c)?.label)
        assertEquals(" No Charge.", readCostLine(readPrice(c), 2))
        val paid = parseCase(read("""{"id":3,"actions":{"read":{"included":true,"credits":0,"label":"Included","note":""}}}"""))
        assertEquals(" Included.", readCostLine(readPrice(paid), 2))
    }

    @Test fun offerAndWizardWords() {
        assertFalse(parseHcOffer(read("""{"on":false,"courts":[]}""")).on)
        val o = parseHcOffer(read("""{"on":true,"courts":[{"code":"PHHC","label":"Punjab and Haryana High Court","case_types":[
            {"code":"CS","name":"Civil Suit","often":false},{"code":"CWP","name":"Civil Writ Petition","often":true}]}],"price":{"included":false,"credits":4,"label":"4 Credits","note":""}}"""))
        assertEquals("Finding the case uses 4 credits.", parsePrice(read("""{"label":"4 Credits","credits":4,"text":"Finding the case uses 4 credits."}"""))?.text)
        assertTrue(hcReady("CWP", "12", "2026")); assertFalse(hcReady("CWP", "012", "2026")); assertFalse(hcReady("", "12", "2026"))
        val l = parseHcLookup(read("""{"lookup_id":"x","note":"n","charged":4,"balance":96,"case":{"cnr":"C","case_no":"CR/1/2026","title":"","facts":[{"label":"Court","value":"High Court"}]}}"""))
        assertEquals("CR/1/2026", l.title); assertEquals(listOf("Court" to "High Court"), l.facts); assertEquals(96, l.balance)
    }

    /** The server's high=1 answer is taken as it comes; a District answer (a server without it) gives way to the High Court's list. */
    @Test fun highSuggestAndOlderServer() {
        val offered = listOf(HcType("CR", "CIVIL REVISION", true), HcType("CRM-M", "CRIMINAL MAIN", true), HcType("CS", "CIVIL SUIT", false))
        val high = parseSuggest(read("""{"parsed":{"type":"crm m","type_code":"CRM-M","number":"1001","year":"2026","cnr":false},
            "types":{"mine":[{"code":"CR","label":"Civil Revision","count":2},{"code":"CRM-M","label":"Criminal Main"}],"other":[{"code":"CS","label":"Civil Suit"}]}}"""))
        assertEquals(high, hcSuggest(high, offered))
        val old = parseSuggest(read("""{"parsed":{"type":"CC","type_code":"CC","number":"52","year":"2025","cnr":false},"types":{"mine":[{"code":"CC","label":"Complaint Case","count":1}],"other":[]}}"""))
        val s = hcSuggest(old, offered)
        assertEquals("", s.parsed.typeCode); assertEquals("52", s.parsed.number)
        assertEquals(listOf("CR", "CRM-M"), s.typesMine.map { it.code }); assertEquals(listOf("CS"), s.typesOther.map { it.code })
        assertEquals("Civil Revision", s.typesMine[0].label)
        assertEquals(listOf("CS"), otherTypes(s.typesOther, "suit").map { it.code }); assertTrue(otherTypes(s.typesOther, "appeal").isEmpty())
    }

    /** District, Court and Matches do not exist in the High Court way; a refusal goes back to the step whose button asked. */
    @Test fun highCourtSteps() {
        assertEquals(listOf("Number", "Type", "Check", "Add"), HC_STEPS)
        assertEquals(listOf(0, 0, 1, 2, 2, 3), listOf(0, 1, 2, 4, 6, 7).map { hcBar(it) })   // District, Number, Type, Search, Confirm, Done
        assertFalse(typeStepNeeded(SuggestParsed("CR", "CR", "8708", "2026", false))); assertTrue(typeStepNeeded(SuggestParsed("", "", "8708", "2026", false)))
        assertEquals(1, hcRefusedStep(null, false)); assertEquals(2, hcRefusedStep(null, true)); assertEquals(2, hcRefusedStep("case_type", true))
        assertEquals(1, hcRefusedStep("year", true)); assertEquals(1, hcRefusedStep("case_type", false))
        assertEquals("Looking For CR 8708 Of 2026", hcSearchTicks("CR", "8708", "2026")[1])
    }

    @Test fun highCourtCnrTyped() {
        assertTrue(highCourtCnr("phhc01-0000-2099 2026")); assertFalse(highCourtCnr("PBLD010012342026"))
    }

    /** Type (2) and Court (3) hold the price and refusal over the buttons; a refused find lands on one of them or on Number (1). */
    @Test fun wizardFootAndWords() {
        assertEquals(listOf(2, 3), (0..7).filter { pinnedFoot(it) })
        assertTrue(pinnedFoot(hcRefusedStep(null, true))); assertFalse(pinnedFoot(hcRefusedStep(null, false)))
        assertEquals("Find The Case", nextLabelFor(1, true, true, false))
        assertEquals("Add By CNR", nextLabelFor(1, true, false, false))
        assertEquals("CC", typeChip("CC", "CC", "CC")); assertEquals("CRM-M", typeChip("crm m", "CRM-M", "CRM-M"))
        assertEquals("CR · Civil Revision", typeChip("CR", "CR", "Civil Revision")); assertEquals("XY", typeChip("XY", "", ""))
        assertNull(longName(SuggestType("CR", "Cr", 0))); assertEquals("Civil Revision", longName(SuggestType("CR", "Civil Revision", 0)))
    }

    @Test fun oneCourtCheckLine() {
        val hc = parseHighCourt(mapOf("held" to false))!!
        val status = "Checked In The Evening"
        assertEquals("Court Check: Checked In The Evening · Included", checkLine(hc.copy(checkPrice = Price(true, 0, "Included")), status))
        assertEquals("Court Check: Checked In The Evening · 2 Credits. All 1 places are used.",
            checkLine(hc.copy(checkPrice = Price(false, 2, "2 Credits", "All 1 places are used.")), status))
        assertEquals("Court Check: The case is decided.",
            checkLine(hc.copy(checkStopped = true, checkStoppedText = "The case is decided.", checkPrice = Price(true, 0, "Included")), status))
        assertEquals("Court Check: Checked In The Evening", checkLine(hc, status))
    }

    @Test fun addAndSearchPrices() {
        assertNull(parseCredits(read("{}")).showAdd)
        val c = parseCredits(read("""{"show":{"add":{"included":true,"label":"Included","text":"Finding the case is included in your plan."},"search":{"label":"Included","included":true}}}"""))
        assertEquals("Finding the case is included in your plan.", findLine("Finding", c.showAdd, 4))
        assertEquals("2 Matches · Included", matchesHeader(2, false, 6, c.showSearch?.label))
        assertEquals("Nothing was added.", notThisCaseNote(0))
        assertEquals("Fetch Again From Court (9 Credits)", againLabel(BoardOrder(1, "", null, "Order", "on_file", 0, 1, null, null), 9))
    }

    @Test fun turnOnChecks() {
        val p = parsePlan(read("""{"status":"expired","checks_stopped":true,"checks_cost":2,"checks_per":"hearing"}"""))!!
        assertEquals("2 Credits A Hearing", checksPrice(p))
        assertEquals("Turn on court checks for your cases? Each hearing with news costs 2 credits. Nothing is charged now.", checksAsk(p))
        assertFalse(parsePlan(read("""{"status":"none"}"""))!!.checksStopped)
    }
}
