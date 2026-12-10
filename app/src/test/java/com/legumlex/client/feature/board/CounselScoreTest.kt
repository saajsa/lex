package com.legumlex.client.feature.board

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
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
            "index" to -8.0, "band_label" to "Leans Criminal", "confidence" to "medium", "civil" to 12.5, "criminal" to 20.0, "read" to 25.0, "total" to 30.0,
            "mix" to listOf(mapOf("label" to "Suits", "share" to 60.0), mapOf("label" to "Bail", "share" to 0.0)),
            "trade" to mapOf("forming" to false, "name" to "Civil Litigation Practice", "level" to 2.0, "message" to null),
        )),
    )

    private fun spec(index: Int = 0, read: Int = 10, total: Int = 10, civil: Double = 0.0, criminal: Double = 0.0, confidence: String = "high", forming: Boolean = false, message: String = "") =
        HomeSpecialty(index, "Even", confidence, civil, criminal, read, total, emptyList(), forming, "", message)

    @Test fun readsTheHome() {
        val h = parseHome(home)
        assertEquals("Adv. Loop App Advocate", h.profile.displayName)
        assertEquals(11, h.profile.yearsAtBar)
        assertEquals(listOf("Ludhiana", "Jalandhar"), h.profile.districts)
        assertEquals(11, h.tiles.ongoing)
        assertEquals(14, h.tiles.hearings)
        assertEquals("2026-11-08", h.tiles.busiestDate)
        assertEquals(2021, h.tiles.oldestRunningYear)
        assertEquals(-8, h.specialty.index)
        assertEquals(listOf(MixShare("Suits", 60), MixShare("Bail", 0)), h.specialty.mix)
        assertFalse(h.specialty.forming)
        assertEquals("Civil Litigation Practice", h.specialty.tradeName)
    }

    @Test fun missingKeysDoNotCrash() {
        val h = parseHome(mapOf("profile" to mapOf("name" to "X")))
        assertNull(h.profile.yearsAtBar)
        assertEquals(0, h.tiles.ongoing)
        assertNull(h.tiles.oldestRunningYear)
        assertEquals(0, h.specialty.read)
        assertTrue(h.specialty.mix.isEmpty())
        assertTrue(h.specialty.forming)
        assertNotNull(tradeNote(h.specialty))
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

    @Test fun filledTicksFollowTheIndex() {
        assertEquals(0, tickFilled(-100, 5))
        assertEquals(20, tickFilled(0, 5))
        assertEquals(40, tickFilled(100, 5))
        assertEquals(24, tickFilled(20, 5))
        assertEquals(0, tickFilled(50, 0))
        assertEquals(40, tickFilled(300, 5))
    }

    @Test fun indexSignAndNumbers() {
        assertEquals("+12", indexSign(12))
        assertEquals("-8", indexSign(-8))
        assertEquals("0", indexSign(0))
        assertEquals("Civil 12.5 · Criminal 8 · 20 of 25 read", tradeSummary(spec(civil = 12.5, criminal = 8.0, read = 20, total = 25)))
    }

    @Test fun pillWeightHasAFloor() {
        assertEquals(1f, pillWeight(0), 0f)
        assertEquals(1f, pillWeight(1), 0f)
        assertEquals(60f, pillWeight(60), 0f)
    }

    @Test fun formingOrConfidenceLine() {
        assertEquals("Your practice mix is forming: a trade shows from 10 cases read.", tradeNote(spec(forming = true, message = "Your practice mix is forming")))
        assertEquals("Medium confidence", tradeNote(spec(confidence = "medium")))
        assertEquals("Low confidence", tradeNote(spec(confidence = "low")))
        assertNull(tradeNote(spec(confidence = "high")))
        assertEquals("No case read yet", bandText(spec(read = 0)))
        assertEquals("Even", bandText(spec(read = 3)))
        assertEquals("Specialty index +4, Even, high confidence", ringDescription(spec(index = 4)))
    }

    @Test fun scoresShowHalvesAndWholeNumbers() {
        assertEquals("8.5", scoreText(8.5))
        assertEquals("7", scoreText(7.0))
        assertEquals("0", scoreText(0.0))
    }

    @Test fun mixColumnsNeverNarrowerThanTheirLabel() {
        // 400 px, two gaps of 8: 384 to deal. Shares 50/25/25 would give 192/96/96; labels fit, so shares rule.
        val easy = mixPlan(listOf(40f, 50f, 50f), listOf(50, 25, 25), 400f, 8f)
        assertEquals(MixLayout.Inline, easy.layout)
        assertEquals(listOf(192f, 96f, 96f), easy.widths)
        // An 8% column whose label needs 90 px is held at 90 and the others share the rest.
        val held = mixPlan(listOf(40f, 60f, 90f), listOf(60, 32, 8), 400f, 8f)
        assertEquals(MixLayout.Inline, held.layout)
        assertEquals(90f, held.widths[2], 0f)
        assertEquals(384f, held.widths.sum(), 0.01f)
        assertTrue(held.widths.zip(listOf(40f, 60f, 90f)).all { (w, l) -> w >= l })
    }

    @Test fun mixFallsBackToALegendWhenLabelsDoNotFit() {
        val plan = mixPlan(listOf(150f, 150f, 150f, 150f), listOf(50, 25, 17, 8), 400f, 8f)
        assertEquals(MixLayout.Legend, plan.layout)
        assertEquals(376f, plan.widths.sum(), 0.01f)
        assertEquals(188f, plan.widths[0], 0.01f)
        assertEquals(MixLayout.Inline, mixPlan(emptyList(), emptyList(), 400f, 8f).layout)
        // A zero share still gets a sliver (weight 1).
        assertTrue(mixPlan(listOf(300f, 300f), listOf(100, 0), 400f, 8f).widths[1] > 0f)
    }
}
