package com.legumlex.client.feature.board

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** REQ-109 A1: the suggest answer parses tolerantly, matches carry the server's ranking fields, and the wizard's small rules. */
class CaseNumberSuggestTest {
    private val body = mapOf(
        "parsed" to mapOf("type" to "CC", "type_code" to "CC", "number" to "52", "year" to "2025", "cnr" to false),
        "types" to mapOf(
            "mine" to listOf(mapOf("code" to "CC", "label" to "Criminal Complaint Case", "count" to 14.0), mapOf("label" to "no code")),
            "other" to listOf(mapOf("code" to "CHI", "label" to "Challan", "count" to 0)),
        ),
        "courts" to mapOf(
            "level" to "mag", "level_label" to "Magistrate Courts", "hidden" to 6.0,
            "mine" to listOf(mapOf("code" to "PBMO01", "label" to "Chief Judicial Magistrate, Moga", "district" to "Moga", "count" to 9)),
            "other" to listOf(mapOf("code" to "PBMO02", "label" to "Judicial Magistrate First Class, Bagha Purana", "district" to "Moga", "count" to 0)),
        ),
    )

    @Test fun suggestParses() {
        val s = parseSuggest(body)
        assertEquals(SuggestParsed("CC", "CC", "52", "2025", false), s.parsed)
        assertEquals(listOf(SuggestType("CC", "Criminal Complaint Case", 14)), s.typesMine)   // a row with no code is dropped
        assertEquals("CHI", s.typesOther.single().code)
        assertEquals("Magistrate Courts", s.levelLabel); assertEquals(6, s.hidden)
        assertEquals(9, s.courtsMine.single().count); assertEquals(0, s.courtsOther.single().count)
    }

    @Test fun emptyAnswerIsNothing() {
        val s = parseSuggest(emptyMap())
        assertFalse(s.parsed.cnr); assertEquals("", s.parsed.typeCode); assertTrue(s.typesMine.isEmpty()); assertTrue(s.courtsMine.isEmpty()); assertEquals(0, s.hidden)
        assertTrue(parseSuggest(mapOf("parsed" to mapOf("cnr" to true))).parsed.cnr)
    }

    @Test fun matchRankingFieldsAreKeptInOrder() {
        val r = parseCaseSearch(mapOf("matches" to listOf(
            mapOf("cnr" to "A1", "case_no" to "CC/52/2025", "status" to "Pending", "pending" to true, "likely" to true, "likely_reason" to "Your Client: Gurmeet Kaur"),
            mapOf("cnr" to "B2", "case_no" to "CC/52/2025", "status" to "Disposed", "pending" to false),
        ), "cached" to false))
        assertEquals(listOf("A1", "B2"), r.matches.map { it.cnr })   // as the server ranked them
        assertTrue(r.matches[0].pending); assertTrue(r.matches[0].likely); assertEquals("Your Client: Gurmeet Kaur", r.matches[0].likelyReason)
        assertFalse(r.matches[1].likely); assertEquals("", r.matches[1].likelyReason)
    }

    @Test fun numberStepRules() {
        val ok = SuggestParsed("CC", "CC", "52", "2025", false)
        assertTrue(numberReady(ok)); assertFalse(typeStepNeeded(ok))
        val noType = SuggestParsed("", "", "52", "2025", false)
        assertTrue(typeStepNeeded(noType)); assertEquals("CS", typeInForce(noType, "CS")); assertEquals("CC", typeInForce(ok, "CS"))
        assertFalse(numberReady(SuggestParsed("CC", "CC", "52", "", false))); assertTrue(numberReady(SuggestParsed("", "", "", "", true)))
        assertEquals("CC 52/2025", withYear("CC 52/", 2025).replace("CC 52/2025", "CC 52/2025"))
        assertEquals("52/2026", withYear("52 ", 2026)); assertEquals("PBMO030002682025", cnrOf("pbmo 0300-02682025"))
    }

    @Test fun courtWords() {
        val s = parseSuggest(body)
        assertEquals("Your Magistrate Courts" to "Other Magistrate Courts In Moga", courtGroupLabels(s, false))
        assertEquals("Matching Courts", courtGroupLabels(s, true).second)
        assertEquals("Other Courts In Your District", courtGroupLabels(parseSuggest(emptyMap()), false).second)
        assertEquals("6 Courts Hidden: They Do Not Hear Criminal Complaint Case", hiddenNote(6, typeName(s, "CC")))
        assertEquals("In Your Diary · 9 Cases", courtMeta(s.courtsMine[0])); assertEquals("In Your Diary · 1 Case", courtMeta(SuggestCourt("x", "y", "Moga", 1))); assertEquals("Moga", courtMeta(s.courtsOther[0]))
        assertEquals("CC/52/2025", caseLabel("CC", "52", "2025")); assertEquals("?/52/?", caseLabel("", "52", ""))
        assertEquals(listOf("Connecting To eCourts", "Searching Chief Judicial Magistrate", "Matching CC 52 Of 2025", "Ranking Against Your Clients"), searchTicks("Chief Judicial Magistrate, Moga", "CC", "52", "2025"))
        assertEquals("4 Matches · 0.6 Credit Used", matchesHeader(4, false, 6)); assertEquals("4 Matches · Credits Used", matchesHeader(4, false)); assertEquals("1 Match · No Charge Today", matchesHeader(1, true))
    }

    @Test fun refusedFieldGoesBack() {
        assertEquals(1, fieldStep("year", true)); assertEquals(2, fieldStep("case_type", true)); assertEquals(1, fieldStep("case_type", false)); assertEquals(3, fieldStep("court", true)); assertEquals(3, fieldStep(null, true))
        assertEquals(listOf(0, 1, 2, 3, 4, 4, 5, 5), (0..7).map { caseNumberBar(it) })
    }

    @Test fun districtFieldsParse() {
        val s = parseSuggest(body + mapOf("district" to "Moga", "home" to "Ludhiana", "districts" to listOf(mapOf("name" to "Moga", "count" to 9), mapOf("count" to 1)),
            "courts" to mapOf("any" to true, "mine" to emptyList<Any>())))
        assertEquals("Moga", s.district); assertEquals("Ludhiana", s.home); assertTrue(s.any)
        assertEquals(listOf(SuggestDistrict("Moga", 9)), s.districts)   // a row with no name is dropped
        val none = parseSuggest(body)
        assertEquals("", none.district); assertFalse(none.any); assertTrue(none.districts.isEmpty())
    }

    @Test fun searchSourceAndCourtCodeParse() {
        val r = parseCaseSearch(mapOf("source" to "index", "matches" to listOf(mapOf("cnr" to "A1", "court" to "CJM Moga", "court_code" to "PBMO01"))))
        assertEquals("index", r.source); assertEquals("PBMO01", r.matches.single().courtCode); assertEquals("", parseCaseSearch(emptyMap()).source)
        assertEquals("Searching Every Court In Moga", searchTicks("", "CC", "52", "2025", "Moga")[1]); assertEquals("Any Court In Moga", anyCourtLabel("Moga"))
    }

    @Test fun homeSourceParsesAndWords() {
        assertEquals("profile", parseSuggest(body + mapOf("home_source" to "profile")).homeSource)
        assertEquals("none", parseSuggest(body + mapOf("home_source" to "bogus")).homeSource)
        assertEquals("none", parseSuggest(body).homeSource)
        assertEquals("From Your Profile", districtWhy("profile", false, true)); assertEquals("From Your Diary", districtWhy("diary", false, true))
        assertEquals("From Your City", districtWhy("city", false, true)); assertEquals("Chosen", districtWhy("diary", true, true))
        assertEquals("", districtWhy("none", false, true)); assertEquals("Pick The District You Mostly Appear In. We Remember It.", districtWhy("profile", false, false))
    }

    @Test fun homeDistrictParses() {
        val p = parseHome(mapOf("profile" to mapOf("name" to "X", "home_district" to "Moga", "district_options" to listOf("Moga", "", "Ludhiana", 5)), "tiles" to emptyMap<String, Any?>())).profile
        assertEquals("Moga", p.homeDistrict); assertEquals(listOf("Moga", "Ludhiana"), p.districtOptions)
        val none = parseHome(mapOf("profile" to mapOf("name" to "X"), "tiles" to emptyMap<String, Any?>())).profile
        assertEquals("", none.homeDistrict); assertTrue(none.districtOptions.isEmpty())
        assertEquals("Moga", chambersFields("a", "", "", " Moga ")["district"]); assertFalse(chambersFields("a", "", "").containsKey("district"))
    }
}
