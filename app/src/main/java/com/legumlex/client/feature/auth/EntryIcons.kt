package com.legumlex.client.feature.auth

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

// The window's own icons, the mockup's paths. Draw them with Image (not Icon): the colours are part of the drawing.

private fun icon(box: Float, draw: Pen.() -> Unit): ImageVector =
    ImageVector.Builder(defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = box, viewportHeight = box).also { Pen(it).draw() }.build()

private class Pen(private val b: ImageVector.Builder) {
    fun fill(c: Color, d: String) { b.addPath(addPathNodes(d), fill = SolidColor(c), pathFillType = PathFillType.NonZero) }
    fun line(c: Color, width: Float, d: String) {
        b.addPath(addPathNodes(d), stroke = SolidColor(c), strokeLineWidth = width, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round)
    }
}

/** A rounded rectangle and a circle as path data (the mockup's rect and circle). */
private fun rr(x: Float, y: Float, w: Float, h: Float, r: Float) =
    "M${x + r},${y}h${w - 2 * r}a$r,$r 0 0 1 $r,${r}v${h - 2 * r}a$r,$r 0 0 1 ${-r},${r}h${-(w - 2 * r)}a$r,$r 0 0 1 ${-r},${-r}v${-(h - 2 * r)}a$r,$r 0 0 1 $r,${-r}z"
private fun dot(x: Float, y: Float, r: Float) = "M${x - r},${y}a$r,$r 0 1 0 ${2 * r},0a$r,$r 0 1 0 ${-2 * r},0z"

/** One-colour line icons on a 24 grid. */
internal object Lines {
    private fun of(c: Color, d: String) = icon(24f) { line(c, 2f, d) }
    fun next(c: Color) = of(c, "M4.5,12h15M13.5,6l6,6l-6,6")
    fun door(c: Color) = of(c, "M11,4h6a3,3 0 0 1 3,3v10a3,3 0 0 1 -3,3h-6M3.5,12H14M10.5,8.5L14,12l-3.5,3.5")
    fun plus(c: Color) = of(c, "${dot(10f, 8f, 4f)}M3,20c0,-4 3,-6.5 7,-6.5c1.2,0 2.3,0.2 3.2,0.6M18,13.5v7M14.5,17h7")
    fun swap(c: Color) = of(c, "M7,4L3.5,7.5L7,11M3.5,7.5H17M17,13l3.5,3.5L17,20M20.5,16.5H7")
    fun close(c: Color) = of(c, "M6,6l12,12M18,6L6,18")
    fun left(c: Color) = of(c, "M19.5,12h-15M10.5,6l-6,6l6,6")
    fun search(c: Color) = of(c, "${dot(11f, 11f, 6.5f)}M20,20l-4.3,-4.3")
    fun check(c: Color) = of(c, "M5.5,12.5l4.3,4.3L18.5,8")
}

/** Two-tone icons on a 32 grid: [a] the shape, [b] the ground it sits on, gold the accent. */
internal object Duo {
    fun mail(a: Color, b: Color) = icon(32f) { fill(a, rr(3f, 6.5f, 26f, 19f, 4.2f)); line(b, 2f, "M8,12l6.6,4.7a2.6,2.6 0 0 0 2.8,0L24,12") }
    fun lock(a: Color, gold: Color) = icon(32f) {
        line(a, 2.6f, "M10.5,14v-3.5a5.5,5.5 0 0 1 11,0V14"); fill(a, rr(6f, 13f, 20f, 15.5f, 4f)); fill(gold, dot(16f, 19.5f, 2.2f)); line(gold, 2f, "M16,20.5v3.2")
    }
    fun person(a: Color, b: Color, k: Color, gold: Color) = icon(32f) {
        fill(a, dot(14f, 9.5f, 5.7f))
        fill(a, "M3.5,26.5C3.5,20.6 8,17 14,17s10.5,3.6 10.5,9.5a1.7,1.7 0 0 1 -1.7,1.7H5.2a1.7,1.7 0 0 1 -1.7,-1.7z")
        fill(gold, rr(17.5f, 15.5f, 11.5f, 14f, 2.8f)); line(b, 1.8f, rr(17.5f, 15.5f, 11.5f, 14f, 2.8f)); line(k, 1.7f, "M20.8,20.3h5M20.8,24.3h3")
    }
    fun band(a: Color) = icon(32f) {
        fill(a, "M10.6,12.5L15.3,13.6V28l-7,-0.5zM21.4,12.5L16.7,13.6V28l7,-0.5z"); fill(a, "M4.8,4Q16,13.2 27.2,4l0.8,5.3Q16,19 4,9.3z")
    }
    fun mobile(a: Color, b: Color, k: Color, gold: Color) = icon(32f) {
        fill(a, rr(6f, 3f, 15.5f, 26.5f, 4f)); line(b, 1.9f, "M11.8,25.7h4")
        val bubble = "M16,8h9.5A3.5,3.5 0 0 1 29,11.5v4a3.5,3.5 0 0 1 -3.5,3.5H20l-3.8,3.2V19a3.5,3.5 0 0 1 -3.2,-3.5v-4A3.5,3.5 0 0 1 16,8z"
        fill(gold, bubble); line(b, 1.9f, bubble); fill(k, dot(17f, 13.5f, 1.25f) + dot(21f, 13.5f, 1.25f) + dot(25f, 13.5f, 1.25f))
    }
    fun globe(a: Color, b: Color, gold: Color) = icon(32f) {
        fill(a, dot(16f, 16f, 12.5f)); line(b, 1.7f, "M3.5,16h25M16,3.5c-7,7 -7,18 0,25M16,3.5c7,7 7,18 0,25"); fill(gold, dot(24.5f, 24.5f, 5f)); line(b, 1.7f, dot(24.5f, 24.5f, 5f))
    }
    fun tower(a: Color, gold: Color) = icon(32f) {
        fill(a, rr(4f, 4f, 15f, 24.5f, 2.5f)); fill(a, rr(20.5f, 13f, 8f, 15.5f, 2f)); line(gold, 2.2f, "M9,10h1.5M13.5,10H15M9,15.5h1.5M13.5,15.5H15M9,21h1.5M13.5,21H15")
    }
    fun idCard(a: Color, b: Color, gold: Color) = icon(32f) {
        fill(a, rr(3f, 6f, 26f, 20f, 4f)); line(b, 1.7f, dot(10.5f, 14f, 2.6f)); line(b, 1.7f, "M6.5,21.5c0.5,-2.3 2,-3.4 4,-3.4s3.5,1.1 4,3.4"); line(gold, 2f, "M19,13h6M19,18.5h4")
    }
    fun camera(a: Color, b: Color, gold: Color) = icon(32f) {
        fill(a, rr(3f, 8f, 26f, 19f, 4f)); fill(a, "M11,8.5L13,5h6l2,3.5z"); line(b, 1.8f, dot(16f, 17.5f, 5f)); fill(gold, dot(24.5f, 12.5f, 1.5f))
    }
    fun picture(a: Color, b: Color, gold: Color) = icon(32f) { fill(a, rr(4f, 5f, 24f, 22f, 4f)); fill(gold, dot(11f, 12f, 2.6f)); line(b, 1.8f, "M6.5,23l7,-7l4,4l3,-3l5,5") }
    fun page(a: Color, gold: Color) = icon(32f) { fill(a, "M8,3h11l7,7v16a3,3 0 0 1 -3,3H8a3,3 0 0 1 -3,-3V6a3,3 0 0 1 3,-3z"); line(gold, 2f, "M10,16h11M10,21h7") }
    fun emailLock(a: Color, b: Color, k: Color, gold: Color) = icon(32f) {
        fill(a, rr(2.5f, 6f, 25f, 18.5f, 4.2f)); line(b, 2f, "M7,11.5l6.5,4.7a2.6,2.6 0 0 0 3,0l6.5,-4.7")
        fill(gold, dot(24.5f, 22.5f, 6f)); line(b, 1.9f, dot(24.5f, 22.5f, 6f)); line(k, 1.7f, "M22.7,22.2v-1a1.8,1.8 0 0 1 3.6,0v1"); fill(k, rr(21.7f, 21.9f, 5.6f, 4f, 1.1f))
    }
}
