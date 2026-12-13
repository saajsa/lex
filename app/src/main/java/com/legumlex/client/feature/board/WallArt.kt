package com.legumlex.client.feature.board

import android.provider.Settings
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// REQ-103 Amendment 4, direction C (cut paper and shadow): the walls' scenes, ported from the owner's chosen SVGs (scratchpad
// illustration-c, README there). Paper layers in each workspace's own tones (Litigation oxblood, Projects teal, Registry ochre, Credits
// brass), two neutral drop shadows (near, far) drawn as stacked translucent offset copies (no blur, no bitmaps), and the Legum seal, the one
// yellow, landing last. Every layer settles once (rise, drop, slide, pop, grow, draw) on one easing in about 900 ms; with the phone's
// animations off the final state shows at once. The scenes are the same in light and dark; only the muted label changes.
// shortcut: the SVGs' paper grain (fractal noise, 7 %) is left out, as the README allows; add it only if the phone renders it smoothly.

/** The one easing every wall uses (the SVGs' cubic-bezier(.2,.7,.2,1)). */
val WallEase = CubicBezierEasing(0.2f, 0.7f, 0.2f, 1f)

/** The one accent shared by every scene: the Legum seal's yellow. */
val SealYellow = Color(0xFFF5C518)
private val SealInk = Color(0xFF15130F)

/** Which scene a wall carries. */
enum class WallArtKind { Litigation, Projects, Registry, Credits }

/** The first-run scenes (for the first-run screen still to come). */
enum class FirstRunArtKind { Matters, Counsel, Ask }

/** The scene for a client wall's key (litigation | projects | registry); null for anything else. */
fun wallArtFor(key: String): WallArtKind? = when (key) {
    "litigation" -> WallArtKind.Litigation
    "projects" -> WallArtKind.Projects
    "registry" -> WallArtKind.Registry
    else -> null
}

/** True when the phone's animator duration scale is 0 (Remove Animations): then every scene shows its final state. */
@Composable
fun reducedMotion(): Boolean {
    val ctx = LocalContext.current
    return remember { runCatching { Settings.Global.getFloat(ctx.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f }.getOrDefault(false) }
}

/** Where [p] (0..1 overall) stands inside the window [from]..[to], clamped. */
internal fun phase(p: Float, from: Float, to: Float): Float = ((p - from) / (to - from)).coerceIn(0f, 1f)

/** Tokens in the tray: min(5, ceil(5 x balance / line)), so none at 0 and all five at the line (the README's rule). */
internal fun wallTokens(balance: Int, below: Int): Int =
    if (balance <= 0) 0 else if (below <= 0) 5 else minOf(5, kotlin.math.ceil(5.0 * balance / below).toInt())

/** The meter's level: full at twice the line, so the line sits at the middle. */
internal fun meterFill(balance: Int, below: Int): Float = if (below <= 0) 1f else (balance.toFloat() / (2f * below)).coerceIn(0f, 1f)

private const val SCENE_MS = 900f

/** One scene's clock: 0..900 ms, once; at the end at once when animations are off. */
@Composable
private fun sceneClock(key: Any): Float {
    val reduced = reducedMotion()
    val ms = remember(key) { Animatable(if (reduced) SCENE_MS else 0f) }
    LaunchedEffect(key) { if (!reduced) ms.animateTo(SCENE_MS, tween(SCENE_MS.toInt(), easing = LinearEasing)) }
    return ms.value
}

/** A [w] x [h] board scaled to fit the canvas, centred. */
@Composable
private fun Board(w: Float, h: Float, height: Dp, modifier: Modifier, draw: DrawScope.(TextMeasurer) -> Unit) {
    val tm = rememberTextMeasurer()
    Canvas(modifier.fillMaxWidth().height(height)) {
        val k = minOf(size.width / w, size.height / h)
        translate((size.width - w * k) / 2f, (size.height - h * k) / 2f) { scale(k, k, pivot = Offset.Zero) { draw(tm) } }
    }
}

/**
 * The wall's scene. [dark] picks the muted label for a dark backdrop. For [WallArtKind.Credits], [balance] and [below] (the wall line) set the
 * tokens and the meter; a later rise in [balance] drops the new tokens in and raises the meter.
 */
@Composable
fun WallArt(kind: WallArtKind, dark: Boolean, modifier: Modifier = Modifier, height: Dp = 180.dp, balance: Int = 0, below: Int = 50) {
    val ms = sceneClock(kind)
    val reduced = reducedMotion()
    // tokens: their own clock, so new ones drop when credits are loaded (token i drops during i*80 .. i*80+340 ms)
    val n = wallTokens(balance, below)
    val tokMs = remember(kind) { Animatable(if (reduced) tokenEnd(n) else 0f) }
    LaunchedEffect(kind, n) { if (reduced) tokMs.snapTo(tokenEnd(n)) else tokMs.animateTo(tokenEnd(n), tween(maxOf(1, (tokenEnd(n) - tokMs.value).toInt().coerceAtLeast(0)), easing = LinearEasing)) }
    val fill by animateFloatAsState(meterFill(balance, below), tween(if (reduced) 0 else 600, easing = WallEase), label = "meter")
    val label = if (dark) Color(0xFFA39F96) else Color(0xFF6B6862)
    Board(320f, 220f, height, modifier) { tm ->
        when (kind) {
            WallArtKind.Litigation -> litigation(ms, tm)
            WallArtKind.Projects -> projects(ms, tm)
            WallArtKind.Registry -> registry(ms, tm)
            WallArtKind.Credits -> credits(ms, tm, n, tokMs.value, fill, balance > below, creditsText(below), label)
        }
    }
}

private fun tokenEnd(n: Int): Float = if (n <= 0) 0f else 340f + 80f * (n - 1)

/** A first-run scene (Matters, Counsel, Ask), played once. */
@Composable
fun FirstRunArt(kind: FirstRunArtKind, modifier: Modifier = Modifier, height: Dp = 150.dp) {
    val ms = sceneClock(kind)
    Board(200f, 150f, height, modifier) {
        when (kind) {
            FirstRunArtKind.Matters -> firstMatters(ms)
            FirstRunArtKind.Counsel -> firstCounsel(ms)
            FirstRunArtKind.Ask -> firstAsk(ms)
        }
    }
}

// ---- the layer kit ------------------------------------------------------------------------------------------------------------------

private enum class Fx(val dur: Float) { Rise(420f), Drop(340f), Slide(420f), Pop(260f), Grow(420f) }
private enum class Sh { None, Near, Far }

private fun eased(ms: Float, delay: Float, dur: Float) = WallEase.transform(((ms - delay) / dur).coerceIn(0f, 1f))

private fun hex(v: Long) = Color(v)

// The SVGs' two drop shadows (near: dy 2 blur 2 at 22 %; far: dy 5 blur 5 at 26 %) as stacked offset copies whose alphas add up to about that.
private val NEAR = listOf(1f to 0.08f, 2f to 0.08f, 3f to 0.06f)
private val FAR = listOf(2f to 0.06f, 4f to 0.07f, 6f to 0.07f, 8f to 0.05f)

/**
 * One paper layer: [silhouette] is its outline in a given colour (the shadow is drawn from it), [paint] draws the layer at alpha a.
 * [pivot] is where Pop scales from, and Grow's bottom.
 */
private fun DrawScope.layer(
    ms: Float, fx: Fx, delay: Float, sh: Sh, pivot: Offset = Offset.Zero,
    silhouette: (DrawScope.(Color) -> Unit)? = null, paint: DrawScope.(Float) -> Unit,
) {
    val e = eased(ms, delay, fx.dur)
    if (fx != Fx.Grow && e <= 0f) return
    val a = if (fx == Fx.Grow) 1f else e
    val body: DrawScope.() -> Unit = {
        if (silhouette != null && sh != Sh.None) (if (sh == Sh.Near) NEAR else FAR).forEach { (dy, al) -> translate(0f, dy) { silhouette(Color.Black.copy(alpha = al * a)) } }
        paint(a)
    }
    when (fx) {
        Fx.Rise -> translate(0f, 10f * (1 - e), body)
        Fx.Drop -> translate(0f, -40f * (1 - e), body)
        Fx.Slide -> translate(-16f * (1 - e), 0f, body)
        Fx.Pop -> scale(1.7f - 0.7f * e, pivot = pivot, block = body)
        Fx.Grow -> if (e > 0f) scale(1f, e, pivot = pivot, block = body)
    }
}

private fun DrawScope.box(x: Float, y: Float, w: Float, h: Float, r: Float, c: Color) =
    drawRoundRect(c, Offset(x, y), Size(w, h), CornerRadius(r, r))

private fun poly(vararg p: Float, close: Boolean = true) = Path().apply {
    moveTo(p[0], p[1]); var i = 2
    while (i < p.size) { lineTo(p[i], p[i + 1]); i += 2 }
    if (close) close()
}

/** Scene text: [u] board units, [cx] the centre when [centre], else the left edge; [base] the baseline. */
private fun DrawScope.label(tm: TextMeasurer, s: String, x: Float, base: Float, u: Float, w: FontWeight, c: Color, centre: Boolean) {
    val r = tm.measure(s, TextStyle(fontSize = (u / density / fontScale).sp, fontWeight = w, color = c))
    val left = if (centre) x - r.size.width / 2f else x
    drawText(r, topLeft = Offset(left, base - r.firstBaseline))
}

/** The Legum seal at [c], radius [r]: disc, ring, 36 ticks and the mark; it pops in last (640 ms). */
private fun DrawScope.seal(ms: Float, c: Offset, r: Float, delay: Float = 640f) = layer(ms, Fx.Pop, delay, Sh.None, pivot = c) { a ->
    drawCircle(SealYellow.copy(alpha = a), r, c)
    drawCircle(SealInk.copy(alpha = a), r - 3f, c, style = Stroke(1.4f))
    for (i in 0 until 36) {
        val t = Math.toRadians(i * 10.0); val cs = kotlin.math.cos(t).toFloat(); val sn = kotlin.math.sin(t).toFloat()
        drawLine(SealInk.copy(alpha = a), Offset(c.x + cs * r * 0.6375f, c.y + sn * r * 0.6375f), Offset(c.x + cs * r * 0.7625f, c.y + sn * r * 0.7625f), 1f)
    }
    val k = r / 24f
    listOf(floatArrayOf(-9f, -10f, 5f, 17f), floatArrayOf(-9f, 3f, 10f, 4f), floatArrayOf(4f, -7f, 5f, 17f), floatArrayOf(-1f, 6f, 10f, 4f)).forEach { (x, y, w, h) ->
        drawRect(SealInk.copy(alpha = a), Offset(c.x + x * k, c.y + y * k), Size(w * k, h * k))
    }
}

// ---- the walls ----------------------------------------------------------------------------------------------------------------------

/** Litigation: a court beside a case file, a hearing date dropping in; the seal on the file. */
private fun DrawScope.litigation(ms: Float, tm: TextMeasurer) {
    val paper = hex(0xFFE9DCCB); val card = hex(0xFFC9B59A); val ox = hex(0xFF7A2430); val deep = hex(0xFF3B1219)
    val ground = Path().apply { moveTo(24f, 186f); cubicTo(80f, 170f, 140f, 178f, 196f, 172f); cubicTo(252f, 166f, 282f, 168f, 296f, 174f); lineTo(296f, 200f); lineTo(24f, 200f); close() }
    layer(ms, Fx.Rise, 0f, Sh.Near, silhouette = { drawPath(ground, it) }) { a -> drawPath(ground, card.copy(alpha = a)) }
    val court: DrawScope.(Color) -> Unit = { c -> drawRect(c, Offset(40f, 140f), Size(130f, 36f)); drawRect(c, Offset(50f, 100f), Size(110f, 40f)) }
    layer(ms, Fx.Rise, 80f, Sh.Far, silhouette = court) { a ->
        court(paper.copy(alpha = a))
        listOf(60f, 82f, 104f, 126f, 148f).forEach { drawRect(card.copy(alpha = a), Offset(it, 104f), Size(6f, 36f)) }
    }
    val ped = poly(40f, 100f, 105f, 78f, 170f, 100f)
    layer(ms, Fx.Rise, 160f, Sh.Near, silhouette = { drawPath(ped, it) }) { a -> drawPath(ped, ox.copy(alpha = a)) }
    val dome: DrawScope.(Color) -> Unit = { c -> drawArc(c, 180f, 180f, true, Offset(74f, 49f), Size(62f, 62f)) }
    layer(ms, Fx.Rise, 220f, Sh.Far, silhouette = dome) { a -> dome(ox.copy(alpha = a)) }
    layer(ms, Fx.Rise, 260f, Sh.Near, silhouette = { box(186f, 92f, 96f, 84f, 3f, it) }) { a -> box(186f, 92f, 96f, 84f, 3f, deep.copy(alpha = a)) }
    layer(ms, Fx.Rise, 320f, Sh.Far, silhouette = { box(192f, 86f, 96f, 84f, 3f, it) }) { a ->
        box(192f, 86f, 96f, 84f, 3f, paper.copy(alpha = a))
        drawRect(card.copy(alpha = a), Offset(204f, 102f), Size(56f, 5f)); drawRect(card.copy(alpha = a), Offset(204f, 114f), Size(70f, 5f))
    }
    layer(ms, Fx.Drop, 400f, Sh.Far, silhouette = { box(246f, 30f, 54f, 50f, 3f, it) }) { a ->
        box(246f, 30f, 54f, 50f, 3f, paper.copy(alpha = a)); box(246f, 30f, 54f, 14f, 3f, ox.copy(alpha = a))
        label(tm, "14", 273f, 71f, 20f, FontWeight.Medium, deep.copy(alpha = a), centre = true)
    }
    seal(ms, Offset(256f, 146f), 16f)
}

/** Projects: a file marked TM, its stage tabs sliding out one by one (three done, the fourth to come); the seal on the file. */
private fun DrawScope.projects(ms: Float, tm: TextMeasurer) {
    val paper = hex(0xFFDCE6E2); val mid = hex(0xFF9DBDB5); val teal = hex(0xFF1F6E6A); val deep = hex(0xFF0F3D3B)
    layer(ms, Fx.Rise, 0f, Sh.Near, silhouette = { box(30f, 40f, 200f, 150f, 6f, it) }) { a -> box(30f, 40f, 200f, 150f, 6f, deep.copy(alpha = a)) }
    layer(ms, Fx.Rise, 100f, Sh.Far, silhouette = { box(40f, 52f, 180f, 128f, 4f, it) }) { a ->
        box(40f, 52f, 180f, 128f, 4f, paper.copy(alpha = a))
        label(tm, "TM", 58f, 96f, 28f, FontWeight.SemiBold, teal.copy(alpha = a), centre = false)
        drawRect(mid.copy(alpha = a), Offset(58f, 110f), Size(120f, 6f)); drawRect(mid.copy(alpha = a), Offset(58f, 124f), Size(90f, 6f))
    }
    listOf(Triple(232f, 52f, 240f), Triple(228f, 86f, 360f), Triple(224f, 120f, 480f), Triple(220f, 154f, 600f)).forEachIndexed { i, (x, y, d) ->
        val c = if (i < 3) teal else mid
        layer(ms, Fx.Slide, d, if (i < 3) Sh.Far else Sh.Near, silhouette = { box(x, y, 64f, 28f, 4f, it) }) { a -> box(x, y, 64f, 28f, 4f, c.copy(alpha = a)) }
    }
    seal(ms, Offset(190f, 156f), 16f)
}

/** Registry: an agreement over a second sheet, signed, a 30-day deadline card dropping in; the seal stamped on it. */
private fun DrawScope.registry(ms: Float, tm: TextMeasurer) {
    val paper = hex(0xFFF1E6CF); val mid = hex(0xFFD9C49B); val ochre = hex(0xFFC08A2B); val deep = hex(0xFF5C3F12)
    val back: DrawScope.(Color) -> Unit = { c -> rotate(4f, pivot = Offset(165f, 110f)) { box(96f, 30f, 138f, 160f, 3f, c) } }
    layer(ms, Fx.Rise, 0f, Sh.Near, silhouette = back) { a -> back(mid.copy(alpha = a)) }
    val sheet = poly(86f, 24f, 210f, 24f, 230f, 44f, 230f, 188f, 86f, 188f)
    layer(ms, Fx.Rise, 100f, Sh.Far, silhouette = { drawPath(sheet, it) }) { a ->
        drawPath(sheet, paper.copy(alpha = a))
        drawPath(poly(210f, 24f, 210f, 44f, 230f, 44f), mid.copy(alpha = a))
        listOf(56f to 100f, 70f to 110f, 84f to 90f, 98f to 108f, 112f to 80f).forEach { (y, w) -> drawRect(mid.copy(alpha = a), Offset(104f, y), Size(w, 5f)) }
        drawRect(deep.copy(alpha = a), Offset(104f, 166f), Size(50f, 2f))
    }
    // the signature, drawn by the pen (520 ms from 300 ms)
    val t = eased(ms, 300f, 520f)
    if (t > 0f) {
        val sig = Path().apply { moveTo(106f, 158f); cubicTo(112f, 142f, 118f, 162f, 124f, 150f); cubicTo(130f, 138f, 136f, 158f, 146f, 150f) }
        val out = if (t >= 1f) sig else Path().also { d -> PathMeasure().apply { setPath(sig, false); getSegment(0f, length * t, d, true) } }
        drawPath(out, deep, style = Stroke(2.4f, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
    layer(ms, Fx.Drop, 420f, Sh.Far, silhouette = { box(248f, 70f, 56f, 64f, 4f, it) }) { a ->
        box(248f, 70f, 56f, 64f, 4f, ochre.copy(alpha = a)); box(248f, 70f, 56f, 16f, 4f, deep.copy(alpha = a))
        label(tm, "30 days", 276f, 116f, 12f, FontWeight.Medium, paper.copy(alpha = a), centre = true)
    }
    seal(ms, Offset(196f, 140f), 20f)
}

/**
 * Counsel credits: [n] brass tokens dropped into the tray ([tokMs] their own clock), the meter filled to [fill] with the line dashed at its
 * middle and [lineLabel] beside it, a stack beside the tray once the balance is [above] the line; the seal on the tray.
 */
private fun DrawScope.credits(ms: Float, tm: TextMeasurer, n: Int, tokMs: Float, fill: Float, above: Boolean, lineLabel: String, muted: Color) {
    val paper = hex(0xFFEDE3CF); val brass = hex(0xFFC9A866); val bronze = hex(0xFF8E6A22); val deep = hex(0xFF3A2B10)
    listOf(110f to 132f, 142f to 132f, 174f to 132f, 126f to 112f, 158f to 112f).take(n).forEachIndexed { i, (x, y) ->
        layer(tokMs, Fx.Drop, i * 80f, Sh.Far, silhouette = { drawCircle(it, 15f, Offset(x, y)) }) { a ->
            drawCircle(brass.copy(alpha = a), 15f, Offset(x, y)); drawCircle(bronze.copy(alpha = a), 9f, Offset(x, y))
        }
    }
    val outer = poly(84f, 140f, 216f, 140f, 204f, 182f, 96f, 182f)
    layer(ms, Fx.Rise, 0f, Sh.Far, silhouette = { drawPath(outer, it) }) { a -> drawPath(outer, deep.copy(alpha = a)) }
    val inner = poly(90f, 146f, 210f, 146f, 200f, 176f, 100f, 176f)
    layer(ms, Fx.Rise, 60f, Sh.Near, silhouette = { drawPath(inner, it) }) { a -> drawPath(inner, bronze.copy(alpha = a)) }
    if (above) {
        val stack: DrawScope.(Color) -> Unit = { c -> listOf(148f, 136f, 124f).forEach { y -> box(30f, y, 44f, 12f, 6f, c) } }
        layer(ms, Fx.Drop, 420f, Sh.Far, silhouette = stack) { a -> stack(brass.copy(alpha = a)) }
    }
    layer(ms, Fx.Rise, 100f, Sh.Far, silhouette = { box(246f, 36f, 30f, 148f, 8f, it) }) { a -> box(246f, 36f, 30f, 148f, 8f, paper.copy(alpha = a)) }
    val h = 136f * fill
    if (h > 0f) layer(ms, Fx.Grow, 200f, Sh.None, pivot = Offset(261f, 178f)) { box(252f, 178f - h, 18f, h, 4f, bronze) }
    drawPath(poly(240f, 110f, 282f, 110f, close = false), deep, style = Stroke(2f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(4f, 3f))))
    label(tm, lineLabel, 288f, 114f, 10f, FontWeight.Normal, muted, centre = false)
    seal(ms, Offset(150f, 162f), 11f)
}

// ---- first run ----------------------------------------------------------------------------------------------------------------------

/** Your matters: two cards, a tick popping onto the front one. */
private fun DrawScope.firstMatters(ms: Float) {
    val paper = hex(0xFFE9DCCB); val card = hex(0xFFC9B59A); val ox = hex(0xFF7A2430)
    layer(ms, Fx.Rise, 0f, Sh.Near, silhouette = { box(36f, 56f, 100f, 70f, 4f, it) }) { a -> box(36f, 56f, 100f, 70f, 4f, card.copy(alpha = a)) }
    layer(ms, Fx.Rise, 100f, Sh.Far, silhouette = { box(46f, 46f, 100f, 70f, 4f, it) }) { a -> box(46f, 46f, 100f, 70f, 4f, paper.copy(alpha = a)) }
    val tick = poly(70f, 82f, 80f, 92f, 104f, 66f, close = false)
    val st = Stroke(8f, cap = StrokeCap.Round, join = StrokeJoin.Round)
    layer(ms, Fx.Pop, 300f, Sh.Near, pivot = Offset(87f, 79f), silhouette = { drawPath(tick, it, style = st) }) { a -> drawPath(tick, ox.copy(alpha = a), style = st) }
    seal(ms, Offset(150f, 110f), 12f)
}

/** Counsel's day: a board on the desk, four day squares popping in, the second marked. */
private fun DrawScope.firstCounsel(ms: Float) {
    val paper = hex(0xFFDCE6E2); val mid = hex(0xFF9DBDB5); val teal = hex(0xFF1F6E6A)
    layer(ms, Fx.Rise, 0f, Sh.Far, silhouette = { box(24f, 100f, 152f, 16f, 3f, it) }) { a -> box(24f, 100f, 152f, 16f, 3f, teal.copy(alpha = a)) }
    layer(ms, Fx.Rise, 100f, Sh.Far, silhouette = { box(48f, 34f, 96f, 62f, 4f, it) }) { a -> box(48f, 34f, 96f, 62f, 4f, paper.copy(alpha = a)) }
    listOf(58f, 78f, 98f, 118f).forEachIndexed { i, x ->
        val c = if (i == 1) teal else mid
        layer(ms, Fx.Pop, 200f + 60f * i, Sh.Near, pivot = Offset(x + 7f, 61f), silhouette = { box(x, 54f, 14f, 14f, 3f, it) }) { a -> box(x, 54f, 14f, 14f, 3f, c.copy(alpha = a)) }
    }
    seal(ms, Offset(150f, 80f), 12f)
}

/** Ask: a speech bubble with two lines of text. */
private fun DrawScope.firstAsk(ms: Float) {
    val paper = hex(0xFFF1E6CF); val mid = hex(0xFFD9C49B); val ochre = hex(0xFFC08A2B)
    val shade = poly(36f, 36f, 168f, 36f, 168f, 100f, 86f, 100f, 60f, 122f, 60f, 100f, 36f, 100f)
    layer(ms, Fx.Rise, 0f, Sh.Near, silhouette = { drawPath(shade, it) }) { a -> drawPath(shade, mid.copy(alpha = a)) }
    val bubble = poly(30f, 28f, 162f, 28f, 162f, 92f, 80f, 92f, 54f, 114f, 54f, 92f, 30f, 92f)
    layer(ms, Fx.Rise, 100f, Sh.Far, silhouette = { drawPath(bubble, it) }) { a -> drawPath(bubble, paper.copy(alpha = a)) }
    layer(ms, Fx.Rise, 220f, Sh.Near, silhouette = { box(48f, 46f, 90f, 7f, 3.5f, it); box(48f, 62f, 64f, 7f, 3.5f, it) }) { a ->
        box(48f, 46f, 90f, 7f, 3.5f, ochre.copy(alpha = a)); box(48f, 62f, 64f, 7f, 3.5f, mid.copy(alpha = a))
    }
    seal(ms, Offset(160f, 36f), 12f)
}
