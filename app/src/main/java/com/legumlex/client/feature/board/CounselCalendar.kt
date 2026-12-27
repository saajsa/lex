package com.legumlex.client.feature.board

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.EventAvailable
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.animation.togetherWith
import kotlinx.coroutines.launch
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.text.appendInlineContent
import com.legumlex.client.ui.theme.Display
import com.legumlex.client.ui.theme.Lex
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

// -----------------------------------------------------------------------------
// The Calendar (REQ-008 round 4, canvas 6a; it was Today): months across the top, a week with the chosen
// day as a black pill and a dot where cases are listed, then a black sheet with the day and its cases as
// a timeline. The week is Sunday to Saturday; a swipe moves it by a week.
// -----------------------------------------------------------------------------

internal val SheetBlack = Color(0xFF111110)
private val SheetMuted = Color(0xFFA3A19A)
private val SheetSoft = Color(0xFFD6D4CF)
private val SheetLine = Color(0xFF3A3936)
private val EyeRed = Color(0xFFA3261B)

/** The Sunday on or before a date (the week starts on Sunday, as the canvas has it). */
internal fun weekStart(d: LocalDate): LocalDate = d.minusDays((d.dayOfWeek.value % 7).toLong())

/** The seven days of the week a date is in, Sunday first. */
internal fun weekDays(d: LocalDate): List<LocalDate> = weekStart(d).let { s -> (0 until 7).map { s.plusDays(it.toLong()) } }

/** A swipe moves the chosen day by a week, so the black pill stays on the same weekday. */
internal fun shiftWeek(d: LocalDate, weeks: Int): LocalDate = d.plusWeeks(weeks.toLong())

private fun monthName(d: LocalDate) = d.month.getDisplayName(TextStyle.FULL, Locale.ENGLISH)

/** The month before, the month of the date, the month after, by name ("October", "November", "December"). */
internal fun monthsAround(d: LocalDate): Triple<String, String, String> =
    Triple(monthName(d.minusMonths(1)), monthName(d), monthName(d.plusMonths(1)))

/** "Today", or "Monday, 9 Nov": the sheet's heading. */
internal fun sheetHeading(d: LocalDate, today: LocalDate): String =
    if (d == today) "Today" else d.format(DateTimeFormatter.ofPattern("EEEE, d MMM", Locale.ENGLISH))

private fun plural(n: Int, one: String, many: String) = if (n == 1) one else many

internal fun listedText(n: Int): String = "${creditsText(n)} ${plural(n, "case", "cases")} listed"

/** REQ-149: cases on a withdrawn date are counted apart from the listed ones. */
internal fun notConfirmedText(n: Int): String = "${creditsText(n)} not confirmed by the court"

/** "3 cases · eCourts checked 7:05 AM": the checked time only on today. */
internal fun daySubline(count: Int, isToday: Boolean, checked: String?, notConfirmed: Int = 0): String = listOfNotNull(
    "${creditsText(count)} ${plural(count, "case", "cases")}".takeIf { count > 0 || notConfirmed == 0 },
    notConfirmed.takeIf { it > 0 }?.let(::notConfirmedText),
    "eCourts checked $checked".takeIf { isToday && checked != null },
).joinToString(" · ")

/** The slim line under the day's cases. */
internal fun eyeText(n: Int): String = if (n == 1) "1 date needs your eye" else "${creditsText(n)} dates need your eye"

/** board/days: the number listed (or [key] "not_confirmed") on each date, zeros included. */
internal fun parseDays(d: Map<String, Any?>, key: String = "listed"): Map<String, Int> =
    d["days"].list().associate { it["date"].str() to it[key].int() }

/** The two parties of a case: the petitioner and respondent when the server names both, else the title split at "v." / "vs" / "v/s". */
internal fun parties(c: BoardCase): Pair<String, String>? = partiesOf(c.petitioner, c.respondent, c.title)

/** The server's short cause title split at its "v." / "vs" / "v/s"; the full petitioner and respondent (every party) only when the title has no versus. */
internal fun partiesOf(petitioner: String, respondent: String, title: String): Pair<String, String>? =
    Regex("""^(.+?)\s+(?:v\.?|vs\.?|v/s)\s+(.+)$""", RegexOption.IGNORE_CASE).find(title.trim())?.let { it.groupValues[1].trim() to it.groupValues[2].trim() }
        ?: if (petitioner.isNotBlank() && respondent.isNotBlank()) petitioner.trim() to respondent.trim() else null

/** The first day of the month [months] away from [d]'s: where a tap on a neighbouring month name goes. */
internal fun monthJump(d: LocalDate, months: Int): LocalDate = d.withDayOfMonth(1).plusMonths(months.toLong())

/** Which way the day moved: 1 forward, -1 back, 0 the same day. */
internal fun dayDirection(from: LocalDate?, to: LocalDate): Int = when { from == null || from == to -> 0; to.isAfter(from) -> 1; else -> -1 }

/** How far a released week has to travel to turn: 22% of its width, or a flick faster than [FLICK_DP_PER_S]. */
internal fun weekTurns(dragPx: Float, widthPx: Float, velocityPx: Float, density: Float): Int = when {
    widthPx <= 0f -> 0
    kotlin.math.abs(dragPx) > widthPx * 0.22f || kotlin.math.abs(velocityPx) > FLICK_DP_PER_S * density -> if (dragPx < 0f || (dragPx == 0f && velocityPx < 0f)) 1 else -1
    else -> 0
}
internal const val FLICK_DP_PER_S = 450f

/** What a released (or cancelled) swipe of the week does. */
internal enum class WeekRelease { Turn, SpringBack, Ignore }

/** One turn of the week at a time: a swipe that ends while the week is turning is dropped, and the row is always ready again afterwards. */
internal class WeekTurner {
    var turning = false
        private set

    /** [dir] is [weekTurns]'s answer, 0 for a cancelled swipe. Turn takes the row at once; [turn] must follow. */
    fun release(dir: Int): WeekRelease = when {
        turning -> WeekRelease.Ignore
        dir == 0 -> WeekRelease.SpringBack
        else -> { turning = true; WeekRelease.Turn }
    }

    /** Runs the turn's steps; the row is ready again even when they are cut short. */
    suspend fun turn(steps: suspend () -> Unit) { try { steps() } finally { turning = false } }
}

internal val WeekEase = androidx.compose.animation.core.CubicBezierEasing(0.2f, 0.8f, 0.2f, 1f)

/**
 * The months across the top: the month of the chosen day in bold, its neighbours faded (owner, 20 Dec 2026: the names slide along as the
 * month changes). Tap the bold month for the picker; tap a neighbour to go to its first day.
 */
@Composable
internal fun MonthsRow(date: LocalDate, onPick: () -> Unit, onJump: ((LocalDate) -> Unit)? = null) {
    val ym = java.time.YearMonth.from(date)
    val still = rememberReducedMotion()
    androidx.compose.animation.AnimatedContent(
        targetState = ym, label = "months",
        transitionSpec = {
            val dir = if (targetState.isAfter(initialState)) 1 else -1
            if (still) androidx.compose.animation.fadeIn(androidx.compose.animation.core.snap()) togetherWith androidx.compose.animation.fadeOut(androidx.compose.animation.core.snap())
            else (androidx.compose.animation.slideInHorizontally(androidx.compose.animation.core.tween(420, easing = WeekEase)) { w -> dir * w / 3 } + androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(300))) togetherWith
                (androidx.compose.animation.slideOutHorizontally(androidx.compose.animation.core.tween(420, easing = WeekEase)) { w -> -dir * w / 3 } + androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(200)))
        },
    ) { m ->
        val d = m.atDay(1)
        val (prev, cur, next) = monthsAround(d)
        Row(Modifier.fillMaxWidth().padding(top = 10.dp), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(18.dp)) {
            val faded = Modifier.alignByBaseline().offset(x = (-28).dp)
            Text(prev, fontFamily = Display, fontWeight = FontWeight.Medium, fontSize = 26.sp, color = Color(0xFFC9C6BF), maxLines = 1, softWrap = false,
                modifier = faded.clickable(enabled = onJump != null, onClickLabel = "Go To $prev") { onJump?.invoke(monthJump(date, -1)) })
            Text(cur, fontFamily = Display, fontWeight = FontWeight.Bold, fontSize = 34.sp, color = Lex.colors.foreground, maxLines = 1, softWrap = false,
                modifier = faded.clickable(onClickLabel = "Choose A Date", onClick = onPick))
            Text(next, fontFamily = Display, fontWeight = FontWeight.Medium, fontSize = 26.sp, color = Color(0xFFC9C6BF), maxLines = 1, softWrap = false,
                modifier = faded.clickable(enabled = onJump != null, onClickLabel = "Go To $next") { onJump?.invoke(monthJump(date, 1)) })
        }
    }
}

/**
 * The week (owner, 20 Dec 2026): it follows the finger, with the weeks either side in view, and on release either turns to the next week
 * or springs back; a tap picks a date. Letters, dates, the chosen day as a black pill, a dot under each day that has cases.
 */
@Composable
internal fun WeekRow(selected: LocalDate, today: LocalDate, counts: Map<String, Int>, onPick: (LocalDate) -> Unit, onSwipe: (Int) -> Unit, marked: Map<String, Int> = emptyMap()) {
    val still = rememberReducedMotion()
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val shift = remember { androidx.compose.animation.core.Animatable(0f) }
    var widthPx by remember { mutableStateOf(0f) }
    val turner = remember { WeekTurner() }
    val currentSelected by androidx.compose.runtime.rememberUpdatedState(selected)
    val currentSwipe by androidx.compose.runtime.rememberUpdatedState(onSwipe)
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(Modifier.fillMaxWidth()) {
            listOf("S", "M", "T", "W", "T", "F", "S").forEach {
                Text(it, modifier = Modifier.weight(1f), textAlign = TextAlign.Center, fontSize = 11.sp, color = Lex.colors.mutedForeground)
            }
        }
        Box(
            Modifier.fillMaxWidth().height(58.dp).clipToBounds()
                .onSizeChanged { widthPx = it.width.toFloat() }
                .pointerInput(Unit) {
                    val tracker = androidx.compose.ui.input.pointer.util.VelocityTracker()
                    fun release(dir: Int) {
                        when (turner.release(dir)) {
                            WeekRelease.Ignore -> Unit
                            WeekRelease.SpringBack -> scope.launch { shift.animateTo(0f, androidx.compose.animation.core.tween(300, easing = WeekEase)) }
                            WeekRelease.Turn -> scope.launch {
                                turner.turn {
                                    if (!still) shift.animateTo(-dir * widthPx, androidx.compose.animation.core.tween(380, easing = WeekEase))
                                    currentSwipe(dir); shift.snapTo(0f)
                                }
                            }
                        }
                    }
                    detectHorizontalDragGestures(
                        onDragStart = { tracker.resetTracking() },
                        onDragEnd = { release(weekTurns(shift.value, widthPx, tracker.calculateVelocity().x, density)) },
                        onDragCancel = { release(0) },
                    ) { change, amount ->
                        tracker.addPosition(change.uptimeMillis, change.position)
                        if (!turner.turning) scope.launch { shift.snapTo((shift.value + amount).coerceIn(-widthPx, widthPx)) }
                    }
                },
        ) {
            // Three weeks side by side: the one before, the chosen one, the one after; the row slides between them.
            listOf(-1, 0, 1).forEach { k ->
                val wk = shiftWeek(currentSelected, k)
                WeekDays(wk, selected = if (k == 0) selected else null, today = today, counts = counts, marked = marked, onPick = onPick,
                    modifier = Modifier.fillMaxWidth().graphicsLayer { translationX = k * widthPx + shift.value })
            }
        }
    }
}

@Composable
private fun WeekDays(any: LocalDate, selected: LocalDate?, today: LocalDate, counts: Map<String, Int>, marked: Map<String, Int>, onPick: (LocalDate) -> Unit, modifier: Modifier) {
    Row(modifier.height(58.dp), verticalAlignment = Alignment.Top) {
        weekDays(any).forEach { d ->
            val on = d == selected
            val listed = (counts[BoardDates.api(d)] ?: 0) > 0
            Column(
                Modifier.weight(1f).clickable { onPick(d) },
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (on) Column(
                    Modifier.size(width = 38.dp, height = 54.dp).clip(RoundedCornerShape(8.dp)).background(Color(0xFF1D1D1B)),
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
                ) {
                    Text(if (d == today) "TODAY" else d.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.ENGLISH).uppercase(), fontSize = 8.5.sp, letterSpacing = 0.8.sp, color = Color.White, maxLines = 1, softWrap = false)
                    Text(d.dayOfMonth.toString(), fontWeight = FontWeight.SemiBold, fontSize = 16.sp, color = Color.White)
                } else {
                    Text(
                        d.dayOfMonth.toString(), fontWeight = FontWeight.Medium, fontSize = 16.sp, modifier = Modifier.padding(top = 14.dp),
                        color = if (d == today) Lex.colors.foreground else if (listed) Lex.colors.foreground else Lex.colors.mutedForeground,
                    )
                    // REQ-149: a ring where the day holds only cases the court has not confirmed.
                    val ring = !listed && (marked[BoardDates.api(d)] ?: 0) > 0
                    Box(Modifier.size(if (ring) 7.dp else 5.dp).clip(CircleShape).background(if (listed) Color(0xFF1D1D1B) else Color.Transparent)
                        .then(if (ring) Modifier.border(1.dp, Color(0xFF1D1D1B), CircleShape) else Modifier))
                }
            }
        }
    }
}

/**
 * The day's content slides in from the side the day moved to (owner, 20 Dec 2026), 40 dp and a fade over 320 ms; still under reduced motion.
 * Put it on the content that shows the chosen day, not on its sheet.
 */
@Composable
internal fun Modifier.daySlide(day: LocalDate): Modifier {
    val still = rememberReducedMotion()
    var last by remember { mutableStateOf<LocalDate?>(null) }
    val a = remember { androidx.compose.animation.core.Animatable(1f) }
    var dir by remember { mutableStateOf(0) }
    androidx.compose.runtime.LaunchedEffect(day) {
        dir = dayDirection(last, day); last = day
        if (dir != 0 && !still) { a.snapTo(0f); a.animateTo(1f, androidx.compose.animation.core.tween(320, easing = WeekEase)) }
    }
    return this.graphicsLayer { alpha = 0.2f + 0.8f * a.value; translationX = dir * (1f - a.value) * 40.dp.toPx() }
}

/**
 * "Petitioner vs. Respondent": "vs." in italic and a muted colour at the text's own size and weight (no box, no outline).
 * The parties come from the server's short title split at its "v." / "vs" / "v/s", else its two full names.
 */
internal fun partiesText(petitioner: String, respondent: String, title: String, fallback: String, muted: Color): AnnotatedString = buildAnnotatedString {
    val pair = partiesOf(petitioner, respondent, title)
    if (pair == null) append(title.ifBlank { fallback })
    else {
        append(pair.first); append(" ")
        pushStyle(SpanStyle(fontStyle = FontStyle.Italic, color = muted, fontWeight = FontWeight.Normal)); append("vs."); pop()
        append(" "); append(pair.second)
    }
}

/**
 * The timeline's small number line: the case number (else the CNR). When the bold title line below reads the same (REQ-051 polish), only
 * "CNR" for a CNR, or nothing for a case number, so it shows once.
 */
internal fun timelineNumberLine(c: BoardCase): String = when {
    !titleRepeatsNumber(c) -> c.heading
    c.caseNo.isBlank() -> cnrBlock(c.cnr).type
    else -> ""
}

internal fun partiesText(c: BoardCase, muted: Color): AnnotatedString =
    if (c.namesHidden) AnnotatedString(NAMES_NOT_SHOWN) else partiesText(c.petitioner, c.respondent, c.title, c.cnr, muted)

/**
 * One case on the day's timeline. The rail and the node are drawn together here so they always meet: the line runs from the
 * first node to the last without a break (each case carries it to the next one's top), and every text shares one left edge.
 * A case whose date needs the counsel's eye carries a slim red tag; it opens Alerts, where the answer is given (REQ-108).
 */
@Composable
internal fun TimelineCase(c: BoardCase, onOpen: () -> Unit, onEye: () -> Unit, first: Boolean = true, last: Boolean = true) {
    val eye = c.needsEye && c.ecourtsDate != null
    val nodeY = 10.5.dp
    Box(
        Modifier.fillMaxWidth().drawBehind {
            val x = 6.dp.toPx(); val y = nodeY.toPx()
            drawLine(Color(0xFF3A3936), Offset(x, if (first) y else 0f), Offset(x, if (last) y else size.height + 16.dp.toPx()), strokeWidth = 1.dp.toPx())
            if (eye) { drawCircle(SheetBlack, 6.5.dp.toPx(), Offset(x, y)); drawCircle(EyeRed, 4.5.dp.toPx(), Offset(x, y)) }
            else drawCircle(Color.White, 4.5.dp.toPx(), Offset(x, y))
        }.padding(start = 14.dp),
    ) {
        Column(Modifier.fillMaxWidth().clickable(onClick = onOpen), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            timelineNumberLine(c).takeIf { it.isNotEmpty() }?.let { Text(it, fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace, fontSize = 12.sp, color = SheetMuted) }
            Text(partiesText(c, Color(0xFF8A877F)), fontWeight = FontWeight.SemiBold, fontSize = 15.sp, lineHeight = 20.sp, color = Color.White)
            c.judgeShown.takeIf { it.isNotBlank() }?.let { Text(it, fontSize = 12.5.sp, fontStyle = FontStyle.Italic, color = SheetSoft) }
            c.courtShown.takeIf { it.isNotBlank() }?.let { Text(it, fontSize = 12.5.sp, color = SheetMuted) }
            (c.dateMark ?: c.unconfirmed?.let { NOT_CONFIRMED })?.let { Text(it, fontSize = 12.5.sp, color = SheetSoft) }
            if (eye) Text(
                "Needs Your Eye", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = Color.White,
                modifier = Modifier.padding(top = 4.dp).clip(RoundedCornerShape(4.dp)).background(EyeRed).clickable(onClick = onEye).padding(horizontal = 8.dp, vertical = 4.dp),
            )
        }
    }
}
