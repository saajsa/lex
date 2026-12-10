package com.legumlex.client.feature.board

import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

// -----------------------------------------------------------------------------
// The Home's words and numbers (REQ-090, the web's Home v3), as plain functions so they can be tested:
// the four tiles' lines, the tick ring's count, the index sign and the lines under it.
// -----------------------------------------------------------------------------

/** The ring's ticks, from the top clockwise. */
internal const val TickCount = 40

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

/** How many ticks are filled: (index + 100) / 200 of them, none while no case is read. */
internal fun tickFilled(index: Int, read: Int): Int =
    if (read > 0) Math.round((index + 100) / 200f * TickCount).coerceIn(0, TickCount) else 0

/** "+12", "-8", "0". */
internal fun indexSign(index: Int): String = if (index > 0) "+$index" else index.toString()

/** The practice-mix pill's width weight: its share, at least 1 so a tiny share still shows. */
internal fun pillWeight(share: Int): Float = maxOf(1, share).toFloat()

/** Inline: each column carries its label above its pill. Legend: the pills stand alone at their share widths and a legend below names them. */
internal enum class MixLayout { Inline, Legend }

/** [widths] are the columns' widths in the same unit as the inputs, one for each mix entry. */
internal data class MixPlan(val layout: MixLayout, val widths: List<Float>)

/**
 * The web gives each mix column `min-width: max-content` and a width that follows its share above that. So a column is never
 * narrower than its label: shares are dealt out over [available] (less the [gap]s), a column whose share falls short of its label
 * is held at the label's width and the rest share what is left. When the labels alone do not fit, the legend takes over and the
 * columns follow their shares only.
 */
internal fun mixPlan(labelWidths: List<Float>, shares: List<Int>, available: Float, gap: Float): MixPlan {
    val n = shares.size
    val free = available - gap * (n - 1).coerceAtLeast(0)
    val weights = shares.map { pillWeight(it) }
    if (n == 0) return MixPlan(MixLayout.Inline, emptyList())
    if (labelWidths.sum() > free) {
        val total = weights.sum()
        return MixPlan(MixLayout.Legend, weights.map { it / total * free })
    }
    val widths = FloatArray(n)
    val frozen = BooleanArray(n)
    while (true) {
        val left = free - (0 until n).filter { frozen[it] }.sumOf { widths[it].toDouble() }.toFloat()
        val total = (0 until n).filter { !frozen[it] }.sumOf { weights[it].toDouble() }.toFloat()
        var changed = false
        for (i in 0 until n) if (!frozen[i]) {
            val w = weights[i] / total * left
            if (w < labelWidths[i]) { frozen[i] = true; widths[i] = labelWidths[i]; changed = true }
        }
        if (!changed) {
            for (i in 0 until n) if (!frozen[i]) widths[i] = weights[i] / total * left
            break
        }
    }
    return MixPlan(MixLayout.Inline, widths.toList())
}

/** Under the ring: "Civil 12.5 · Criminal 8 · 20 of 25 read". */
internal fun tradeSummary(s: HomeSpecialty): String = "Civil ${scoreText(s.civil)} · Criminal ${scoreText(s.criminal)} · ${s.read} of ${s.total} read"

/** The muted line below the summary: the forming note, or the confidence when it is not high; null when there is nothing to say. */
internal fun tradeNote(s: HomeSpecialty): String? = when {
    s.forming -> "${s.tradeMessage.ifBlank { "Your practice mix is forming" }}: a trade shows from 10 cases read."
    s.confidence.isNotBlank() && s.confidence != "high" -> s.confidence.replaceFirstChar { it.uppercase() } + " confidence"
    else -> null
}

/** The centre's second line: the band, or a word that nothing is read yet. */
internal fun bandText(s: HomeSpecialty): String = if (s.read > 0) s.bandLabel else "No case read yet"

/** The ring is one element for a screen reader. */
internal fun ringDescription(s: HomeSpecialty): String = "Specialty index ${indexSign(s.index)}, ${s.bandLabel}, ${s.confidence} confidence"
