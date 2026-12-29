package com.legumlex.client.ui

import com.legumlex.client.ui.components.easedDipControls
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** REQ-013 013.11: the dip curve of the Counsel bar. */
class EasedDipTest {
    private val eps = 0.001f

    @Test fun theBarsDipIsReproducedExactly() {
        // The bar's own curve (CounselBarShape): hw 62 dp, depth 34 dp, centred at cx.
        val cx = 200f; val hw = 62f; val d = 34f
        // Going in: cubicTo(cx - hw * 0.55, 0, cx - hw * 0.62, d, cx, d), starting at (cx - hw, 0).
        assertArrayEquals(floatArrayOf(cx - hw * 0.55f, 0f, cx - hw * 0.62f, d, cx, d), easedDipControls(cx - hw, 0f, hw, d, out = false), eps)
        // Coming out: cubicTo(cx + hw * 0.62, d, cx + hw * 0.55, 0, cx + hw, 0), starting at (cx, d).
        assertArrayEquals(floatArrayOf(cx + hw * 0.62f, d, cx + hw * 0.55f, 0f, cx + hw, 0f), easedDipControls(cx, d, hw, -d, out = true), eps)
    }

    @Test fun theCardsDipRunsTheOtherWayWithTheSameCurve() {
        // Leftward along the card's bottom edge (negative width), up into the card (negative depth).
        val c = easedDipControls(300f, 100f, -44f, -34f, out = false)
        assertArrayEquals(floatArrayOf(300f - 44 * 0.45f, 100f, 300f - 44 * 0.38f, 66f, 256f, 66f), c, eps)
        // The curve leaves and arrives level: the first control is on the edge's line, the second on the floor's.
        assertEquals(100f, c[1], eps); assertEquals(c[5], c[3], eps)
    }
}
