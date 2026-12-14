package com.legumlex.client.feature.board

import androidx.compose.ui.geometry.Offset
import org.junit.Assert.assertEquals
import org.junit.Test

class TopNotchFlipTest {
    @Test fun flipKeepsPointsInsideTheBox() {
        val m = flipYMatrix(48f)
        assertEquals(48f, m.map(Offset(10f, 0f)).y, 0.001f)
        assertEquals(0f, m.map(Offset(10f, 48f)).y, 0.001f)
        assertEquals(10f, m.map(Offset(10f, 20f)).x, 0.001f)
        // the real notch path, flipped, stays within 0..w, 0..h
        val w = 300f; val h = 48f
        val pts = mutableListOf<Offset>()
        buildNotch(w, h, 12f, 32f, 12f, 4f, 4f, { x, y -> pts.add(Offset(x, y)) }, { x, y -> pts.add(Offset(x, y)) }) { l, t, r, b, _, _ -> pts.add(Offset(l, t)); pts.add(Offset(r, b)) }
        pts.map { m.map(it) }.forEach { assert(it.y in -0.01f..h + 0.01f) }
    }
}
