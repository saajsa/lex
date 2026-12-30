package com.legumlex.client.feature.board

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/** REQ-038, owner 24 Nov 2026: the case page's head (number, then title), the next date element, the hearing rows' meta, and the switch. */
class CaseHeadTest {
    private val today = LocalDate.of(2026, 11, 25)
    private fun case(next: String?, stage: String = "", moved: String? = null) = parseCase(mapOf("id" to 1.0, "next_date" to next, "stage" to stage, "date_moved_on" to moved))
    private fun src(path: String) = java.io.File("src/main/java/com/legumlex/client/feature/board/$path").takeIf { it.isFile }?.readText()

    @Test fun theTitleStepsDownAndOnlyThenEllipsizes() {
        assertEquals(30 to 2, TITLE_STEPS.first())          // full size over 2 lines
        assertEquals(4, TITLE_STEPS.last().second)          // the smallest allows 4 lines
        assertTrue(TITLE_STEPS.zipWithNext().all { (a, b) -> b.first < a.first && b.second >= a.second })
        assertEquals(0, nextTitleStep(0, overflowed = false))
        assertEquals(1, nextTitleStep(0, overflowed = true))
        assertEquals(TITLE_STEPS.lastIndex, nextTitleStep(TITLE_STEPS.lastIndex, overflowed = true))   // stays at the smallest
    }

    @Test fun theHeadAndTheSwitch() {
        assertEquals(40 to 24, TOGGLE_W to TOGGLE_H)
        val head = src("BoardHead.kt") ?: return
        val toggle = head.substringAfter("internal fun LexToggle(").substringBefore("\n}\n")
        assertTrue(toggle.contains("role = Role.Switch") && toggle.contains("minimumInteractiveComponentSize()") && toggle.contains("if (reduced) snap() else spring("))
        val screen = src("BoardCasesScreen.kt")!!
        assertFalse(screen.contains("material3.Switch("))
        assertFalse(screen.contains("PageHeader(eyebrow = \"Case\""))       // no "Case" eyebrow
        // Owner, 20 Dec 2026: the head is the case card (Watch in its cutout, the next case beside it); four quick actions; Needs Your Eye as a block.
        assertTrue(screen.contains("CaseCard(x, watching") && screen.contains("CaseQuickActions(") && screen.contains("EyeBlock(eyeDate"))
        assertFalse(screen.contains("NextDateElement") || head.contains("NextDateElement") || head.contains("fun nextElement"))
        assertTrue(screen.contains("mark = dateMark(x, today)?.takeIf { it != Sym.Undated }, moved = movedToday(x, today),"))
        val card = src("BoardCaseCard.kt")!!
        val sw = card.substringAfter("private fun WatchSwitch(").substringBefore("\n}\n")
        assertTrue(sw.contains("role = Role.Switch") && sw.contains("if (reduced) snap"))
        // The Hearings header is the word alone: share and update left it for the quick actions.
        assertTrue(src("BoardHearings.kt")!!.contains("Eyebrow(\"Hearings\""))
        val heading = head.substringAfter("internal fun CaseHeading(").substringBefore("\n}\n")
        assertTrue(heading.indexOf("c.heading.uppercase()") < heading.indexOf("partiesText(c"))   // the number, then the title
    }

    // REQ-051 polish: the title line is dropped when it reads as the number line. The shape is dev case 16791 as customers_api sends it:
    // no case number, no parties, and title = the CNR (Board_model::short_title falls back to cino).
    private fun stub(vararg kv: Pair<String, Any?>) = parseCase(mapOf("id" to 16791.0, "cnr" to "ZZMM010000932026", "case_no" to "",
        "title" to "ZZMM010000932026", "petitioner" to "", "respondent" to "") + kv)

    @Test fun theCnrShowsOnceInTheHeader() {
        assertTrue(titleRepeatsNumber(stub()))
        assertTrue(titleRepeatsNumber(stub("title" to "")))                     // no title at all: the CNR fallback
        assertTrue(titleRepeatsNumber(stub("title" to " zzmm 0100 0093 2026 ")))  // case and spaces ignored
        assertTrue(titleRepeatsNumber(stub("petitioner" to "A", "title" to "")))  // one party alone names nothing
        assertFalse(titleRepeatsNumber(stub("case_no" to "CS/93/2026")))         // a number: the CNR title is a different line
        assertFalse(titleRepeatsNumber(stub("title" to "A v. B")))
        assertFalse(titleRepeatsNumber(stub("petitioner" to "A", "respondent" to "B")))
        assertTrue(titleRepeatsNumber(stub("case_no" to "Writ 55", "title" to "WRIT 55")))
        assertTrue(sameText("A B", "ab")); assertFalse(sameText("AB", "ABC"))
    }

    @Test fun theCalendarShowsTheCnrOnce() {
        assertEquals("CNR", timelineNumberLine(stub()))
        assertEquals("ZZMM010000932026", partiesText(stub(), androidx.compose.ui.graphics.Color.Gray).text)
        assertEquals("CS/93/2026", timelineNumberLine(stub("case_no" to "CS/93/2026")))
        assertEquals("ZZMM010000932026", timelineNumberLine(stub("title" to "A v. B")))   // a title but no number: the CNR line, as before
        assertEquals("", timelineNumberLine(stub("case_no" to "Writ 55", "title" to "Writ 55")))
    }
}
