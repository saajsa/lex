package com.legumlex.client.ui.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import com.legumlex.client.ui.theme.DarkLexColors
import com.legumlex.client.ui.theme.LightLexColors
import org.junit.Assert.assertTrue
import org.junit.Test

/** The card's words hold 4.5:1 under the grain, at its worst: a speck bringing text and ground towards each other. */
class CardContrastTest {
    // grain(): specks of 0x26 black and 0x22 white, drawn at 0.55 over text and ground alike.
    private val dark = Color.Black.copy(alpha = 0x26 / 255f * 0.55f)
    private val light = Color.White.copy(alpha = 0x22 / 255f * 0.55f)
    private fun ratio(a: Color, b: Color): Float {
        val (hi, lo) = listOf(a.luminance(), b.luminance()).sortedDescending()
        return (hi + 0.05f) / (lo + 0.05f)
    }

    @Test fun light_and_dark() {
        for (c in listOf(LightLexColors, DarkLexColors)) for (ink in listOf(c.foreground, smallInk(c))) {
            val text = (if (c.isDark) dark else light).compositeOver(ink)
            val ground = (if (c.isDark) light else dark).compositeOver(c.card)
            assertTrue("${ratio(text, ground)} for $ink on ${c.card}", ratio(text, ground) >= 4.5f)
        }
    }
}
