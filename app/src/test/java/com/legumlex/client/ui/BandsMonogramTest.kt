package com.legumlex.client.ui

import org.junit.Assert.assertEquals
import org.junit.Test
import com.legumlex.client.ui.brand.Bands
import com.legumlex.client.ui.brand.ribbonBuffer

/** REQ-156: at progress 1 the folded bands are exactly the launcher mark. */
class BandsMonogramTest {
    @Test
    fun finishedGeometryIsTheLauncherMark() {
        val buf = ribbonBuffer()
        // Each L: upright left, top, right, foot line; then the foot's top and far end.
        val want = listOf(
            floatArrayOf(36.13f, 33.35f, 43.71f, 62.87f, 56.37f, 53.05f),
            floatArrayOf(61.18f, 33.35f, 71.87f, 74.65f, 65.58f, 48.31f),
        )
        Bands.zip(want).forEach { (band, w) ->
            val at = band.at(1f)
            val n = band.ribbon(at.tail, at.head, 0, buf)
            val xs = (0 until n).map { buf[2 * it] }
            val ys = (0 until n).map { buf[2 * it + 1] }
            assertEquals(w[0], xs.min(), .01f)
            assertEquals(w[1], ys.min(), .01f)
            assertEquals(w[2], xs.max(), .01f)
            assertEquals(w[3], ys.max(), .01f)
            assertEquals(w[4], band.fy, .01f)
            assertEquals(w[5], at.footX, .01f)
        }
    }
}
