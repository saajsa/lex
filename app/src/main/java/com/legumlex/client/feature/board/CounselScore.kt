package com.legumlex.client.feature.board

import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

// -----------------------------------------------------------------------------
// The Home's words and numbers (REQ-090, the web's Home v3), as plain functions so they can be tested:
// the four tiles' lines and the Specialty Trait tick ring (REQ-091): tick owners, colours, hit test and centre text.
// -----------------------------------------------------------------------------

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

// ---- Specialty Trait (REQ-091 Amendment 1): the 40-tick ring ---------------------------------------

/** The ring's ticks, from the top clockwise. */
internal const val TickCount = 40
/** A share under this gets no tick. */
internal const val TickMinShare = 3

internal enum class TraitSide { Civil, Criminal, Both, Unknown }

/** A tolerant read: anything the server adds later is [TraitSide.Unknown] and drawn muted. */
internal fun traitSide(s: String): TraitSide = when (s) { "civil" -> TraitSide.Civil; "criminal" -> TraitSide.Criminal; "both" -> TraitSide.Both; else -> TraitSide.Unknown }

/** The rows that get ticks: a share above zero, largest first (ties keep the server's order). */
internal fun ringRows(mix: List<MixShare>): List<MixShare> = mix.filter { it.share > 0 }.sortedByDescending { it.share }

/**
 * Which row owns each tick, as the web's board_trait_ticks: floor(share * 40 / 100) ticks a row, at least one for a share of
 * [TickMinShare] or more (none under), then the ticks still owed to the total (floor(sum * 40 / 100)) go to the largest remainders.
 * [shares] are in display order, largest first. Returns [TickCount] entries: a row index, or null for an off tick.
 */
internal fun tickOwners(shares: List<Int>): List<Int?> {
    val cnt = IntArray(shares.size); val rem = DoubleArray(shares.size) { -1.0 }
    shares.forEachIndexed { i, s ->
        if (s < TickMinShare) return@forEachIndexed
        val x = s * TickCount / 100.0
        cnt[i] = maxOf(1, Math.floor(x + 1e-9).toInt()); rem[i] = x - Math.floor(x + 1e-9)
    }
    var left = Math.floor(minOf(100, shares.sum()) * TickCount / 100.0 + 1e-9).toInt() - cnt.sum()
    for (i in shares.indices.sortedWith(compareByDescending<Int> { rem[it] }.thenBy { it })) {
        if (left <= 0 || rem[i] <= 0.0) break
        cnt[i]++; left--
    }
    val out = ArrayList<Int?>()
    cnt.forEachIndexed { i, c -> repeat(c) { if (out.size < TickCount) out.add(i) } }
    while (out.size < TickCount) out.add(null)
    return out
}

private val CivilInk = listOf(0xFF18181BL, 0xFF52525BL, 0xFF71717AL, 0xFFA1A1AAL)
private val CivilInkDark = listOf(0xFFFAFAFAL, 0xFFD4D4D8L, 0xFFA1A1AAL, 0xFF71717AL)
private val CriminalGold = listOf(0xFFF5C518L, 0xFFFDE68AL, 0xFFFEF3C7L)

/**
 * The colour (ARGB) of the [k]th tick of a row, [rank] being the row's rank among rows of its side (0 for the largest; later
 * ranks keep the last step). Civil takes the ink steps, criminal the gold steps, 'both' alternates ink and gold tick by tick.
 * Null for an unknown side: the caller paints it muted.
 */
internal fun tickColour(side: TraitSide, rank: Int, k: Int, dark: Boolean): Long? {
    val ink = (if (dark) CivilInkDark else CivilInk).let { it[rank.coerceIn(0, it.lastIndex)] }
    val gold = CriminalGold[rank.coerceIn(0, CriminalGold.lastIndex)]
    return when (side) { TraitSide.Civil -> ink; TraitSide.Criminal -> gold; TraitSide.Both -> if (k % 2 == 0) ink else gold; TraitSide.Unknown -> null }
}

/** The row under a point, or null on an off tick, in the hole or outside. Ticks own the sector 360/[TickCount] wide around their angle; radii share the point's unit. */
internal fun hitTick(x: Float, y: Float, cx: Float, cy: Float, inner: Float, outer: Float, owners: List<Int?>): Int? {
    val dx = x - cx; val dy = y - cy
    val r = Math.hypot(dx.toDouble(), dy.toDouble())
    if (r < inner || r > outer) return null
    val deg = ((Math.toDegrees(Math.atan2(dx.toDouble(), -dy.toDouble())) % 360.0) + 360.0) % 360.0
    return owners[Math.round(deg / (360.0 / TickCount)).toInt() % TickCount]
}

/** The centre's first line: the picked segment's kind name alone, else the lean's title; null when there is neither. */
internal fun centreTitle(lean: HomeLean?, picked: MixShare?): String? = picked?.label ?: lean?.title

/** A title of exactly two words stacks, one word to a line, split at the space and not by width; anything else is one line (which may wrap at its spaces). */
internal fun titleLines(title: String): List<String> = title.split(" ").let { if (it.size == 2 && it.none { w -> w.isEmpty() }) it else listOf(title) }

/** The ring is one element for a screen reader: the title. */
internal fun ringDescription(lean: HomeLean?): String = "Specialty Trait" + (lean?.let { ", ${it.title}" } ?: "")
