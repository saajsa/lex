package com.legumlex.client.feature.board

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Event
import androidx.compose.material.icons.outlined.FileDownload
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
 * [prefix] puts "Next Hearing · " before the status when the bold line is the purpose. [year] is set on the first card of each year.
 */
data class HearingRow(
    val date: LocalDate?, val title: String, val status: String?, val tone: HearingTone, val orders: List<BoardOrder>,
    val next: Boolean = false, val upcoming: Boolean = false, val prefix: Boolean = false, val year: Int? = null,
) {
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
    var year: Int? = null
    val rows = dates.map { d ->
        val own = orders[d].orEmpty()
        val rec = records[d].orEmpty()
        val list = listed[d].orEmpty()
        val isNext = d == next
        val passed = d.isBefore(today)
        val dropped = list.isNotEmpty() && list.all { it.dropped } && own.isEmpty() && rec.isEmpty()
        val item = list.sortedBy { it.dropped }.firstOrNull { it.item.isNotBlank() }?.item
        val purpose = if (hc != null) null else rec.firstOrNull { it.purpose.isNotBlank() }?.purpose
            ?: r.listings.firstOrNull { isNext && BoardDates.parse(it.nextDate) == d && it.nextPurpose.isNotBlank() }?.nextPurpose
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
        val label = year != d.year
        year = d.year
        HearingRow(d, title, status, tone, own.filterNot { it.courtHides }, next = isNext, upcoming = isNext && !passed,
            prefix = isNext && !passed && purpose != null, year = d.year.takeIf { label })
    }
    val undated = orders[null].orEmpty()
    return if (undated.isEmpty()) rows else rows + HearingRow(null, "Order", null, HearingTone.Ink, undated.filterNot { it.courtHides })
}

/**
 * The credits to say before [o] is fetched, or null to fetch at once (kept, included or free). Where the server sends no price
 * (plans off) it is the order's cost, else the counsel's order price.
 */
internal fun fetchAsk(o: BoardOrder, orderCost: Int?): Int? {
    if (o.fetched) return null
    o.price?.let { p -> return p.credits.takeIf { !p.included && it > 0 } }
    return o.cost.takeIf { it > 0 } ?: orderCost?.takeIf { it > 0 }
}

private val SPOKEN_DATE = DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.ENGLISH)

/** What a screen reader says for a card: date, bold line, status. */
internal fun hearingSpeech(row: HearingRow, mark: Sym?): String = listOfNotNull(
    row.date?.format(SPOKEN_DATE) ?: "No Date", row.title, NEXT_HEARING.takeIf { row.prefix }, row.status, mark?.label?.takeIf { row.next },
).joinToString(", ")

private val CARD_PAD = 10.dp
private val TILE = 40.dp

/**
 * The hearings of the case page: the cards, then what needs saying: the High Court's own line for a held, hidden or empty case, the
 * approval wait, and the empty states with Update From Court Now where a read would load something.
 */
@Composable
internal fun HearingsSection(
    r: CaseRecord, hc: HighCourtCase?, hasCnr: Boolean, readLabel: String, onRead: (() -> Unit)?, enabled: Boolean,
    onOpen: (BoardOrder) -> Unit, onGet: (BoardOrder) -> Unit, onAgain: (BoardOrder) -> Unit, fetchingId: Int? = null,
    nextDate: String? = null, mark: Sym? = null, moved: Boolean = false, disposed: Boolean = false,
) {
    val rows = hearingRows(r, hc, nextDate, BoardDates.today(), moved)
    val pending = awaitingApproval()
    Eyebrow("Hearings", Modifier.padding(top = 4.dp))
    val say = hc?.say?.takeIf { hc.held || hc.namesHidden || rows.isEmpty() }
    say?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = Lex.colors.secondaryForeground) }
    if (rows.isNotEmpty()) {
        val thread = Lex.colors.border
        Column(
            Modifier.fillMaxWidth().drawBehind {
                val x = (CARD_PAD + TILE / 2).toPx()
                drawLine(thread, Offset(x, 0f), Offset(x, size.height), 2.dp.toPx())
            },
            verticalArrangement = Arrangement.spacedBy(9.dp),
        ) {
            rows.forEach { row ->
                row.year?.let {
                    Text("$it", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, color = Lex.colors.secondaryForeground,
                        modifier = Modifier.offset(x = 14.dp).background(Lex.colors.background).padding(horizontal = 4.dp))
                }
                HearingCard(row, mark, enabled, fetchingId, pending, onOpen, onGet, onAgain)
            }
        }
    }
    if (pending && rows.any { row -> row.orders.any { !it.fetched } }) AwaitingApproval()
    if (hc == null) {
        if (r.listings.isEmpty() && r.orders.isEmpty()) {
            val text = hearingsEmpty(hasCnr, r.loaded, shown = rows.isNotEmpty(), awaited = !disposed && nextDate.isNullOrBlank())
            RecordEmptyCard(text, Icons.Outlined.Event, r, hasCnr, readLabel, onRead)
        }
    } else if (rows.isEmpty() && say == null) LexCard { LexEmpty("No Hearings Yet", HC_NO_LISTINGS, icon = Icons.Outlined.Event) }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun HearingCard(
    row: HearingRow, mark: Sym?, enabled: Boolean, fetchingId: Int?, pending: Boolean,
    onOpen: (BoardOrder) -> Unit, onGet: (BoardOrder) -> Unit, onAgain: (BoardOrder) -> Unit,
) {
    val shape = RoundedCornerShape(12.dp)
    val lit = row.lit
    val ink = if (lit) Lex.colors.foreground else Lex.colors.mutedForeground
    val statusColor = when (row.tone) {
        HearingTone.Green -> Lex.colors.success.solid
        HearingTone.Red -> Lex.colors.danger.solid
        HearingTone.Ink -> ink
    }
    Row(
        Modifier.fillMaxWidth().then(if (lit) Modifier.shadow(2.dp, shape) else Modifier).clip(shape)
            .background(if (lit) Lex.colors.card else Lex.colors.background).border(1.dp, Lex.colors.border, shape)
            .heightIn(min = 54.dp).padding(start = CARD_PAD, end = 4.dp, top = 3.dp, bottom = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(Modifier.weight(1f).clearAndSetSemantics { contentDescription = hearingSpeech(row, mark) }, verticalAlignment = Alignment.CenterVertically) {
            val tileInk = if (row.upcoming) Lex.colors.background else ink
            Column(
                Modifier.width(TILE).heightIn(min = TILE).clip(RoundedCornerShape(8.dp))
                    .background(if (row.upcoming) Lex.colors.foreground else Lex.colors.muted),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
            ) {
                Text(row.date?.dayOfMonth?.toString()?.padStart(2, '0') ?: "-", fontSize = 16.sp, lineHeight = 19.sp, fontWeight = FontWeight.Bold, color = tileInk)
                row.date?.let { Text(it.month.getDisplayName(java.time.format.TextStyle.SHORT, Locale.ENGLISH), fontSize = 11.sp, lineHeight = 13.sp, color = tileInk) }
            }
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(row.title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, color = ink)
                row.status?.let { status ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (row.prefix) Text("$NEXT_HEARING · ", style = MaterialTheme.typography.bodySmall, color = Lex.colors.mutedForeground)
                        Text(status, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold, color = statusColor)
                        if (row.next) mark?.let { Spacer(Modifier.width(6.dp)); SymbolIcon(it, 14.dp) }
                    }
                }
            }
        }
        // A copy not yet fetched waits for the approval: no icon, the section says why.
        val shown = row.orders.withIndex().filter { !(pending && !it.value.fetched) }
        if (shown.isNotEmpty()) FlowRow(maxItemsInEachRow = 2) {
            shown.forEach { (i, o) -> OrderIcon(o, orderIndex(row.orders, i), enabled, o.id == fetchingId, onOpen, onGet, onAgain) }
        }
    }
}

/** A square order button: a green document opens the kept copy, an arrow fetches, a lock is a sealed copy. 36dp seen, 48dp touched. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun OrderIcon(
    o: BoardOrder, number: Int?, enabled: Boolean, busy: Boolean,
    onOpen: (BoardOrder) -> Unit, onGet: (BoardOrder) -> Unit, onAgain: (BoardOrder) -> Unit,
) {
    val icon = when (orderMark(o)) {
        Sym.OrderKept -> Icons.Outlined.Task
        Sym.OrderSealed -> Icons.Outlined.Lock
        else -> Icons.Outlined.FileDownload
    }
    val tint = if (orderMark(o) == Sym.OrderKept) Lex.colors.success.solid else Lex.colors.foreground
    val again = o.fetched && enabled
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
        Box(Modifier.size(36.dp).clip(RoundedCornerShape(8.dp)).background(Lex.colors.background).border(1.dp, Lex.colors.border, RoundedCornerShape(8.dp)),
            contentAlignment = Alignment.Center) {
            if (busy) CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp, color = tint)
            else Icon(icon, null, tint = tint, modifier = Modifier.size(18.dp))
        }
        number?.let {
            Box(Modifier.align(Alignment.TopEnd).heightIn(min = 16.dp).width(16.dp).clip(CircleShape).background(Lex.colors.foreground).clearAndSetSemantics {},
                contentAlignment = Alignment.Center) {
                Text("$it", fontSize = 10.sp, lineHeight = 12.sp, fontWeight = FontWeight.Bold, color = Lex.colors.background)
            }
        }
    }
}
