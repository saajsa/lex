package com.legumlex.client.feature.board

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CounselSaturationTest {
    // Mon 7 Dec 2026 to Sun 13 Dec.
    private fun week(vararg n: Int) = n.mapIndexed { i, l -> WeekDay("2026-12-%02d".format(7 + i), listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")[i], l) }

    @Test fun dayPercentCapsAt120() {
        assertEquals(50, dayPercent(2, 4)); assertEquals(120, dayPercent(9, 4)); assertEquals(0, dayPercent(3, 0))
    }

    @Test fun barFractionFillsWithTheFullestDay() {
        assertEquals(1f, barFraction(60, 60), 0f); assertEquals(0.5f, barFraction(30, 60), 0f); assertEquals(0.03f, barFraction(0, 60), 0f); assertEquals(0.03f, barFraction(0, 0), 0f)
    }

    @Test fun weekPercentUsesWorkingDaysSoFar() {
        val w = week(4, 2, 0, 6, 0, 0, 0)
        assertEquals(50, weekPercent(w, 4, "2026-12-09")) // Mon to Wed: 6 listed over 4 x 3
    }

    @Test fun workingDaysMirrorTheWeb() {
        assertEquals(true, workingDay("2026-12-05"))  // 1st Saturday
        assertEquals(false, workingDay("2026-12-12")) // 2nd Saturday
        assertEquals(true, workingDay("2026-12-19"))  // 3rd Saturday
        assertEquals(false, workingDay("2026-12-13")) // Sunday
    }

    @Test fun secondSaturdayIsNotCounted() {
        // Mon 7 to Sat 12 Dec (2nd Saturday): 5 working days, the Saturday's listings still count as listings.
        assertEquals(100, weekPercent(week(4, 4, 4, 4, 4, 0, 0), 4, "2026-12-12"))
        assertEquals(120, weekPercent(week(4, 4, 4, 4, 4, 4, 0), 4, "2026-12-12"))
    }

    @Test fun thirdSaturdayIsCounted() {
        val w = (0..6).map { WeekDay("2026-12-%02d".format(14 + it), listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")[it], if (it < 6) 4 else 0) }
        assertEquals(100, weekPercent(w, 4, "2026-12-19")) // 24 over 4 x 6
    }

    @Test fun busiestAndBell() {
        assertEquals("Thu", busiestDay(week(4, 2, 0, 6, 0, 0, 0))?.day)
        assertNull(busiestDay(week(0, 0, 0, 0, 0, 0, 0)))
        assertEquals(7, bellCount(3, 4)); assertEquals(0, bellCount(-1, 0))
    }

    @Test fun monotoneSlopesFlattenAtTurnsAndPlateaus() {
        val m = monotoneSlopes(listOf(0f, 1f, 1f, 0.2f, 0.9f))
        assertEquals(0f, m[1], 0f); assertEquals(0f, m[2], 0f); assertEquals(0f, m[3], 0f)
        // every Bezier handle stays inside its segment's range (no overshoot)
        val y = listOf(0.03f, 1f, 0.5f, 0.52f, 0f); val s = monotoneSlopes(y)
        for (k in 0 until y.size - 1) {
            val lo = minOf(y[k], y[k + 1]) - 1e-6f; val hi = maxOf(y[k], y[k + 1]) + 1e-6f
            assert(y[k] + s[k] / 3f in lo..hi && y[k + 1] - s[k + 1] / 3f in lo..hi)
        }
        assertEquals(0, monotoneSlopes(emptyList()).size)
    }
}
