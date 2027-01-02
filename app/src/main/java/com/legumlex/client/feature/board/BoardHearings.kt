package com.legumlex.client.feature.board

import androidx.compose.foundation.border
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.graphics.Color
import kotlinx.coroutines.delay
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Event
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.Gavel
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Task
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.legumlex.client.data.partyName
import com.legumlex.client.ui.components.Eyebrow
import com.legumlex.client.ui.components.LexCard
import com.legumlex.client.ui.components.LexEmpty
import com.legumlex.client.ui.theme.Lex
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

// REQ-163 B: one list of hearings for district and High Court cases, as small cards on a thread, newest first.

/** The colour of a card's status: green, red or plain ink. */
enum class HearingTone { Green, Red, Ink }

/**
 * One card: a date (null for orders without one), the bold line, the small status, and the orders of that day.
 * [upcoming] is the next hearing still to come (ink tile); [next] the row of the case's next date, which carries its mark;
 * [prefix] puts "Next Hearing · " before the status when the bold line is the purpose.
 */
data class HearingRow(
    val date: LocalDate?, val title: String, val status: String?, val tone: HearingTone, val orders: List<BoardOrder>,
    val next: Boolean = false, val upcoming: Boolean = false, val prefix: Boolean = false,
    /** The list (High Court) or "Next for X" (district). */
    val detail: String? = null,
    /** The judge, only on the first card of each run of the same judge. */
    val badge: String? = null,
) {
    /** The diary's edge: green heard, red not listed or urgent, ink the next date, grey nothing recorded. */
    val edge: Edge get() = when {
        tone == HearingTone.Red -> Edge.Red
        tone == HearingTone.Green -> Edge.Green
        next -> Edge.Ink
        else -> Edge.Grey
    }

    /** White and raised: the next hearing, or something opens. */
    val lit: Boolean get() = next || orders.isNotEmpty()
}

internal const val NEXT_HEARING = "Next Hearing"
internal const val HC_NO_LISTINGS = "The High Court shows no listings for this case yet."

/** "In 13 Days", "Tomorrow", "Today". */
internal fun daysTitle(d: LocalDate, today: LocalDate): String = daysToGo(d, today).split(' ').joinToString(" ") { w -> w.replaceFirstChar { it.uppercase() } }

/**
 * The cards. A High Court case ([hc]) joins its listings, hearing records and orders by date; a held one shows none, a case whose
 * names are hidden no orders. An order the court does not show has no icon.
 */
internal fun hearingRows(r: CaseRecord, hc: HighCourtCase?, nextDate: String?, today: LocalDate, moved: Boolean = false): List<HearingRow> {
    if (hc?.held == true) return emptyList()
    val next = BoardDates.parse(nextDate)
    val all = if (hc?.namesHidden == true) emptyList() else (r.orders + r.listings.flatMap { it.orders }).distinctBy { it.id }
    val orders = all.groupBy { BoardDates.parse(it.date) }
    val records = r.listings.groupBy { BoardDates.parse(it.date) }
    val listed = hc?.listings.orEmpty().groupBy { BoardDates.parse(it.date) }
    val dates = (records.keys + listed.keys + orders.keys + next).filterNotNull().distinct().sortedDescending()
    var judgeAbove = ""
    val rows = dates.map { d ->
        val own = orders[d].orEmpty()
        val rec = records[d].orEmpty()
        val list = listed[d].orEmpty()
        val isNext = d == next
        val passed = d.isBefore(today)
        val dropped = list.isNotEmpty() && list.all { it.dropped } && own.isEmpty() && rec.isEmpty()
        val item = list.sortedBy { it.dropped }.firstOrNull { it.item.isNotBlank() }?.item
        val purpose = if (hc != null) null else (rec.firstOrNull { it.purpose.isNotBlank() }?.purpose
            ?: r.listings.firstOrNull { isNext && BoardDates.parse(it.nextDate) == d && it.nextPurpose.isNotBlank() }?.nextPurpose)?.let(::partyName)
        val title = item?.let { "Item No. $it" } ?: purpose ?: when {
            isNext && !passed -> NEXT_HEARING
            rec.isNotEmpty() || list.isNotEmpty() || isNext -> "Hearing"
            else -> "Order"
        }
        val (status, tone) = when {
            isNext && passed -> "No New Date Yet" to HearingTone.Red
            dropped -> "Not Listed" to HearingTone.Red
            isNext -> daysTitle(d, today) to
                if (moved || java.time.temporal.ChronoUnit.DAYS.between(today, d) <= 2) HearingTone.Red else HearingTone.Ink
            passed && (own.isNotEmpty() || rec.isNotEmpty()) -> "Heard" to HearingTone.Green
            else -> "Listed" to HearingTone.Ink
        }
        val detail = if (hc != null) list.sortedBy { it.dropped }.firstOrNull { it.list.isNotBlank() }?.let { listName(it.list) }
            else rec.firstOrNull { it.nextPurpose.isNotBlank() && !sameText(it.nextPurpose, it.purpose) }?.let { "Next for ${partyName(it.nextPurpose)}" }
        val judge = if (hc != null) list.firstNotNullOfOrNull { judgeName(it.benchShown, it.bench, district = false) }
            else rec.firstNotNullOfOrNull { judgeName(it.judgeShown, it.judge, district = true) }
        val key = judge?.let(::judgeKey)
        val badge = judge.takeIf { key != judgeAbove }
        if (key != null) judgeAbove = key
        HearingRow(d, title, status, tone, own.filterNot { it.courtHides }, next = isNext, upcoming = isNext && !passed,
            prefix = isNext && !passed && purpose != null, detail = detail, badge = badge)
    }
    val undated = orders[null].orEmpty()
    return if (undated.isEmpty()) rows else rows + HearingRow(null, "Order", null, HearingTone.Ink, undated.filterNot { it.courtHides })
}

private val JUDGE_TITLE = Regex("""^\s*(ld\b|learned\b|hon['’]?ble\b|sh\b|shri\b|smt\b|ms\b|mr\b|mrs\b|justice\b)""", RegexOption.IGNORE_CASE)
private val JUDGE_TITLES = Regex("""\b(ld|learned|hon['’]?ble|sh|shri|smt|ms|mr|mrs|dr|kumari)\b|\b(the )?(chief )?justice\b""", RegexOption.IGNORE_CASE)

/** The judge a badge names: the server's [shown] (blank: none); from a server without it the [raw] words in proper case, a district one with "Ld. " where it has no title. */
internal fun judgeName(shown: String?, raw: String, district: Boolean): String? {
    if (shown != null) return shown.takeIf { it.isNotBlank() }
    if (raw.isBlank()) return null
    // partyName reads an apostrophe as O'Brien does; the court's "Hon'ble" is one word.
    val cased = partyName(raw.trim()).replace("Hon'Ble", "Hon'ble").replace("Hon’Ble", "Hon’ble")
    return if (district && !JUDGE_TITLE.containsMatchIn(cased)) "Ld. $cased" else cased
}

/** Who the judge is, without case, spaces or titles. */
internal fun judgeKey(name: String): String = JUDGE_TITLES.replace(name, "").filter { it.isLetterOrDigit() }.lowercase()

/** "URGENT" reads "Urgent List". */
internal fun listName(s: String): String = partyName(s.trim()).let { if (it.endsWith("list", ignoreCase = true)) it else "$it List" }

/**
 * The credits to say before [o] is fetched, or null to fetch at once (kept, included or free). Where the server sends no price
 * (plans off) it is the order's cost, else the counsel's order price.
 */
internal fun fetchAsk(o: BoardOrder, orderCost: Int?): Int? {
    if (o.fetched) return null
    o.price?.let { p -> return p.credits.takeIf { !p.included && it > 0 } }
    return o.cost.takeIf { it > 0 } ?: orderCost?.takeIf { it > 0 }
}

/** REQ-178: the confirm's title and button: a held order is opened, not fetched from the court. */
internal fun orderQuestion(o: BoardOrder): Pair<String, String> = if (o.held) "Open This Order?" to "Open" else "Fetch This Order?" to "Fetch"

/** The price an alert's order shows on its card ("Included", "9 Credits"); null once it is paid for, or with no price to say. */
internal fun orderPriceLine(o: BoardOrder, orderCost: Int?): String? =
    if (o.fetched) null else o.price?.label?.takeIf { it.isNotBlank() } ?: fetchAsk(o, orderCost)?.let(::creditsTitle)

/** Fetch Again is offered on a kept copy, and not where its price is nothing (the web's rule: it would bring nothing new). */
internal fun offerAgain(o: BoardOrder): Boolean = o.fetched && o.price?.credits != 0

private val SPOKEN_DATE = DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.ENGLISH)

/** What a screen reader says for a card: date, bold line, status. */
internal fun hearingSpeech(row: HearingRow, mark: Sym?): String = listOfNotNull(
    row.date?.format(SPOKEN_DATE) ?: "No Date", row.title, NEXT_HEARING.takeIf { row.prefix }, row.status, row.detail, mark?.label?.takeIf { row.next },
).joinToString(", ")

private val EDGE_W = 4.dp
private val DATE_W = 58.dp

/** An order on a junior's or clerk's page: only a kept copy, only with the orders right, and shown as kept (it opens, nothing else). */
internal fun readOnlyOrder(o: BoardOrder, mayOpen: Boolean): BoardOrder? = if (!mayOpen || !(o.fetched || o.held)) null else if (o.fetched) o else o.copy(state = "on_file")

/**
 * The hearings of the case page: the cards, then what needs saying: the High Court's own line for a held, hidden or empty case, the
 * approval wait, and the empty states with Update From Court Now where a read would load something.
 */
@Composable
internal fun HearingsSection(
    r: CaseRecord, hc: HighCourtCase?, hasCnr: Boolean, readLabel: String, onRead: (() -> Unit)?, enabled: Boolean,
    onOpen: (BoardOrder) -> Unit, onGet: (BoardOrder) -> Unit, onAgain: (BoardOrder) -> Unit, fetchingId: Int? = null,
    nextDate: String? = null, mark: Sym? = null, moved: Boolean = false, disposed: Boolean = false,
    target: Int = 0, orderCost: Int? = null,
    /** REQ-184: a junior's or clerk's page: the orders as they may see them (null: no symbol), and nothing to fetch or read. */
    readOnly: ((BoardOrder) -> BoardOrder?)? = null,
) {
    val all = hearingRows(r, hc, nextDate, BoardDates.today(), moved)
    val rows = if (readOnly == null) all
        else all.map { it.copy(orders = it.orders.mapNotNull(readOnly)) }.filter { it.date != null || it.orders.isNotEmpty() }
    val pending = readOnly == null && awaitingApproval()
    Eyebrow("Hearings", Modifier.padding(top = 4.dp))
    val say = hc?.say?.takeIf { hc.held || hc.namesHidden || rows.isEmpty() }
    say?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = Lex.colors.secondaryForeground) }
    if (rows.isNotEmpty()) {
        val thread = Lex.colors.border
        Column(
            Modifier.fillMaxWidth().hearingThread(thread),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            rows.forEach { row ->
                row.badge?.let { JudgeBadge(it) }
                HearingCard(row, mark, enabled, fetchingId, pending, onOpen, onGet, onAgain, row.orders.firstOrNull { it.id == target }, orderCost)
            }
        }
    }
    if (pending && rows.any { row -> row.orders.any { !it.fetched } }) AwaitingApproval()
    if (hc == null && readOnly != null) {
        if (rows.isEmpty()) LexCard { LexEmpty("No Hearings Yet", "No hearing is listed for this case yet.", icon = Icons.Outlined.Event) }
    } else if (hc == null) {
        if (r.listings.isEmpty() && r.orders.isEmpty()) {
            val text = hearingsEmpty(hasCnr, r.loaded, shown = rows.isNotEmpty(), awaited = !disposed && nextDate.isNullOrBlank())
            RecordEmptyCard(text, Icons.Outlined.Event, r, hasCnr, readLabel, onRead)
        }
    } else if (rows.isEmpty() && say == null) LexCard { LexEmpty("No Hearings Yet", HC_NO_LISTINGS, icon = Icons.Outlined.Event) }
}

/** The line behind the date column. Shared with the resume of an application (REQ-184). */
internal fun Modifier.hearingThread(color: Color, dateWidth: Dp = DATE_W) = drawBehind {
    val x = (EDGE_W + dateWidth / 2).toPx()
    drawLine(color, Offset(x, 0f), Offset(x, size.height), 2.dp.toPx())
}

/** A card of the thread: its ground, the status edge and the rule after the date column. */
internal fun Modifier.hearingBody(ground: Color, edge: Color, rule: Color, dateWidth: Dp = DATE_W) = background(ground)
    .drawBehind {
        drawRect(edge, size = Size(EDGE_W.toPx(), size.height))
        val x = (EDGE_W + dateWidth).toPx()
        drawLine(rule, Offset(x, 0f), Offset(x, size.height), 1.dp.toPx())
    }
    .heightIn(min = 66.dp).padding(start = EDGE_W, end = 4.dp)

/** The date column: a large [big], a small [small] under it, and a third line. */
@Composable
internal fun ThreadDate(big: String, small: String?, third: String?, ink: Color, width: Dp = DATE_W) {
    Column(Modifier.width(width).padding(vertical = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(big, fontSize = 19.sp, lineHeight = 20.sp, fontWeight = FontWeight.Bold, color = ink)
        small?.let { Text(it, fontSize = 11.sp, lineHeight = 13.sp, fontWeight = FontWeight.SemiBold, color = ink) }
        third?.let { Text(it, fontSize = 11.sp, lineHeight = 13.sp, color = Lex.colors.secondaryForeground) }
    }
}

/** The judge, on the thread, where the judge changes. */
@Composable
private fun JudgeBadge(judge: String) {
    Row(
        Modifier.padding(start = 20.dp).clip(RoundedCornerShape(14.dp)).background(Lex.colors.muted).padding(start = 8.dp, end = 12.dp, top = 4.dp, bottom = 4.dp)
            .clearAndSetSemantics { contentDescription = "Judge: $judge" },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Outlined.Gavel, null, tint = Lex.colors.foreground, modifier = Modifier.size(15.dp))
        Spacer(Modifier.width(7.dp))
        Text(judge, fontSize = 12.5.sp, lineHeight = 18.sp, fontWeight = FontWeight.SemiBold, color = Lex.colors.foreground,
            maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** One hearing, drawn as the diary's card: the status edge, the date column, a rule, the words, and the orders plain at the right. */
@OptIn(ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)
@Composable
private fun HearingCard(
    row: HearingRow, mark: Sym?, enabled: Boolean, fetchingId: Int?, pending: Boolean,
    onOpen: (BoardOrder) -> Unit, onGet: (BoardOrder) -> Unit, onAgain: (BoardOrder) -> Unit,
    /** REQ-178: the alert's order, when it is one of this card's: scrolled to, marked for a moment, its price said. */
    target: BoardOrder? = null, orderCost: Int? = null,
) {
    val lit = row.lit
    val view = remember { BringIntoViewRequester() }
    // Saved, so coming back from the viewer does not scroll or mark again.
    var shownOnce by rememberSaveable { mutableStateOf(false) }
    var marked by remember { mutableStateOf(false) }
    LaunchedEffect(target?.id) {
        if (target == null || shownOnce) return@LaunchedEffect
        marked = true
        delay(100) // the card is placed first, else there is nothing to scroll to
        view.bringIntoView()
        delay(2_500)
        marked = false
        shownOnce = true
    }
    val markColor = Lex.colors.foreground
    val ink = if (lit) Lex.colors.foreground else Lex.colors.mutedForeground
    val statusColor = when (row.tone) {
        HearingTone.Green -> Lex.colors.success.solid
        HearingTone.Red -> Lex.colors.danger.solid
        HearingTone.Ink -> ink
    }
    val edge = edgeColor(row.edge)
    val rule = Lex.colors.border
    Row(
        Modifier.fillMaxWidth().bringIntoViewRequester(view).clip(RoundedCornerShape(8.dp))
            .border(2.dp, if (marked) markColor else Color.Transparent, RoundedCornerShape(8.dp))
            .hearingBody(if (lit) Lex.colors.card else lerp(Lex.colors.card, Lex.colors.background, 0.6f), edge, rule),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(Modifier.weight(1f).clearAndSetSemantics { contentDescription = hearingSpeech(row, mark) }, verticalAlignment = Alignment.CenterVertically) {
            val dateInk = if (row.tone == HearingTone.Red && row.upcoming) Lex.colors.danger.solid else ink
            ThreadDate(row.date?.dayOfMonth?.toString()?.padStart(2, '0') ?: "-",
                row.date?.month?.getDisplayName(java.time.format.TextStyle.SHORT, Locale.ENGLISH)?.uppercase(), row.date?.let { "${it.year}" }, dateInk)
            Column(Modifier.weight(1f).padding(horizontal = 11.dp, vertical = 4.dp)) {
                Text(row.title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, color = ink)
                target?.let { orderPriceLine(it, orderCost) }?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold, color = Lex.colors.foreground)
                }
                row.status?.let { status ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        val line = buildAnnotatedString {
                            if (row.prefix) append("$NEXT_HEARING · ")
                            withStyle(SpanStyle(color = statusColor, fontWeight = FontWeight.SemiBold)) { append(status) }
                            row.detail?.let { append(" · $it") }
                        }
                        Text(line, style = MaterialTheme.typography.bodySmall, color = Lex.colors.mutedForeground, maxLines = 1,
                            overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                        if (row.next) mark?.let { Spacer(Modifier.width(6.dp)); SymbolIcon(it, 14.dp) }
                    }
                }
            }
        }
        // A copy not yet fetched waits for the approval: no icon, the section says why.
        val shown = row.orders.filter { !(pending && !it.fetched) }
        if (shown.isNotEmpty()) FlowRow(maxItemsInEachRow = 2) {
            shown.forEach { o -> OrderIcon(o, enabled, o.id == fetchingId, onOpen, onGet, onAgain) }
        }
    }
}

/** An order: a green document opens the kept copy, an arrow fetches, a lock is a sealed copy. 48dp touched. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun OrderIcon(
    o: BoardOrder, enabled: Boolean, busy: Boolean,
    onOpen: (BoardOrder) -> Unit, onGet: (BoardOrder) -> Unit, onAgain: (BoardOrder) -> Unit,
) {
    val icon = when (orderMark(o)) {
        Sym.OrderKept -> Icons.Outlined.Task
        Sym.OrderSealed -> Icons.Outlined.Lock
        else -> Icons.Outlined.FileDownload
    }
    val tint = if (orderMark(o) == Sym.OrderKept) Lex.colors.success.solid else Lex.colors.foreground
    val again = offerAgain(o) && enabled
    Box(
        Modifier.size(48.dp).combinedClickable(
            enabled = !busy && (enabled || o.fetched), role = Role.Button,
            // REQ-051 D4: a long press on a kept copy offers Fetch Again From Court.
            onLongClickLabel = if (again) "Fetch Again From Court" else null,
            onLongClick = if (again) ({ onAgain(o) }) else null,
        ) { if (o.fetched) onOpen(o) else onGet(o) }
            .semantics { contentDescription = if (busy) "Getting " + orderLabel(o) else orderHint(o) },
        contentAlignment = Alignment.Center,
    ) {
        if (busy) CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp, color = tint)
        else Icon(icon, null, tint = tint, modifier = Modifier.size(19.dp))
    }
}
