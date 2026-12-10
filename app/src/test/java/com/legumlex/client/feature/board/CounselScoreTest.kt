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
            "courts" to 4.0, "districts" to listOf("Ludhiana", "Jalandhar"), "districts_n" to 2.0, "days_on_platform" to 0.0,
        ),
        "tiles" to mapOf(
            "diary" to mapOf("ongoing" to 11.0, "criminal" to 1.0, "civil" to 8.0, "ni" to 1.0, "unknown" to 1.0),
            "this_month" to mapOf("month" to "November 2026", "hearings" to 14.0, "busiest" to mapOf("date" to "2026-11-08", "count" to 3.0)),
            "dates_caught" to mapOf("count" to 2.0),
            "disposed" to mapOf("this_year" to 0.0, "oldest_running_year" to 2021.0),
        ),
        "analytics" to mapOf("specialty" to mapOf(
            "side" to mapOf("civil" to 6.2, "criminal" to 3.8),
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
        assertEquals(HomeSide(6.2, 3.8), h.specialty.side)
        assertEquals(listOf(MixShare("Suits", 60, "civil"), MixShare("Bail", 0, "criminal")), h.specialty.mix)
    }

    @Test fun missingKeysDoNotCrash() {
        val h = parseHome(mapOf("profile" to mapOf("name" to "X")))
        assertNull(h.profile.yearsAtBar)
        assertEquals(0, h.tiles.ongoing)
        assertNull(h.tiles.oldestRunningYear)
        assertNull(h.specialty.side)
        assertTrue(h.specialty.mix.isEmpty())
        // A mix row without a side reads as unknown; a side with one score is none.
        val m = parseHome(mapOf("analytics" to mapOf("specialty" to mapOf("side" to mapOf("civil" to 5.0), "mix" to listOf(mapOf("label" to "X", "share" to 10.0)))))).specialty
        assertNull(m.side)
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

    @Test fun scoresShowHalvesAndWholeNumbers() {
        assertEquals("8.5", scoreText(8.5))
        assertEquals("7", scoreText(7.0))
        assertEquals("0", scoreText(0.0))
    }

    private fun near(a: Float, b: Float) = assertEquals(a, b, 0.01f)

    @Test fun arcsFromSharesThatSumTo100() {
        val a = arcSpans(listOf(50, 25, 25))
        near(1f, a[0].start); near(178f, a[0].sweep)
        near(181f, a[1].start); near(88f, a[1].sweep)
        near(271f, a[2].start); near(88f, a[2].sweep)
        near(359f, a[2].start + a[2].sweep)
    }

    @Test fun arcsFromSharesUnder100LeaveTheRestEmpty() {
        val a = arcSpans(listOf(40, 20))
        near(1f, a[0].start); near(142f, a[0].sweep)
        near(145f, a[1].start); near(70f, a[1].sweep)
    }

    @Test fun aTinyShareStaysNonNegativeAndALoneArcHasNoGap() {
        assertEquals(0f, arcSpans(listOf(90, 0, 10))[1].sweep, 0f)
        near(1.6f, arcSpans(listOf(99, 1))[1].sweep)
        val one = arcSpans(listOf(100))[0]
        near(0f, one.start); near(360f, one.sweep)
        assertTrue(arcSpans(emptyList()).isEmpty())
    }

    @Test fun ringRowsAreLargestFirstWithoutEmptyOnes() {
        val rows = ringRows(listOf(MixShare("A", 10), MixShare("B", 0), MixShare("C", 60), MixShare("D", 10)))
        assertEquals(listOf("C", "A", "D"), rows.map { it.label })
    }

    @Test fun aWholeRingIsACircle() {
        assertTrue(isFullRing(arcSpans(listOf(100))[0].sweep))
        assertFalse(isFullRing(arcSpans(listOf(99, 1))[0].sweep))
        assertFalse(isFullRing(arcSpans(listOf(50, 50))[0].sweep))
    }

    @Test fun labelsFromEightPercent() {
        assertFalse(showsLabel(7)); assertTrue(showsLabel(8)); assertTrue(showsLabel(9))
    }

    @Test fun coloursStepBySideAndRank() {
        assertEquals(0xFF18181BL, arcColour(TraitSide.Civil, 0, false))
        assertEquals(0xFF52525BL, arcColour(TraitSide.Civil, 1, false))
        assertEquals(0xFFA1A1AAL, arcColour(TraitSide.Civil, 9, false))
        assertEquals(0xFFFAFAFAL, arcColour(TraitSide.Civil, 0, true))
        assertEquals(0xFFF5C518L, arcColour(TraitSide.Criminal, 0, false))
        assertEquals(0xFFFEF3C7L, arcColour(TraitSide.Criminal, 5, false))
        assertNull(arcColour(TraitSide.Both, 0, false))
        assertNull(arcColour(TraitSide.Unknown, 0, false))
    }

    @Test fun labelColourReadsAtFourPointFive() {
        for (dark in listOf(false, true)) for (side in listOf(TraitSide.Civil, TraitSide.Criminal)) for (rank in 0..5) {
            val arc = arcColour(side, rank, dark)!!
            assertTrue("$side $rank $dark", contrast(labelColour(arc), arc) >= 4.5)
        }
        assertEquals(LabelLight, labelColour(0xFF18181BL))
        assertEquals(LabelDark, labelColour(0xFFF5C518L))
    }

    @Test fun hitTest() {
        val spans = arcSpans(listOf(50, 50))   // right half (1..179) then left half (181..359), centre (100,100), ring 64..88
        assertEquals(0, hitArc(176f, 100f, 100f, 100f, 62f, 90f, spans))      // east, on the ring
        assertEquals(1, hitArc(24f, 100f, 100f, 100f, 62f, 90f, spans))       // west
        assertNull(hitArc(100f, 176f, 100f, 100f, 62f, 90f, spans))           // due south: in the gap at 180 degrees
        assertNull(hitArc(100f, 100f, 100f, 100f, 62f, 90f, spans))           // the hole
        assertNull(hitArc(199f, 100f, 100f, 100f, 62f, 90f, spans))           // outside
    }

    @Test fun centreText() {
        val side = HomeSide(6.2, 3.8)
        assertEquals(listOf("Civil 6.2", "Criminal 3.8"), centreLines(side, null))
        assertTrue(centreLines(null, null).isEmpty())
        assertEquals(listOf("25%", "Bail"), centreLines(side, MixShare("Bail", 25, "criminal")))
        assertEquals(listOf("25%", "Bail"), centreLines(null, MixShare("Bail", 25, "criminal")))
        assertEquals("Specialty Trait, civil 6.2, criminal 3.8", ringDescription(side))
        assertEquals("Specialty Trait", ringDescription(null))
    }

    @Test fun scoreTextTrims() {
        assertEquals("10", scoreText(10.0)); assertEquals("6.2", scoreText(6.2)); assertEquals("3.8", scoreText(3.8)); assertEquals("0.6", scoreText(0.6))
    }
}
