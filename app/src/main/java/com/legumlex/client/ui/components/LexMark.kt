package com.legumlex.client.ui.components

import androidx.compose.animation.core.InfiniteRepeatableSpec
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.State
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.legumlex.client.feature.auth.DeskYellow
import com.legumlex.client.feature.auth.OrbInk
import com.legumlex.client.feature.board.rememberReducedMotion

/*
 * Lex Intelligence's logo, one for every place it shows: the yellow disc with ">" and a blinking cursor (the sign-in orb's look), the "AI" badge
 * where there is room. The blink is one rhythm (1.06 s: on, then off); a list can share one clock through [LocalLexBlink] so its rows do not each run one.
 */

/** The cursor's blink: on for the first half, off for the second. */
internal fun lexBlinkSpec(): InfiniteRepeatableSpec<Float> =
    infiniteRepeatable(keyframes { durationMillis = 1060; 1f at 0; 1f at 529; 0f at 530; 0f at 1059 })

/** A clock shared by the marks below it; null means each mark runs its own. */
internal val LocalLexBlink = compositionLocalOf<State<Float>?> { null }

/** One blink clock (steady at 1 with reduced motion). Only runs while the composable that holds it is on screen. */
@Composable
internal fun rememberLexBlink(): State<Float> {
    if (rememberReducedMotion()) return remember { mutableFloatStateOf(1f) }
    return rememberInfiniteTransition(label = "lex-blink").animateFloat(1f, 0f, lexBlinkSpec(), label = "lex-blink-a")
}

/** Provides one blink clock to every [LexMark] inside [content]. */
@Composable
internal fun SharedLexBlink(content: @Composable () -> Unit) = CompositionLocalProvider(LocalLexBlink provides rememberLexBlink(), content = content)

/** The disc itself (round on sign-in; the mark elsewhere is a rounded square): yellow, ">" and the cursor, whose alpha is read from [blink] only when drawing. */
@Composable
fun LexDisc(size: Dp, modifier: Modifier = Modifier, shape: androidx.compose.ui.graphics.Shape = CircleShape, blink: () -> Float) {
    Box(modifier.size(size).clip(shape).background(DeskYellow), contentAlignment = Alignment.Center) {
        Row(verticalAlignment = Alignment.Bottom) {
            Text(">", style = TextStyle(fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, fontSize = (size.value * 0.367f).sp, color = Color.Black))
            Spacer(Modifier.width(2.dp))
            Box(Modifier.padding(bottom = size * 0.1f).size(width = size * 0.2f, height = size * 0.067f).graphicsLayer { alpha = blink() }.background(Color.Black))
        }
    }
}

/** The mark at [size]: a rounded square (22% radius) of the disc's look, with the "AI" badge when it is large enough not to crowd it. */
@Composable
fun LexMark(size: Dp, modifier: Modifier = Modifier, badge: Boolean = size >= 36.dp) {
    val clock = LocalLexBlink.current ?: rememberLexBlink()
    Box(modifier) {
        LexDisc(size, shape = RoundedCornerShape(size * 0.22f), blink = { clock.value })
        if (badge) Box(
            Modifier.align(Alignment.TopEnd).offset(x = size * 0.13f, y = -size * 0.07f).clip(RoundedCornerShape(6.dp)).background(Color(0xFF151513)).padding(horizontal = size * 0.1f),
        ) { Text("AI", color = Color.White, fontSize = (size.value * 0.2f).sp, fontWeight = FontWeight.Bold, letterSpacing = 0.4.sp) }
    }
}

/** The green online dot: steady, with a ring that grows from it and fades, every 2 s; no ring with reduced motion. */
@Composable
fun LiveDot(color: Color, modifier: Modifier = Modifier, size: Dp = 7.dp) {
    val ring = if (rememberReducedMotion()) null else rememberInfiniteTransition(label = "live-dot").animateFloat(0f, 1f, infiniteRepeatable(tween(2000, easing = LinearEasing)), label = "live-ring")
    Box(modifier.size(size).drawBehind {
        val p = ring?.value ?: return@drawBehind
        drawCircle(color.copy(alpha = 0.45f * (1f - p)), radius = this.size.minDimension / 2f * (1f + 2.2f * p))
    }.clip(CircleShape).background(color))
}
