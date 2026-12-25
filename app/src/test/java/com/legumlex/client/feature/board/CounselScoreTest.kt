package com.legumlex.client.feature.board

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CounselScoreTest {
    private val home = mapOf(
        "profile" to mapOf(
            "name" to "Loop App Advocate", "display_name" to "Adv. Loop App Advocate", "initials" to "LAA", "bar_council" to "Punjab", "enrolment_no" to "ZZ/9001/2015",
            "years_at_bar" to 11.0, "chambers" to "214, District Courts, Ludhiana, 141001", "email" to "loop@example.org", "mobile" to "+919000000098",
            "courts" to 4.0, "districts" to listOf("Court No. 6", "Ludhiana", "room 2", "", "Jalandhar"), "districts_n" to 2.0, "days_on_platform" to 0.0,
        ),
        "tiles" to mapOf(
            "diary" to mapOf("ongoing" to 11.0, "criminal" to 1.0, "civil" to 8.0, "ni" to 1.0, "unknown" to 1.0),
            "this_month" to mapOf("month" to "November 2026", "hearings" to 14.0, "busiest" to mapOf("date" to "2026-11-08", "count" to 3.0)),
            "dates_caught" to mapOf("count" to 2.0),
            "disposed" to mapOf("this_year" to 0.0, "oldest_running_year" to 2021.0),
        ),
        "analytics" to mapOf("specialty" to mapOf(
            "lean" to mapOf("side" to "civil", "degree" to "focused", "title" to "People Focused", "sentence" to "Your practice puts people first", "civil" to 7.0, "criminal" to 3.0, "score" to 7.0),
            "mix" to listOf(mapOf("label" to "Suits", "side" to "civil", "share" to 60.0), mapOf("label" to "Bail", "side" to "criminal", "share" to 0.0)),
        )),
    )

    @Test fun readsTheHome() {
        val h = parseHome(home)
        assertEquals("Adv. Loop App Advocate", h.profile.displayName)
        assertEquals(11, h.profile.yearsAtBar)
        assertEquals(listOf("Ludhiana", "Jalandhar"), h.profile.districts)
        assertEquals(11, h.tiles.ongoing)
        assertEquals(14, h.tiles.hearings)
        assertEquals("2026-11-08", h.tiles.busiestDate)
        assertEquals(2021, h.tiles.oldestRunningYear)
        assertEquals(HomeLean("civil", "People Focused", 7, 3, "Your practice puts people first", 7), h.specialty.lean)
        assertEquals(listOf(MixShare("Suits", 60, "civil"), MixShare("Bail", 0, "criminal")), h.specialty.mix)
    }

    @Test fun missingKeysDoNotCrash() {
        val h = parseHome(mapOf("profile" to mapOf("name" to "X")))
        assertNull(h.profile.yearsAtBar)
        assertEquals(0, h.tiles.ongoing)
        assertNull(h.tiles.oldestRunningYear)
        assertNull(h.specialty.lean)
        assertTrue(h.specialty.mix.isEmpty())
        // A mix row without a side reads as unknown; a side with one score is none.
        val m = parseHome(mapOf("analytics" to mapOf("specialty" to mapOf("lean" to mapOf("side" to "civil", "civil" to 5.0), "mix" to listOf(mapOf("label" to "X", "share" to 10.0)))))).specialty
        assertNull(m.lean)   // a lean without a title or a score is none
        assertEquals(TraitSide.Unknown, traitSide(m.mix[0].side))
        assertEquals(TraitSide.Unknown, traitSide("something new"))
        assertEquals(TraitSide.Both, traitSide("both"))
    }

    @Test fun tileLines() {
        val h = parseHome(home)
        assertEquals("Civil 8 · Criminal 1 · NI Act 1 · 1 not known", diaryLine(h.tiles))
        assertEquals("Busiest: Sun 8 Nov, 3", busiestLine(h.tiles))
        assertEquals("Oldest running: filed 2021", oldestLine(h.tiles))
        assertEquals("Civil 2 · Criminal 0", diaryLine(h.tiles.copy(civil = 2, criminal = 0, ni = 0, unknown = 0)))
        assertEquals("Nothing listed yet", busiestLine(h.tiles.copy(busiestDate = null)))
        assertEquals("No running case yet", oldestLine(h.tiles.copy(oldestRunningYear = null)))
    }

    private fun counts(shares: List<Int>) = tickOwners(shares).let { o -> shares.indices.map { i -> o.count { it == i } } to o.count { it == null } }

    @Test fun ticksAreSharedByShare() {
        assertEquals(listOf(20, 10, 3, 3, 3) to 1, counts(listOf(50, 25, 8, 8, 8)))
        assertEquals(40, tickOwners(listOf(50, 25, 8, 8, 8)).size)
        assertEquals(listOf(40) to 0, counts(listOf(100)))
        assertEquals(listOf(0) to 40, counts(listOf(2)))
        assertEquals(listOf(1) to 39, counts(listOf(3)))
        assertEquals(40, tickOwners(emptyList()).count { it == null })
    }

    @Test fun sharesUnder100LeaveOffTicks() {
        assertEquals(listOf(20, 16) to 4, counts(listOf(50, 40)))   // 90 percent: 36 ticks, 4 off
        val o = tickOwners(listOf(60, 30))
        assertEquals((0 until 24).map { 0 } + (0 until 12).map { 1 } + (0 until 4).map { null }, o)
    }

    @Test fun aSmallRowKeepsOneTickAndTheLargestRemainderGetsTheSpare() {
        assertEquals(listOf(39, 1) to 0, counts(listOf(97, 3)))   // 3 percent is 1.2 ticks: one; the spare tick goes to the 97 (.8)
        assertEquals(listOf(40, 0) to 0, counts(listOf(98, 2)))   // 2 percent gets none
    }

    @Test fun coloursStepBySideAndRank() {
        assertEquals(0xFF18181BL, tickColour(TraitSide.Civil, 0, 0, false))
        assertEquals(0xFF52525BL, tickColour(TraitSide.Civil, 1, 5, false))
        assertEquals(0xFFA1A1AAL, tickColour(TraitSide.Civil, 9, 0, false))
        assertEquals(0xFFFAFAFAL, tickColour(TraitSide.Civil, 0, 0, true))
        assertEquals(0xFFF5C518L, tickColour(TraitSide.Criminal, 0, 3, false))
        assertEquals(0xFFC9A013L, tickColour(TraitSide.Criminal, 1, 0, false)); assertEquals(0xFFFDE68AL, tickColour(TraitSide.Criminal, 1, 0, true))
        assertEquals(0xFF9C7C0FL, tickColour(TraitSide.Criminal, 5, 0, false)); assertEquals(0xFFFEF3C7L, tickColour(TraitSide.Criminal, 5, 0, true))
        assertEquals(0xFF18181BL, tickColour(TraitSide.Both, 0, 0, false))
        assertEquals(0xFFF5C518L, tickColour(TraitSide.Both, 0, 1, false))
        assertEquals(0xFF18181BL, tickColour(TraitSide.Both, 0, 2, false))
        assertNull(tickColour(TraitSide.Unknown, 0, 0, false))
    }

    @Test fun ringRowsAreLargestFirstWithoutEmptyOnes() {
        val rows = ringRows(listOf(MixShare("A", 10), MixShare("B", 0), MixShare("C", 60), MixShare("D", 10)))
        assertEquals(listOf("C", "A", "D"), rows.map { it.label })
    }

    @Test fun hitTest() {
        val o = tickOwners(listOf(50, 25))   // row 0: ticks 0..19, row 1: 20..29, off: 30..39; centre (100,100), ring 62..98
        assertEquals(0, hitTick(180f, 100f, 100f, 100f, 62f, 98f, o))         // east (90 degrees, tick 10), on the ring
        assertEquals(1, hitTick(100f, 180f, 100f, 100f, 62f, 98f, o))         // south (180 degrees, tick 20)
        assertNull(hitTick(20f, 100f, 100f, 100f, 62f, 98f, o))               // west (270 degrees, tick 30): an off tick
        assertEquals(0, hitTick(100f, 20f, 100f, 100f, 62f, 98f, o))          // north (tick 0), and the wrap past 355 degrees
        assertEquals(0, hitTick(97f, 20f, 100f, 100f, 62f, 98f, o))
        assertNull(hitTick(100f, 100f, 100f, 100f, 62f, 98f, o))              // the hole
        assertNull(hitTick(215f, 100f, 100f, 100f, 62f, 98f, o))              // outside
    }

    private val lean = HomeLean("civil", "People Focused", 7, 3, "Your practice puts people first", 7)

    @Test fun headingIsTheSentenceThenTheTitleThenYourPractice() {
        assertEquals("Your practice puts people first", ringHeading(lean))
        assertEquals("People Focused", ringHeading(lean.copy(sentence = "", score = null)))   // an older server: no sentence
        assertEquals("Your practice", ringHeading(null))
    }

    @Test fun scoreAndDescription() {
        assertEquals(7, scoreOf(lean))
        assertNull(scoreOf(null))
        assertNull(scoreOf(lean.copy(score = null)))
        assertEquals("Your practice puts people first, score 7 out of 10", ringDescription(lean))
        assertEquals("Your practice", ringDescription(null))
    }

    @Test fun winningSideReachesFurtherIn() {
        assertTrue(isWinningRow(lean, MixShare("Suits", 60, "civil")))
        assertTrue(!isWinningRow(lean, MixShare("Bail", 20, "criminal")))
        assertTrue(!isWinningRow(null, MixShare("Suits", 60, "civil")))
        assertEquals(65f, tickInner(true)); assertEquals(70f, tickInner(false))
    }

    @Test fun aPickShowsNameOverPercentage() {
        assertEquals("Bail" to "25%", pickedLines(MixShare("Bail", 25, "criminal")))
    }

    @Test fun countUpRunsToTheTargetAndNeverPast() {
        assertEquals(0, countUp(7, 0f, 1000f))
        assertEquals(4, countUp(7, 500f, 1000f))
        assertEquals(7, countUp(7, 1000f, 1000f))
        assertEquals(7, countUp(7, 5000f, 1000f))
        assertEquals(0, countUp(7, -5f, 1000f))
        assertEquals(7, countUp(7, 0f, 0f))   // reduced motion: no run, the target at once
    }

    @Test fun profileRollLines() {
        val p = parseHome(home).profile
        assertEquals("Bar Council of Punjab", councilLine(p))
        assertEquals("11 years at the Bar", yearsLine(p))
        assertEquals("1 year at the Bar", yearsLine(p.copy(yearsAtBar = 1)))
        assertEquals("", yearsLine(p.copy(yearsAtBar = null)))
        assertEquals("", councilLine(p.copy(barCouncil = "")))
        assertEquals(listOf("Civil Litigator (Suits)", "Ludhiana"), profileSubs("Civil Litigator (Suits)", p))
        assertEquals(listOf("Ludhiana"), profileSubs("", p))
        assertEquals(listOf("Moga"), profileSubs("", p.copy(homeDistrict = "Moga")))   // their own first, as the District line
    }

    @Test fun theDistrictLineIsAPlaceNeverACourtRoom() {
        val p = parseHome(home).profile
        assertEquals("Ludhiana · Jalandhar", districtLine(p))                              // none chosen: the cases' districts
        assertEquals("Moga", districtLine(p.copy(homeDistrict = "Moga")))
        val rooms = parseHome(mapOf("profile" to mapOf("districts" to listOf("Court No. 6", "Court No. 2")))).profile
        assertEquals("Not chosen", districtLine(rooms)); assertEquals(emptyList<String>(), profileSubs("", rooms))
        assertEquals(listOf("Courtallam"), parseHome(mapOf("profile" to mapOf("districts" to listOf("Courtallam")))).profile.districts)   // a place that only begins so
    }

    /** REQ-140 (owner): the card starts closed and nothing is edited on it. */
    @Test fun theProfileCardStartsClosedAndIsReadOnly() {
        val card = java.io.File("src/main/java/com/legumlex/client/feature/board/CounselHome.kt").readText()
        assertTrue(card.contains("getBoolean(\"details_open\", false)")); assertFalse(card.contains("\"Edit"))
    }

    @Test fun tradeAndLeanReadTolerantly() {
        fun sp(vararg e: Pair<String, Any?>) = parseHome(mapOf("analytics" to mapOf("specialty" to mapOf(*e)))).specialty
        assertEquals("Civil Litigator (Suits)", sp("trade" to mapOf("forming" to false, "name" to "Civil Litigator (Suits)")).trade)
        assertEquals("", sp("trade" to mapOf("forming" to true, "name" to null)).trade)
        assertEquals("", sp().trade)
        // A null lean, and a lean without a sentence or score (an older server).
        assertNull(sp("lean" to null).lean)
        val old = sp("lean" to mapOf("side" to "civil", "title" to "People Focused", "civil" to 7.0, "criminal" to 3.0)).lean!!
        assertEquals("", old.sentence); assertNull(old.score)
    }

    @Test fun serverLeansReadAsGiven() {
        val cases = listOf(
            Triple("civil", "People Leaning", 6), Triple("civil", "People Focused", 7), Triple("civil", "People Specialist", 9),
            Triple("criminal", "Justice Leaning", 4), Triple("criminal", "Justice Focused", 3), Triple("criminal", "Penal Specialist", 1),
            Triple("even", "Balanced", 5),
        )
        for ((side, title, civil) in cases) {
            val l = parseHome(mapOf("analytics" to mapOf("specialty" to mapOf("lean" to mapOf("side" to side, "title" to title, "civil" to civil.toDouble(), "criminal" to (10 - civil).toDouble()))))).specialty.lean!!
            assertEquals(HomeLean(side, title, civil, 10 - civil), l)
            assertEquals(title, ringHeading(l))
            assertTrue(title.split(" ").size <= 2)   // two words at most: a wrap can only fall at the one space
        }
    }

    @Test fun keyWordAndRingSize() {
        assertEquals(KeyWordSplit("Your practice puts ", "people", " first"), splitKeyWord("Your practice puts people first"))
        assertEquals("injustice", splitKeyWord("Your practice stands against injustice")?.key)
        assertEquals("Justice", splitKeyWord("Your practice serves Justice")?.key)
        assertEquals("both sides", splitKeyWord("Your practice serves both sides")?.key)
        assertNull(splitKeyWord("Your practice leans on procedure"))
        assertEquals(120, ringSizeDp(358f)); assertEquals(104, ringSizeDp(328f))
        assertEquals(24, enrolmentSp(328f)); assertEquals(26, enrolmentSp(358f))
        // No lean: no ring, the heading falls back, no score.
        assertEquals("Your practice", ringHeading(null)); assertNull(scoreOf(null)); assertNull(splitKeyWord("Your practice"))
    }
}
