package com.legumlex.client.feature.board

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** REQ-109: Add By Case Number: the lists and matches parse tolerantly; the words are the web's. */
class CaseNumberSearchTest {
    @Test fun courtsAndTypes() {
        val c = parseCourts(mapOf("courts" to listOf(mapOf("code" to "PBMG01", "label" to "District Court, Moga", "district" to "Moga", "state" to "Punjab", "mine" to true), mapOf("code" to "", "label" to "x"), mapOf("code" to "HRFB01"))))
        assertEquals(2, c.size)
        assertTrue(c[0].mine); assertFalse(c[1].mine); assertEquals("", c[1].label)
        assertEquals(listOf(CaseTypeOption("CC", "Complaint Case")), parseCaseTypes(mapOf("case_types" to listOf(mapOf("code" to "CC", "label" to "Complaint Case"), mapOf("label" to "none")))))
        assertTrue(parseCourts(emptyMap()).isEmpty())
    }

    @Test fun matchesCachedAndCharged() {
        val r = parseCaseSearch(mapOf("matches" to listOf(
            mapOf("cnr" to "PBMG010012342025", "case_no" to "CC/52/2025", "filing_no" to "61/2025", "filing_date" to "2025-03-04", "status" to "Pending", "court" to "Moga", "petitioner" to "A", "respondent" to "B"),
            mapOf("case_no" to "no cnr"),
        ), "cached" to false, "charged" to 1.0, "balance" to 46.0))
        assertEquals(1, r.matches.size); assertFalse(r.cached); assertEquals(1, r.charged); assertEquals(46, r.balance)
        assertEquals("A versus B", matchParties(r.matches[0]))
        assertEquals("Filing 61/2025 · Filed 4 Mar 2025 · Pending · Moga".replace("4 Mar 2025", BoardDates.long(BoardDates.parse("2025-03-04")!!)), matchMeta(r.matches[0]))
        val c = parseCaseSearch(mapOf("matches" to emptyList<Any>(), "cached" to true))
        assertTrue(c.cached); assertEquals(0, c.charged); assertNull(c.balance)
    }

    @Test fun wordsAndChecks() {
        assertTrue(caseSearchNote(0, false).startsWith("No case was found"))
        assertTrue(caseSearchNote(2, true).contains("no charge"))
        assertTrue(caseSearchNote(2, false).startsWith("Several cases"))
        assertTrue(searchNumberOk("52")); assertFalse(searchNumberOk("5/2")); assertFalse(searchNumberOk(""))
        assertTrue(searchYearOk("2025")); assertFalse(searchYearOk("25"))
    }
}
