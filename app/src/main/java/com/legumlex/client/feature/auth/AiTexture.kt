package com.legumlex.client.feature.auth

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.unit.dp

/** One layout and its line paths (five alpha steps, one path each), kept while its inputs do not change so a moving hub never rebuilds it. */
private class NetCache {
    var key: List<Any>? = null
    var net: AiNetwork? = null
    val paths = Array(STEPS) { Path() }
    val any = BooleanArray(STEPS)
}
private const val STEPS = 5

/**
 * The AI texture: faint dots joined by hairlines, densest near the hub (the layout is AiNetwork's, built once per size and cached), drawn in one
 * canvas. On sign in the hub is the orb: [heightDp] is the area's height, [hubYDp] the orb's centre, the width is the box's plus a bleed. With
 * [lineHub] (the versus screen) the hub is a vertical line through the middle of a [widthDp]-wide layout, and [shiftPx] moves that layout sideways
 * as the line moves. Ink only, flat. A few dots twinkle slowly, driven by one infinite transition read only when drawing (no recomposition, no
 * per-frame allocation); still with [reduced] motion. [show] scales it all (0 hides it); [gain] and [cap] scale line and dot strength.
 */
@Composable
fun AiTexture(
    modifier: Modifier, heightDp: Float, hubYDp: Float, show: Float, reduced: Boolean, ink: Color,
    widthDp: Float? = null, lineHub: Boolean = false, shiftPx: () -> Float = { 0f }, gain: Float = 1f, cap: Float = 0.3f,
) {
    val seconds = if (reduced) null else androidx.compose.animation.core.rememberInfiniteTransition(label = "net").animateFloat(
        0f, NET_MASTER_S.toFloat(),
        infiniteRepeatable(tween(NET_MASTER_S * 1000, easing = LinearEasing)),
        label = "net-t",
    )
    val bleed = if (widthDp == null) 16f else 0f
    val cache = remember { NetCache() }
    Box(modifier.drawBehind {
        val a = show
        if (a <= 0.004f) return@drawBehind
        val d = density
        val wDp = widthDp ?: (size.width / d + 2 * bleed)
        val key = listOf(wDp, heightDp, hubYDp, d, lineHub)
        if (cache.key != key) {
            val net = buildNetwork(wDp, heightDp, wDp / 2f, hubYDp, if (lineHub) 0f else NET_HUB_R, line = lineHub)
            cache.paths.forEach { it.reset() }; cache.any.fill(false)
            for (e in 0 until net.edges) {
                if (lineHub && net.spoke[e]) continue
                val s = ((net.edgeAlpha[e] / 0.10f) * STEPS).toInt().coerceIn(0, STEPS - 1)
                cache.paths[s].moveTo((net.ex[4 * e] - bleed) * d, net.ex[4 * e + 1] * d); cache.paths[s].lineTo((net.ex[4 * e + 2] - bleed) * d, net.ex[4 * e + 3] * d); cache.any[s] = true
            }
            cache.net = net; cache.key = key
        }
        val net = cache.net ?: return@drawBehind
        val t = seconds?.value ?: 0f
        translate(left = shiftPx()) {
            for (s in 0 until STEPS) if (cache.any[s]) drawPath(cache.paths[s], ink.copy(alpha = ((s + 0.5f) / STEPS * 0.10f * gain * a).coerceAtMost(1f)), style = Stroke(0.75.dp.toPx()))
            for (i in 0 until net.nodes) {
                val m = twinkle(t, net.twPeriod[i], net.twPhase[i], reduced)
                drawCircle(ink.copy(alpha = (net.nodeAlpha[i] * m * gain * a).coerceAtMost(cap)), net.nodeSize[i] * d / 2f, Offset((net.nx[i] - bleed) * d, net.ny[i] * d))
            }
        }
    })
}
