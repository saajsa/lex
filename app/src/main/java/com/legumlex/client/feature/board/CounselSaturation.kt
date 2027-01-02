package com.legumlex.client.feature.board

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.legumlex.client.ui.theme.Display
import com.legumlex.client.ui.theme.Lex
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale

// REQ-110: the web's Cause-List Saturation card, by day for this week. Percents are pure so they can be tested.

/** The percent of a day's capacity that [listed] fills, capped at 120 as the web caps its bars; 0 without a capacity. */
fun dayPercent(listed: Int, capacity: Int): Int = if (capacity <= 0) 0 else minOf(120, Math.round(listed * 100f / capacity))

/** A bar's share of the bar area, as the web scales it: the fullest day (capped at 120) fills it, a quiet day keeps a 3% stub. */
fun barFraction(p: Int, smax: Int): Float = (minOf(120, p).toFloat() / maxOf(1, smax)).coerceAtLeast(0.03f)

/** The web's Board_score::working_day: Monday to Friday, and the 1st, 3rd and 5th Saturdays of the month; never a Sunday. */
fun workingDay(date: String): Boolean {
    val d = LocalDate.parse(date)
    return d.dayOfWeek.value <= 5 || (d.dayOfWeek.value == 6 && ((d.dayOfMonth + 6) / 7) in setOf(1, 3, 5))
}

/** This week's percent: listings from Monday to [today] over capacity times the working days so far, capped at 120. */
fun weekPercent(days: List<WeekDay>, capacity: Int, today: String): Int {
    val sofar = days.filter { it.date <= today }
    val wd = sofar.count { workingDay(it.date) }
    if (capacity <= 0 || wd == 0) return 0
    return dayPercent(sofar.sumOf { it.listed }, capacity * wd)
}

/** The busiest day of the week (the earliest on a tie), or null when nothing is listed. */
fun busiestDay(days: List<WeekDay>): WeekDay? = days.filter { it.listed > 0 }.maxByOrNull { it.listed }

/** Fritsch-Carlson tangents for evenly spaced [y] (one unit apart): the curve through them never overshoots the data. */
fun monotoneSlopes(y: List<Float>): FloatArray {
    val n = y.size
    if (n < 2) return FloatArray(n)
    val d = FloatArray(n - 1) { y[it + 1] - y[it] }
    val m = FloatArray(n) { k -> when (k) { 0 -> d[0]; n - 1 -> d[n - 2]; else -> if (d[k - 1] * d[k] <= 0f) 0f else (d[k - 1] + d[k]) / 2f } }
    for (k in 0 until n - 1) {
        if (d[k] == 0f) { m[k] = 0f; m[k + 1] = 0f; continue }
        val a = m[k] / d[k]; val b = m[k + 1] / d[k]; val r = a * a + b * b
        if (r > 9f) { val t = 3f / Math.sqrt(r.toDouble()).toFloat(); m[k] = t * a * d[k]; m[k + 1] = t * b * d[k] }
    }
    return m
}

/** The bell's badge: unread alerts plus the cases that Need Your Eye. */
fun bellCount(unread: Int, eye: Int): Int = unread.coerceAtLeast(0) + eye.coerceAtLeast(0)

@Composable
internal fun SaturationCard(w: HomeWeek, today: String, modifier: Modifier = Modifier) {
    // REQ-119 A1: on the dark panel, a smooth line by day; muted grid and labels, today's point in gold.
    val onInk = Color(0xFFFAFAFA)
    val muted = onInk.copy(alpha = 0.55f)
    val busy = busiestDay(w.days)
    val smax = w.days.maxOfOrNull { minOf(120, dayPercent(it.listed, w.capacity)) } ?: 1
    val pct = weekPercent(w.days, w.capacity, today)
    val fracs = w.days.map { barFraction(dayPercent(it.listed, w.capacity), smax) }
    val at = w.days.indexOfFirst { it.date == today }
    fun full(d: String) = runCatching { LocalDate.parse(d).dayOfWeek.getDisplayName(TextStyle.FULL, Locale.ENGLISH) }.getOrDefault(d)
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Cause-List Saturation", fontSize = 14.sp, lineHeight = 20.sp, color = onInk.copy(alpha = 0.75f))
        Text("$pct%", fontFamily = Display, fontWeight = FontWeight.Bold, fontSize = 36.sp, lineHeight = 40.sp, color = onInk)
        Text(busy?.let { "Busiest: ${full(it.date)}, ${dayPercent(it.listed, w.capacity)}%" } ?: w.days.sumOf { it.notConfirmed }.let { n -> if (n > 0) notConfirmedText(n) else "Nothing Listed This Week" }, fontSize = 12.sp, lineHeight = 16.sp, color = muted)
        WeekCurve(
            fracs, at,
            w.days.map { d ->
                val p = dayPercent(d.listed, w.capacity)
                d.day.take(1) to "${full(d.date)}: $p%, ${d.listed} listed" + if (d.notConfirmed > 0) ", ${notConfirmedText(d.notConfirmed)}" else ""
            },
        )
    }
}

/** A smooth line by day on the dark panel, [at] (today) in gold; each label is the day's letter and what a screen reader says of it. */
@Composable
internal fun WeekCurve(fracs: List<Float>, at: Int, labels: List<Pair<String, String>>) {
    val onInk = Color(0xFFFAFAFA)
    val muted = onInk.copy(alpha = 0.55f)
    if (fracs.isNotEmpty()) Canvas(Modifier.fillMaxWidth().height(110.dp).padding(top = 8.dp).clearAndSetSemantics { }) {
        val n = fracs.size; val top = 8.dp.toPx(); val h = size.height - top
        for (g in 0..3) { val y = top + h * g / 3f; drawLine(onInk.copy(alpha = 0.1f), Offset(0f, y), Offset(size.width, y), 1.dp.toPx()) }
        // Points sit at the centre of each day's column, under its label.
        val pts = fracs.mapIndexed { i, f -> Offset((i + 0.5f) * size.width / n, top + h * (1f - f)) }
        val m = monotoneSlopes(fracs); val dx = size.width / n
        val path = Path().apply {
            moveTo(pts[0].x, pts[0].y)
            // Monotone cubic: control handles a third of a day out along each point's slope (fraction per day, y grows down).
            for (i in 1 until n) { val a = pts[i - 1]; val b = pts[i]; cubicTo(a.x + dx / 3f, a.y - m[i - 1] * h / 3f, b.x - dx / 3f, b.y + m[i] * h / 3f, b.x, b.y) }
        }
        drawPath(path, onInk.copy(alpha = 0.85f), style = Stroke(2.dp.toPx(), cap = StrokeCap.Round))
        pts.getOrNull(at)?.let {
            drawLine(CounselGold.copy(alpha = 0.4f), Offset(it.x, top), Offset(it.x, size.height), 1.dp.toPx())
            drawCircle(Color(0xFF18181B), 7.dp.toPx(), it); drawCircle(CounselGold, 5.dp.toPx(), it)
        }
    }
    Row(Modifier.fillMaxWidth()) {
        labels.forEachIndexed { i, (letter, says) ->
            val cur = i == at
            Text(letter, fontSize = 11.sp, lineHeight = 16.sp, fontWeight = if (cur) FontWeight.Bold else FontWeight.Normal, color = if (cur) CounselGold else muted, textAlign = TextAlign.Center,
                modifier = Modifier.weight(1f).semantics { contentDescription = says })
        }
    }
}
