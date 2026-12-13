package com.legumlex.client.feature.board

import android.provider.Settings
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

// REQ-103: the walls' illustrations, a court clerk's desk drawn in ink line art. Each plays once on entry (lines draw, then the Legum seal
// lands), about 850 ms on one easing, never loops, and shows its final state at once when the phone's animations are off.

/** The one easing every wall uses. */
val WallEase = CubicBezierEasing(0.2f, 0f, 0f, 1f)

/** The one accent: the Legum yellow (the seal, the brass tokens). */
val SealYellow = Color(0xFFF5C518)
private val SealInk = Color(0xFF1D1D1B)

/** Which picture a wall carries. */
enum class WallArtKind { Litigation, Projects, Registry, Credits }

/** The art for a client wall's key (litigation | projects | registry); null for anything else. */
fun wallArtFor(key: String): WallArtKind? = when (key) {
    "litigation" -> WallArtKind.Litigation
    "projects" -> WallArtKind.Projects
    "registry" -> WallArtKind.Registry
    else -> null
}

/** True when the phone's animator duration scale is 0 (Remove Animations): then every wall shows its final state. */
@Composable
fun reducedMotion(): Boolean {
    val ctx = LocalContext.current
    return remember { runCatching { Settings.Global.getFloat(ctx.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f }.getOrDefault(false) }
}

/** Where [p] (0..1 overall) stands inside the window [from]..[to], clamped. */
/** How many of the tray's five tokens a meter level shows: 0 at 0 credits, 5 at the wall line. */
internal fun wallTokens(fill: Float): Int = kotlin.math.floor(fill.coerceIn(0f, 1f) * 5f + 0.5f).toInt()   // half up: 25 of 50 shows 3

internal fun phase(p: Float, from: Float, to: Float): Float = ((p - from) / (to - from)).coerceIn(0f, 1f)

/**
 * The picture, drawn on a 320 x 180 board scaled to fit. [ink] is the line colour (off-white on the dark walls, the theme's ink on light);
 * [fill] is the meter's level for [WallArtKind.Credits] (balance over the wall line, 0..1).
 */
@Composable
fun WallArt(kind: WallArtKind, ink: Color, modifier: Modifier = Modifier, height: Dp = 180.dp, fill: Float = 0f) {
    val reduced = reducedMotion()
    val anim = remember(kind) { Animatable(if (reduced) 1f else 0f) }
    LaunchedEffect(kind) { if (!reduced) anim.animateTo(1f, tween(850, easing = WallEase)) }
    // Credits: one token per fifth of the wall line held; new ones drop in (on entry, and when credits are loaded), none at 0
    val tokensTarget = wallTokens(fill)
    val tokens = remember(kind) { Animatable(if (reduced) tokensTarget.toFloat() else 0f) }
    LaunchedEffect(kind, tokensTarget) {
        if (reduced) tokens.snapTo(tokensTarget.toFloat())
        else tokens.animateTo(tokensTarget.toFloat(), tween(300 + 120 * kotlin.math.abs(tokensTarget - tokens.value.toInt()), easing = WallEase))
    }
    Canvas(modifier.fillMaxWidth().height(height)) {
        val k = minOf(size.width / 320f, size.height / 180f)
        translate((size.width - 320f * k) / 2f, (size.height - 180f * k) / 2f) {
            scale(k, k, pivot = Offset.Zero) {
                val p = anim.value
                when (kind) {
                    WallArtKind.Litigation -> litigation(p, ink)
                    WallArtKind.Projects -> projects(p, ink)
                    WallArtKind.Registry -> registry(p, ink)
                    WallArtKind.Credits -> credits(p, ink, fill, tokens.value)
                }
            }
        }
    }
}

private fun path(vararg pts: Float, close: Boolean = false) = Path().apply {
    moveTo(pts[0], pts[1])
    var i = 2
    while (i < pts.size) { lineTo(pts[i], pts[i + 1]); i += 2 }
    if (close) close()
}

/** Draws the first [t] (0..1) of [p]'s length: the pen moving along the line. */
private fun DrawScope.pen(p: Path, t: Float, color: Color, width: Float = 1.6f) {
    if (t <= 0f) return
    val out = if (t >= 1f) p else Path().also { d -> PathMeasure().apply { setPath(p, false); getSegment(0f, length * t, d, true) } }
    drawPath(out, color, style = Stroke(width, cap = StrokeCap.Round, join = StrokeJoin.Round))
}

/** The desk's edge every picture stands on. */
private fun DrawScope.desk(p: Float, ink: Color) = pen(path(20f, 156f, 300f, 156f), phase(p, 0f, 0.35f), ink.copy(alpha = 0.35f), 1.2f)

/** Text lines on a page, drawn left to right one after another. */
private fun DrawScope.lines(p: Float, ink: Color, x: Float, y0: Float, gap: Float, widths: List<Float>, from: Float, to: Float) {
    val step = (to - from) / widths.size
    widths.forEachIndexed { i, w -> pen(path(x, y0 + i * gap, x + w, y0 + i * gap), phase(p, from + i * step, from + (i + 1) * step), ink.copy(alpha = 0.45f), 1.4f) }
}

/**
 * The Legum seal: a yellow disc with a double ring, sixteen ticks and the scales, landing from above (larger, transparent) onto the
 * paper during [from]..[to]. Once landed it stays.
 */
private fun DrawScope.seal(p: Float, c: Offset, r: Float, from: Float, to: Float) {
    val t = phase(p, from, to)
    if (t <= 0f) return
    val s = 1.5f - 0.5f * t
    scale(s, s, pivot = c) {
        val a = t
        drawCircle(SealYellow.copy(alpha = a), r, c)
        drawCircle(SealInk.copy(alpha = 0.85f * a), r - 2.5f, c, style = Stroke(1.2f))
        drawCircle(SealInk.copy(alpha = 0.85f * a), r * 0.66f, c, style = Stroke(1f))
        for (i in 0 until 16) {
            val ang = Math.toRadians(i * 22.5).toFloat()
            val cs = kotlin.math.cos(ang); val sn = kotlin.math.sin(ang)
            drawLine(SealInk.copy(alpha = 0.6f * a), Offset(c.x + cs * r * 0.72f, c.y + sn * r * 0.72f), Offset(c.x + cs * r * 0.84f, c.y + sn * r * 0.84f), 1f, StrokeCap.Round)
        }
        // the scales: post, beam, two pans
        val u = r * 0.36f
        val st = Stroke(1.2f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        val ink = SealInk.copy(alpha = 0.9f * a)
        drawLine(ink, Offset(c.x, c.y - u), Offset(c.x, c.y + u), 1.2f, StrokeCap.Round)
        drawLine(ink, Offset(c.x - u * 0.5f, c.y + u), Offset(c.x + u * 0.5f, c.y + u), 1.2f, StrokeCap.Round)
        drawLine(ink, Offset(c.x - u, c.y - u * 0.6f), Offset(c.x + u, c.y - u * 0.6f), 1.2f, StrokeCap.Round)
        drawArc(ink, 0f, 180f, false, Offset(c.x - u * 1.35f, c.y - u * 0.4f), Size(u * 0.7f, u * 0.6f), style = st)
        drawArc(ink, 0f, 180f, false, Offset(c.x + u * 0.65f, c.y - u * 0.4f), Size(u * 0.7f, u * 0.6f), style = st)
    }
}

/** Litigation: a court dome beside a case file; the seal lands on the file. */
private fun DrawScope.litigation(p: Float, ink: Color) {
    desk(p, ink)
    val a = phase(p, 0.05f, 0.6f)
    // steps and plinth
    pen(path(36f, 156f, 36f, 148f, 156f, 148f, 156f, 156f), a, ink)
    pen(path(42f, 148f, 42f, 142f, 150f, 142f, 150f, 148f), a, ink)
    // columns
    listOf(54f, 74f, 96f, 118f, 138f).forEach { x -> pen(path(x, 142f, x, 104f), phase(p, 0.12f, 0.5f), ink, 1.4f) }
    // entablature, drum, dome, lantern
    pen(path(44f, 104f, 148f, 104f, 148f, 96f, 44f, 96f, close = true), phase(p, 0.2f, 0.55f), ink)
    pen(path(66f, 96f, 66f, 84f, 126f, 84f, 126f, 96f), phase(p, 0.25f, 0.6f), ink)
    pen(Path().apply { moveTo(68f, 84f); cubicTo(68f, 52f, 124f, 52f, 124f, 84f) }, phase(p, 0.3f, 0.65f), ink)
    pen(path(96f, 60f, 96f, 46f), phase(p, 0.45f, 0.65f), ink)
    pen(path(91f, 50f, 101f, 50f), phase(p, 0.5f, 0.66f), ink, 1.2f)
    // the case file, its tab, and its lines
    pen(path(184f, 156f, 184f, 100f, 206f, 100f, 212f, 92f, 242f, 92f, 248f, 100f, 284f, 100f, 284f, 156f), phase(p, 0.1f, 0.55f), ink)
    pen(path(190f, 156f, 190f, 108f, 278f, 108f, 278f, 156f), phase(p, 0.2f, 0.6f), ink.copy(alpha = 0.6f), 1.2f)
    lines(p, ink, 200f, 122f, 10f, listOf(62f, 54f, 36f), 0.45f, 0.68f)
    seal(p, Offset(258f, 140f), 15f, 0.66f, 0.92f)
}

/** Projects: a file whose stage tabs tick over one by one; the seal lands on the file. */
private fun DrawScope.projects(p: Float, ink: Color) {
    desk(p, ink)
    pen(path(96f, 156f, 96f, 86f, 236f, 86f, 236f, 156f), phase(p, 0.05f, 0.45f), ink)
    lines(p, ink, 110f, 106f, 12f, listOf(92f, 80f, 64f, 40f), 0.25f, 0.5f)
    val xs = listOf(100f, 134f, 168f, 202f)
    xs.forEachIndexed { i, x ->
        val tab = Rect(x, 70f, x + 30f, 86f)
        pen(path(tab.left, tab.bottom, tab.left, tab.top, tab.right, tab.top, tab.right, tab.bottom), phase(p, 0.1f + i * 0.05f, 0.4f + i * 0.05f), ink, 1.4f)
        // each stage ticks in turn
        val t = phase(p, 0.42f + i * 0.07f, 0.52f + i * 0.07f)
        if (t > 0f) {
            drawRect(ink.copy(alpha = 0.14f * t), Offset(tab.left, tab.top), tab.size)
            pen(path(x + 9f, 78f, x + 13.5f, 82f, x + 21f, 74f), t, ink, 1.6f)
        }
    }
    seal(p, Offset(216f, 138f), 14f, 0.7f, 0.94f)
}

/** Registry: an agreement sheet, signed, receiving a round seal stamp. */
private fun DrawScope.registry(p: Float, ink: Color) {
    desk(p, ink)
    pen(path(108f, 156f, 108f, 34f, 196f, 34f, 212f, 50f, 212f, 156f), phase(p, 0.05f, 0.45f), ink)
    pen(path(196f, 34f, 196f, 50f, 212f, 50f), phase(p, 0.3f, 0.45f), ink, 1.2f)
    lines(p, ink, 120f, 58f, 10f, listOf(60f, 76f, 72f, 76f, 50f, 70f), 0.2f, 0.5f)
    // the signature
    pen(Path().apply { moveTo(120f, 136f); cubicTo(128f, 124f, 132f, 146f, 140f, 134f); cubicTo(146f, 126f, 150f, 142f, 160f, 132f) }, phase(p, 0.48f, 0.62f), ink, 1.4f)
    pen(path(118f, 144f, 166f, 144f), phase(p, 0.45f, 0.55f), ink.copy(alpha = 0.35f), 1f)
    seal(p, Offset(190f, 132f), 20f, 0.62f, 0.9f)
}

/** Counsel credits: brass tokens drop into a tray beside a meter that fills to the balance; the seal marks the line the workspace opens at. */
private fun DrawScope.credits(p: Float, ink: Color, fill: Float, tokens: Float) {
    desk(p, ink)
    // the tray
    pen(path(70f, 132f, 78f, 152f, 194f, 152f, 202f, 132f), phase(p, 0.0f, 0.3f), ink)
    // tokens: as many as the balance holds ([tokens] animates up to it), each dropping in turn and settling in a row
    val xs = listOf(88f, 110f, 132f, 154f, 176f)
    xs.forEachIndexed { i, x ->
        val t = (tokens - i).coerceIn(0f, 1f)
        if (t > 0f) {
            val y = -20f + (142f - -20f) * t
            val r = Rect(x - 10f, y - 4f, x + 10f, y + 4f)
            drawOval(SealYellow, r.topLeft, r.size)
            drawOval(SealInk.copy(alpha = 0.7f), r.topLeft, r.size, style = Stroke(1f))
        }
    }
    // the meter
    val m = Rect(236f, 52f, 252f, 152f)
    pen(path(m.left, m.bottom, m.left, m.top, m.right, m.top, m.right, m.bottom, close = true), phase(p, 0.05f, 0.4f), ink, 1.4f)
    for (i in 1..4) pen(path(m.right, m.top + i * 20f, m.right + 5f, m.top + i * 20f), phase(p, 0.3f, 0.5f), ink.copy(alpha = 0.45f), 1f)
    val lvl = fill.coerceIn(0f, 1f) * phase(p, 0.4f, 0.9f)
    if (lvl > 0f) drawRect(ink.copy(alpha = 0.3f), Offset(m.left + 2f, m.bottom - 2f - (m.height - 4f) * lvl), Size(m.width - 4f, (m.height - 4f) * lvl))
    seal(p, Offset(244f, 40f), 11f, 0.7f, 0.94f)
}
