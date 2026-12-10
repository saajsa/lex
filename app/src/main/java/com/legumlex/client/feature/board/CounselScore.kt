package com.legumlex.client.feature.board

import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

// -----------------------------------------------------------------------------
// The Home's words and numbers (REQ-090, the web's Home v3), as plain functions so they can be tested:
// the four tiles' lines and the Specialty Trait ring (REQ-091): arcs, colours, labels, hit test and centre text.
// -----------------------------------------------------------------------------

/** A score as the web shows it: "8.5", "7", "0". */
internal fun scoreText(v: Double): String {
    val r = Math.round(v * 10.0) / 10.0
    return if (r == Math.floor(r)) r.toLong().toString() else String.format(Locale.ENGLISH, "%.1f", r)
}

/** "ZZ/9001/2015 · Punjab": the enrolment number and the Bar Council, whichever are given. */
internal fun barLine(p: HomeProfile): String = listOf(p.enrolmentNo, p.barCouncil).filter { it.isNotBlank() }.joinToString(" · ")

/** "4 courts · Ludhiana · Jalandhar". */
internal fun courtsLine(p: HomeProfile): String =
    (listOf("${creditsText(p.courts)} ${if (p.courts == 1) "court" else "courts"}") + p.districts).joinToString(" · ")

/** "Civil 8 · Criminal 1 · NI Act 1 · 1 not known", the Diary tile's line. */
internal fun diaryLine(t: HomeTiles): String =
    "Civil ${t.civil} · Criminal ${t.criminal}" + (if (t.ni > 0) " · NI Act ${t.ni}" else "") + (if (t.unknown > 0) " · ${t.unknown} not known" else "")

/** "Busiest: Sun 8 Nov, 3", or "Nothing listed yet". */
internal fun busiestLine(t: HomeTiles): String {
    val d = runCatching { LocalDate.parse(t.busiestDate) }.getOrNull() ?: return "Nothing listed yet"
    return "Busiest: " + d.format(DateTimeFormatter.ofPattern("EEE d MMM", Locale.ENGLISH)) + ", " + t.busiestCount
}

internal fun oldestLine(t: HomeTiles): String = t.oldestRunningYear?.let { "Oldest running: filed $it" } ?: "No running case yet"

// ---- Specialty Trait (REQ-091) ------------------------------------------------------------------

internal const val ArcGapDegrees = 2f
internal const val LabelMinShare = 8

internal enum class TraitSide { Civil, Criminal, Both, Unknown }

/** A tolerant read: anything the server adds later is [TraitSide.Unknown] and drawn muted. */
internal fun traitSide(s: String): TraitSide = when (s) { "civil" -> TraitSide.Civil; "criminal" -> TraitSide.Criminal; "both" -> TraitSide.Both; else -> TraitSide.Unknown }

/** An arc in degrees clockwise from the top: where it starts, how far it sweeps. */
internal data class ArcSpan(val start: Float, val sweep: Float) { val mid: Float get() = start + sweep / 2f }

/** The rows that get an arc: a share above zero, largest first (ties keep the server's order). */
internal fun ringRows(mix: List<MixShare>): List<MixShare> = mix.filter { it.share > 0 }.sortedByDescending { it.share }

/** One arc for each share from the top, its length the share of 360 degrees less [gap] (none for a lone arc). Shares under 100 leave the rest empty. */
internal fun arcSpans(shares: List<Int>, gap: Float = ArcGapDegrees): List<ArcSpan> {
    val g = if (shares.size > 1) gap else 0f
    var at = 0f
    return shares.map { sh ->
        val full = sh / 100f * 360f
        val span = ArcSpan(at + g / 2f, (full - g).coerceAtLeast(0f))
        at += full
        span
    }
}

/** One arc that covers the whole ring is drawn as a full circle: an arc path would leave a seam at the top. */
internal fun isFullRing(sweep: Float): Boolean = sweep > 359f

/** Labels sit on arcs of this share or more. */
internal fun showsLabel(share: Int): Boolean = share >= LabelMinShare

private val CivilInk = listOf(0xFF18181BL, 0xFF52525BL, 0xFF71717AL, 0xFFA1A1AAL)
private val CivilInkDark = listOf(0xFFFAFAFAL, 0xFFD4D4D8L, 0xFFA1A1AAL, 0xFF71717AL)
private val CriminalGold = listOf(0xFFF5C518L, 0xFFFDE68AL, 0xFFFEF3C7L)

/** The arc colour (ARGB) of a civil or criminal row by its rank among rows of that side, 0 for the largest; later ranks keep the last step. Null for the other sides. */
internal fun arcColour(side: TraitSide, rank: Int, dark: Boolean): Long? {
    val steps = when (side) { TraitSide.Civil -> if (dark) CivilInkDark else CivilInk; TraitSide.Criminal -> CriminalGold; else -> return null }
    return steps[rank.coerceIn(0, steps.lastIndex)]
}

private fun channel(c: Int): Double = (c / 255.0).let { if (it <= 0.03928) it / 12.92 else Math.pow((it + 0.055) / 1.055, 2.4) }

private fun luminance(argb: Long): Double =
    0.2126 * channel(((argb shr 16) and 0xFF).toInt()) + 0.7152 * channel(((argb shr 8) and 0xFF).toInt()) + 0.0722 * channel((argb and 0xFF).toInt())

/** WCAG contrast ratio of two ARGB colours. */
internal fun contrast(a: Long, b: Long): Double {
    val x = luminance(a); val y = luminance(b)
    return (maxOf(x, y) + 0.05) / (minOf(x, y) + 0.05)
}

internal const val LabelLight = 0xFFFFFFFFL
internal const val LabelDark = 0xFF18181BL

/** White or ink, whichever reads better on the arc. */
internal fun labelColour(arc: Long): Long = if (contrast(LabelLight, arc) >= contrast(LabelDark, arc)) LabelLight else LabelDark

/** The arc under a point (angles from the top, clockwise), or null in a gap, in the hole or outside. Radii are in the same unit as the point. */
internal fun hitArc(x: Float, y: Float, cx: Float, cy: Float, inner: Float, outer: Float, spans: List<ArcSpan>): Int? {
    val dx = x - cx; val dy = y - cy
    val r = Math.hypot(dx.toDouble(), dy.toDouble())
    if (r < inner || r > outer) return null
    val deg = ((Math.toDegrees(Math.atan2(dx.toDouble(), -dy.toDouble())) % 360.0) + 360.0) % 360.0
    return spans.indexOfFirst { deg >= it.start && deg <= it.start + it.sweep }.takeIf { it >= 0 }
}

/** The centre of the ring: the two side scores at rest, the picked row's percentage and name once an arc is picked, nothing without a score. */
internal fun centreLines(side: HomeSide?, picked: MixShare?): List<String> = when {
    picked != null -> listOf("${picked.share}%", picked.label)
    side != null -> listOf("Civil ${scoreText(side.civil)}", "Criminal ${scoreText(side.criminal)}")
    else -> emptyList()
}

/** The ring is one element for a screen reader. */
internal fun ringDescription(side: HomeSide?): String =
    "Specialty Trait" + (side?.let { ", civil ${scoreText(it.civil)}, criminal ${scoreText(it.criminal)}" } ?: "")
