package com.legumlex.client.feature.board

import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

// -----------------------------------------------------------------------------
// The Home's words and numbers (REQ-090, the web's Home v3), as plain functions so they can be tested:
// the four tiles' lines and the Specialty Trait tick ring (REQ-091): tick owners, colours, hit test, heading, score and count-up.
// -----------------------------------------------------------------------------

/** The profile card's roll (REQ-091 A7): the Bar Council line ("Bar Council of Punjab") and the years line ("14 years at the Bar"); a line is empty when the server gives nothing. */
internal fun councilLine(p: HomeProfile): String = if (p.barCouncil.isBlank()) "" else "Bar Council of ${p.barCouncil}"
internal fun yearsLine(years: Int): String = "$years ${if (years == 1) "year" else "years"} at the Bar"
internal fun yearsLine(p: HomeProfile): String = p.yearsAtBar?.let { "$it ${if (it == 1) "year" else "years"} at the Bar" }.orEmpty()

/** The profile card's second line: the trade and the district (their own, else the first of their cases), whichever are given, one per line. */
internal fun profileSubs(trade: String, p: HomeProfile): List<String> = listOfNotNull(trade.takeIf { it.isNotBlank() }, p.homeDistrict.ifBlank { p.districts.firstOrNull().orEmpty() }.takeIf { it.isNotBlank() })

/** The card's District line (REQ-140): the counsel's own district, else those of their cases ("Ludhiana · Jalandhar"). */
internal fun districtLine(p: HomeProfile): String = p.homeDistrict.ifBlank { p.districts.joinToString(" · ") }.ifBlank { "Not chosen" }

/** "Civil 8 · Criminal 1 · NI Act 1 · 1 not known", the Diary tile's line. */
internal fun diaryLine(t: HomeTiles): String =
    listOfNotNull(
        "Civil ${t.civil}".takeIf { t.civil > 0 }, "Criminal ${t.criminal}".takeIf { t.criminal > 0 }, "NI Act ${t.ni}".takeIf { t.ni > 0 },
        "${t.unknown} not known".takeIf { t.unknown > 0 },
    ).joinToString(" · ")

/** "Busiest: Sun 8 Nov, 3", or "Nothing listed yet". */
internal fun busiestLine(t: HomeTiles): String =
    listOfNotNull(busiestDayLine(t).takeIf { t.busiestDate != null || t.notConfirmed == 0 }, t.notConfirmed.takeIf { it > 0 }?.let(::notConfirmedText)).joinToString(" · ")

private fun busiestDayLine(t: HomeTiles): String {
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
// REQ-119 A1: the ring sits on the light panel in the light theme; pale golds vanish there, so the steps deepen instead.
private val CriminalGoldLight = listOf(0xFFF5C518L, 0xFFC9A013L, 0xFF9C7C0FL)

/**
 * The colour (ARGB) of the [k]th tick of a row, [rank] being the row's rank among rows of its side (0 for the largest; later
 * ranks keep the last step). Civil takes the ink steps, criminal the gold steps, 'both' alternates ink and gold tick by tick.
 * Null for an unknown side: the caller paints it muted.
 */
internal fun tickColour(side: TraitSide, rank: Int, k: Int, dark: Boolean): Long? {
    val ink = (if (dark) CivilInkDark else CivilInk).let { it[rank.coerceIn(0, it.lastIndex)] }
    val gold = (if (dark) CriminalGold else CriminalGoldLight).let { it[rank.coerceIn(0, it.lastIndex)] }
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

/** The card's heading (REQ-091 A5): the server's sentence, else its title (an older server), else "Your practice" while there is no lean. */
internal fun ringHeading(lean: HomeLean?): String = lean?.let { it.sentence.ifBlank { it.title } } ?: "Your practice"

/** The centre at rest: the winning score out of 10 ("7" and "/10", drawn in two sizes); null when the server gives no score. */
internal fun scoreOf(lean: HomeLean?): Int? = lean?.score

/** The rows whose ticks reach further in: the winning side's (REQ-091 A6). */
internal fun isWinningRow(lean: HomeLean?, row: MixShare): Boolean = lean != null && row.side == lean.side

/** A tick's inner radius in the ring's 200-unit drawing: 65 for the winning side, 70 for the rest; the outer end is always 90. */
internal fun tickInner(winning: Boolean): Float = if (winning) 65f else 70f

/** The centre on a pick: the kind's name over its percentage. */
internal fun pickedLines(row: MixShare): Pair<String, String> = row.label to "${row.share}%"

/** The score's count-up (REQ-091 A6): the whole number shown [elapsedMs] into a [totalMs] run; the target at once when there is nothing to count (reduced motion passes 0). */
internal fun countUp(target: Int, elapsedMs: Float, totalMs: Float): Int =
    if (totalMs <= 0f) target else Math.round(target * (elapsedMs / totalMs).coerceIn(0f, 1f))

/** The ring is one element for a screen reader: the heading and the score. */
internal fun ringDescription(lean: HomeLean?): String = ringHeading(lean) + (scoreOf(lean)?.let { ", score $it out of 10" } ?: "")

/** The ring on the profile card (REQ-095): 120 dp, shrunk to 104 dp when the card is narrower than 340 dp (a 360 dp phone) so it never meets the enrolment number. */
internal fun ringSizeDp(cardWidthDp: Float): Int = if (cardWidthDp >= 340f) 120 else 104

/** The enrolment number's size: 26 sp, 24 sp on a narrow card. */
internal fun enrolmentSp(cardWidthDp: Float): Int = if (cardWidthDp >= 340f) 26 else 24

internal data class KeyWordSplit(val before: String, val key: String, val after: String)

private val KeyWords = Regex("\\b(people|justice|injustice|both sides)\\b", RegexOption.IGNORE_CASE)

/** The sentence cut around its key word (people, justice, injustice, both sides; the first in the sentence), or null for no marker. */
internal fun splitKeyWord(sentence: String): KeyWordSplit? =
    KeyWords.find(sentence)?.let { KeyWordSplit(sentence.substring(0, it.range.first), it.value, sentence.substring(it.range.last + 1)) }
