package com.legumlex.client.ui.brand

import android.provider.Settings
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/*
 * REQ-156: an advocate's bands fold into the LL monogram. A straight port of the approved mockup
 * (web repo, docs/agents/coordination/requirements/REQ-156-login-mark-mockup.html), in the launcher mark's 108-unit box.
 * The same file is in both apps.
 */

private fun clamp(t: Float, a: Float = 0f, b: Float = 1f) = min(b, max(a, t))
private fun span(p: Float, a: Float, b: Float) = clamp((p - a) / (b - a))
private fun smooth(t: Float) = t * t * (3 - 2 * t)
private fun inOut(t: Float) = if (t < .5f) 8 * t * t * t * t else { val u = 1 - t; 1 - 8 * u * u * u * u }
private fun out(t: Float) = 1 - (1 - t) * (1 - t) * (1 - t)
private fun lerp(a: Float, b: Float, t: Float) = a + (b - a) * t

private const val BAND = 35f

/** One band: a ribbon on one track. It hangs, loops over, comes down as the upright of its L and folds under as the foot. */
internal class Band(
    val m: Int, top: Float, tip: Float, far: Float, x: Float, val foot: Float,
    val w: Float, val fy: Float, val inner: Float, val reach: Float, val lag: Float,
) {
    private val px: FloatArray
    private val py: FloatArray
    private val s: FloatArray
    val total: Float
    val start: Float

    init {
        val pts = ArrayList<Pair<Float, Float>>()
        fun line(x0: Float, y0: Float, x1: Float, y1: Float) {
            val n = ceil(hypot(x1 - x0, y1 - y0) / .5f).toInt()
            for (i in 0 until n) pts.add(lerp(x0, x1, i.toFloat() / n) to lerp(y0, y1, i.toFloat() / n))
        }
        fun arc(cx: Float, cy: Float, r: Float, a0: Float, a1: Float) {
            val n = ceil(abs(a1 - a0) * r / .4f).toInt()
            for (i in 0 until n) { val a = lerp(a0, a1, i.toFloat() / n); pts.add(cx + r * cos(a) to cy + r * sin(a)) }
        }
        val pi = PI.toFloat()
        line(top, 36f, tip, 71f) // starts behind the collar, so no gap shows at the join
        arc((tip + far) / 2, 71f, abs(tip - far) / 2, if (m < 0) 0f else pi, if (m < 0) pi else 0f)
        line(far, 71f, far, 29f)
        arc((far + x) / 2, 29f, abs(far - x) / 2, if (m < 0) pi else 0f, if (m < 0) 2 * pi else -pi)
        line(x, 29f, x, foot)
        pts.add(x to foot)
        px = FloatArray(pts.size) { pts[it].first }
        py = FloatArray(pts.size) { pts[it].second }
        s = FloatArray(pts.size)
        for (i in 1 until pts.size) s[i] = s[i - 1] + hypot(px[i] - px[i - 1], py[i] - py[i - 1])
        total = s.last()
        start = total - (foot - 33.35f)
    }

    private fun width(d: Float) = when {
        d < BAND -> lerp(6.3f, 8.8f, d / BAND)
        d < BAND + 26 -> lerp(8.8f, 3.6f, smooth((d - BAND) / 26))
        d > start - 24 -> lerp(3.6f, w, smooth(clamp((d - start + 24) / 24)))
        else -> 3.6f
    }

    /**
     * The ribbon from [a] to [b] along the track, written to [buf] as x,y pairs; returns the number of points.
     * [off] 0 is the outline (one edge out, the other back); -1 or 1 is one echo line beside it.
     */
    fun ribbon(a: Float, b: Float, off: Int, buf: FloatArray): Int {
        if (b - a < .05f) return 0
        val n = max(2, ceil((b - a) / .7f).toInt())
        val count = if (off == 0) 2 * (n + 1) else n + 1
        for (i in 0..n) {
            val d = lerp(a, b, i.toFloat() / n)
            val c = clamp(d, 0f, total)
            var j = s.binarySearch(c).let { if (it < 0) -it - 1 else it }
            j = max(1, min(j, s.size - 1))
            val t = (c - s[j - 1]) / (s[j] - s[j - 1]).let { if (it == 0f) 1f else it }
            val dx = px[j] - px[j - 1]; val dy = py[j] - py[j - 1]
            val l = hypot(dx, dy).let { if (it == 0f) 1f else it }
            val x = lerp(px[j - 1], px[j], t); val y = lerp(py[j - 1], py[j], t)
            val nx = -dy / l; val ny = dx / l
            val h = width(d) / 2
            val k = if (off == 0) h else off * (h + 1.5f)
            buf[2 * i] = x + nx * k; buf[2 * i + 1] = y + ny * k
            if (off == 0) { val r = count - 1 - i; buf[2 * r] = x - nx * h; buf[2 * r + 1] = y - ny * h }
        }
        return count
    }

    /** Where this band is at progress [p]: its tail and head along the track, and its foot's far end (NaN before it folds). */
    fun at(p: Float): BandAt {
        val q = p - lag
        val drop = out(span(q, .06f, .2f))
        val go = inOut(span(q, .3f, .68f)); val come = inOut(span(q, .36f, .74f)) // the leading end runs first, the tail catches up
        val f = span(q, .645f, .74f)
        val fold = 1 + 2.1f * (f - 1) * (f - 1) * (f - 1) + 1.1f * (f - 1) * (f - 1) // the foot, a touch past and back
        return BandAt(q, go, come, lerp(0f, start, come), lerp(BAND * drop, total, go), if (f > 0) lerp(inner, reach, fold) else Float.NaN)
    }
}

internal class BandAt(val q: Float, val go: Float, val come: Float, val tail: Float, val head: Float, val footX: Float)

internal val Bands = listOf(
    Band(-1, 50.3f, 48.7f, 26f, 39.92f, 62.87f, 7.58f, 56.37f, 43.71f, 53.05f, 0f),
    Band(1, 57.7f, 59.3f, 83f, 66.525f, 74.65f, 10.69f, 65.58f, 61.18f, 48.31f, .025f),
)

/** Big enough for the longest ribbon's two edges. */
internal fun ribbonBuffer() = FloatArray((Bands.maxOf { ceil(it.total / .7f).toInt() } + 2) * 4)

/** The paths of one mark, kept and rewound frame after frame. */
private class Scene {
    val buf = ribbonBuffer()
    val ink = Path(); val echo = Path(); val tick = Path()
    val coat = Path().apply {
        moveTo(40f, 31f); lineTo(25f, 38f); moveTo(68f, 31f); lineTo(83f, 38f)
        moveTo(40f, 33f); lineTo(36.5f, 50f); lineTo(41.5f, 52f); lineTo(39.5f, 56f); lineTo(53.2f, 83f)
        moveTo(68f, 33f); lineTo(71.5f, 50f); lineTo(66.5f, 52f); lineTo(68.5f, 56f); lineTo(54.8f, 83f)
    }
    val hem = Path().apply { moveTo(45.6f, 69.6f); lineTo(52.1f, 69.9f); moveTo(62.4f, 69.6f); lineTo(55.9f, 69.9f) }
    val collar = Path().apply {
        moveTo(40f, 29f); quadraticTo(54f, 39.5f, 68f, 29f); lineTo(68.6f, 34.2f); quadraticTo(54f, 45.5f, 39.4f, 34.2f); close()
    }

    fun add(path: Path, n: Int, close: Boolean) {
        if (n == 0) return
        path.moveTo(buf[0], buf[1])
        for (i in 1 until n) path.lineTo(buf[2 * i], buf[2 * i + 1])
        if (close) path.close()
    }

    fun build(p: Float) {
        ink.rewind(); echo.rewind(); tick.rewind()
        for (r in Bands) {
            val s = r.at(p)
            add(ink, r.ribbon(s.tail, s.head, 0, buf), true)
            if (!s.footX.isNaN()) {
                ink.moveTo(r.inner, r.fy); ink.lineTo(s.footX, r.fy); ink.lineTo(s.footX, r.foot); ink.lineTo(r.inner, r.foot); ink.close()
            }
            if (s.go > 0 && s.come < 1) for (side in intArrayOf(-1, 1)) {
                val len = 26 * sin(PI.toFloat() * s.go)
                val e = min(s.head - 5 - (if (side > 0) 9 else 0), r.total)
                add(echo, r.ribbon(max(BAND * .6f, e - len), e, side, buf), false)
            }
            val t = span(s.q, .7f, .82f)
            if (t > 0 && t < 1) for (k in 0..2) {
                val y = lerp(r.fy, r.foot, .1f + .4f * k)
                tick.moveTo(r.reach - r.m * (1.6f + 5 * out(t)), y)
                tick.lineTo(r.reach - r.m * (1.6f + 5 * out(clamp(t * 1.7f))), y)
            }
        }
    }
}

private fun line(width: Float) = Stroke(width, cap = StrokeCap.Round, join = StrokeJoin.Round)
private val CoatLine = line(.5f); private val EchoLine = line(.4f); private val HemLine = Stroke(.3f); private val TickLine = line(.55f)
private val Coat = Color(0xFF4A4A4A)
private val Hem = Color(0xFFB5B5B5)

/**
 * Draws the mark at [progress] (1 is the finished monogram) on a black ground. [unit] gives pixels per mark unit from the box's size;
 * the box's centre is the mark's centre (54, 54). The bands may draw outside the box; nothing is clipped and layout is unchanged.
 */
@Composable
fun Modifier.bandsMonogram(color: Color, unit: (width: Float, height: Float) -> Float, progress: () -> Float): Modifier {
    val scene = remember { Scene() }
    return semantics { contentDescription = "Legum Lex" }.drawBehind {
        val p = progress()
        scene.build(p)
        val off = smooth(span(p, .3f, .4f))
        val land = span(p, .7f, .84f)
        val pop = 1 + .045f * sin(PI.toFloat() * land) * (1 - land)
        val k = unit(size.width, size.height) * pop
        withTransform({
            translate(size.width / 2 - 54 * k, size.height / 2 - 54 * k)
            scale(k, k, Offset.Zero)
        }) {
            val cloth = 1 - off
            val coat = smooth(span(p, 0f, .1f)) * cloth
            if (coat > 0) drawPath(scene.coat, Coat, alpha = coat, style = CoatLine)
            drawPath(scene.echo, color, alpha = .75f * (1 - span(p, .62f, .74f)), style = EchoLine)
            drawPath(scene.ink, color)
            val hem = span(p, .19f, .23f) * (1 - span(p, .29f, .31f))
            if (hem > 0) drawPath(scene.hem, Hem, alpha = hem, style = HemLine)
            val collar = smooth(span(p, 0f, .08f)) * cloth
            if (collar > 0) withTransform({ translate(0f, -7 * off) }) { drawPath(scene.collar, color, alpha = collar) }
            drawPath(scene.tick, color, style = TickLine)
        }
    }
}

/**
 * Plays the fold once and returns its progress. [play] false, or animations off, gives the finished mark at once.
 * [skip] jumps to the end. [onDone] runs when it is over; a mark that played waits [hold] ms first, one that never moved [stillHold] ms.
 */
@Composable
fun rememberBands(play: Boolean = true, skip: Boolean = false, stillHold: Long = 0, duration: Int = 2400, hold: Long = 0, onDone: () -> Unit = {}): () -> Float {
    val context = LocalContext.current
    var started by rememberSaveable { mutableStateOf(false) }
    val progress = remember {
        val still = !play || started || Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
        Animatable(if (still) 1f else 0f)
    }
    val moves = remember { progress.value < 1f }
    LaunchedEffect(skip) {
        started = true
        if (skip) progress.snapTo(1f)
        else {
            if (progress.value < 1f) progress.animateTo(1f, tween(duration, easing = LinearEasing))
            kotlinx.coroutines.delay(if (moves) hold else stillHold)
        }
        onDone()
    }
    return { progress.value }
}
