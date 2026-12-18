package com.legumlex.client.feature.board

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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

/** The bell's badge: unread alerts plus the cases that Need Your Eye. */
fun bellCount(unread: Int, eye: Int): Int = unread.coerceAtLeast(0) + eye.coerceAtLeast(0)

@Composable
internal fun SaturationCard(w: HomeWeek, today: String, modifier: Modifier = Modifier) {
    // REQ-119: a light card (ink text on the card surface); today's bar stays gold.
    val onInk = Lex.colors.foreground
    val muted = Lex.colors.mutedForeground
    val busy = busiestDay(w.days)
    val smax = w.days.maxOfOrNull { minOf(120, dayPercent(it.listed, w.capacity)) } ?: 1
    val pct = weekPercent(w.days, w.capacity, today)
    fun full(d: String) = runCatching { LocalDate.parse(d).dayOfWeek.getDisplayName(TextStyle.FULL, Locale.ENGLISH) }.getOrDefault(d)
    Column(modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Lex.colors.card).border(1.dp, Lex.colors.border, RoundedCornerShape(12.dp)).padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Cause-List Saturation", fontSize = 14.sp, lineHeight = 20.sp, color = onInk.copy(alpha = 0.7f))
        Text("$pct%", fontFamily = Display, fontWeight = FontWeight.Bold, fontSize = 36.sp, lineHeight = 40.sp, color = onInk)
        Text(busy?.let { "Busiest: ${full(it.date)}, ${dayPercent(it.listed, w.capacity)}%" } ?: "Nothing Listed This Week", fontSize = 12.sp, lineHeight = 16.sp, color = muted)
        Row(Modifier.fillMaxWidth().height(120.dp).padding(top = 8.dp).clearAndSetSemantics { contentDescription = "Cause-list saturation by day this week" }, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            w.days.forEach { d ->
                val p = dayPercent(d.listed, w.capacity)
                val cur = d.date == today
                Column(Modifier.weight(1f).fillMaxHeight().semantics(mergeDescendants = true) { contentDescription = "${full(d.date)}: $p%, ${d.listed} listed" }, horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.BottomCenter) {
                        Box(Modifier.fillMaxWidth().fillMaxHeight(barFraction(p, smax)).clip(RoundedCornerShape(4.dp)).background(if (cur) CounselGold else onInk.copy(alpha = 0.25f)))
                    }
                    Text(d.day.take(1), fontSize = 11.sp, lineHeight = 16.sp, fontWeight = if (cur) FontWeight.Bold else FontWeight.Normal, color = if (cur) onInk else muted)
                }
            }
        }
    }
}
