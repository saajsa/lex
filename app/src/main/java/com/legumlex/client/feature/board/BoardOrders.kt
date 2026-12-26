package com.legumlex.client.feature.board

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.os.Build
import android.provider.MediaStore
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Event
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.HelpOutline
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material.icons.outlined.Print
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.draw.drawBehind
import com.legumlex.client.ui.components.LegumSecondaryButton
import com.legumlex.client.ui.components.LexCard
import com.legumlex.client.ui.components.LexEmpty
import com.legumlex.client.ui.theme.Lex
import com.legumlex.client.ui.theme.Zinc300
import com.legumlex.client.ui.theme.Zinc400
import com.legumlex.client.ui.theme.Zinc950
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.launch
import java.io.File

// REQ-038 038.2 hearings and 038.3 orders on the counsel case page: copies from eCourts, fetched once at a cost, kept, opened free.

/** One order as the server states it: [state] available (not fetched; [cost] is its price), on_file, signed or encrypted (all three kept). */
data class BoardOrder(
    val id: Int, val label: String, val date: String?, val kind: String, val state: String, val cost: Int,
    val pages: Int?, val size: Int?, val fetchedAt: String?,
    /** REQ-144, additive: the price while plans are on; a file the court doesn't show; one file for two orders. */
    val price: Price? = null, val courtHides: Boolean = false, val oneFile: Boolean = false, val copyId: Int? = null,
) {
    /** Kept on the platform: free to open. */
    /** The order whose kept copy is opened: another one's when the court gives one file for both. */
    val openId: Int get() = copyId ?: id
    val fetched: Boolean get() = state != "available"
    /** Signed or encrypted: opens on its own, never joined into the combined PDF. */
    val sealed: Boolean get() = state == "signed" || state == "encrypted"
}
/** One listing date (038.2): eCourts' purpose and judge, the next date, and the orders of that day. business, item and outcome are null for now. */
data class BoardListing(
    val date: String, val purpose: String, val business: String?, val judge: String, val item: String?, val outcome: String?,
    val nextDate: String?, val nextPurpose: String, val orders: List<BoardOrder>,
)
data class CaseRecord(val loaded: Boolean, val listings: List<BoardListing>, val orders: List<BoardOrder>)
data class OrderFetch(val charged: Int, val balance: Int, val order: BoardOrder)

internal fun parseCourtOrder(m: Map<String, Any?>) = BoardOrder(
    id = m["id"].int(), label = m["label"].str(), date = m["date"].strOrNull(), kind = m["kind"].str().ifBlank { "Order" },
    // An unknown or absent state is treated as not fetched: the server then answers the fetch as it sees fit.
    state = m["state"].str().takeIf { it in setOf("available", "on_file", "signed", "encrypted") } ?: "available",
    cost = m["cost"].int(), pages = m["pages"].intOrNull(), size = m["size"].intOrNull(), fetchedAt = m["fetched_at"].strOrNull(),
    price = parsePrice(m["price"]), courtHides = m["court_hides"] == true, oneFile = m["one_file"] == true, copyId = m["copy_id"].intOrNull(),
)

/** A second order of the same file takes the kept state of the one that holds the copy, as the web does. */
private fun sharedCopies(orders: List<BoardOrder>): List<BoardOrder> = orders.map { o ->
    val kept = o.copyId?.let { id -> orders.firstOrNull { it.id == id } } ?: return@map o
    o.copy(state = kept.state, pages = kept.pages, price = kept.price ?: o.price)
}

internal fun parseRecord(d: Map<String, Any?>) = CaseRecord(
    loaded = d["record_loaded"] == true,
    listings = d["listings"].list().map {
        BoardListing(it["date"].str(), it["purpose"].str(), it["business"].strOrNull(), it["judge"].str(), it["item"].strOrNull(), it["outcome"].strOrNull(),
            it["next_date"].strOrNull(), it["next_purpose"].str(), it["orders"].list().map(::parseCourtOrder))
    },
    orders = sharedCopies(d["orders"].list().map(::parseCourtOrder)),
)

internal fun parseOrderFetch(d: Map<String, Any?>) = OrderFetch(d["charged"].int(), d["balance"].int(), parseCourtOrder(d["order"].map()))

/** The order's name: the server's label ("Order of 12 Nov 2026"), else its kind and date the same way. */
internal fun orderLabel(o: BoardOrder): String = o.label.ifBlank {
    o.kind + (BoardDates.parse(o.date)?.let { " of " + it.format(java.time.format.DateTimeFormatter.ofPattern("d MMM yyyy", java.util.Locale.ENGLISH)) } ?: "")
}

/** Its state: "Kept, 3 pages", "Kept, 1 page, signed: opens on its own", or "Not fetched yet" (no cost shown: owner, 23 Nov 2026). */
internal fun orderState(o: BoardOrder): String = when {
    o.fetched -> "Kept" + (o.pages?.let { ", ${creditsText(it)} ${if (it == 1) "page" else "pages"}" } ?: "") + (if (o.sealed) ", ${o.state}: opens on its own" else "")
    else -> "Not fetched yet"
}

/** The web offers the combined PDF once any order is on file (signed and encrypted copies never join it). */
internal fun combinedOffered(orders: List<BoardOrder>): Boolean = orders.any { it.state == "on_file" }

/** The ids the server left out of the combined PDF, from its X-Orders-Left-Out header ("" when none). */
internal fun leftOutIds(header: String?): List<Int> = header.orEmpty().split(',').mapNotNull { it.trim().toIntOrNull() }

/** The viewer's note for what the combined PDF left out. */
internal fun leftOutNote(n: Int): String? = if (n <= 0) null else "${creditsText(n)} kept ${if (n == 1) "order is" else "orders are"} not in this PDF: ${if (n == 1) "it opens" else "they open"} on its own."

internal const val ORDERS_LINE = "Copies from eCourts. A fetched copy is kept: opening it again is free."
internal const val HEARINGS_UNLOADED = "Update From Court to load hearings."

/**
 * Why a tab is empty: no CNR yet, not read yet, or eCourts lists none. [what] is "hearings" or "orders". [awaited]: hearings the registry has yet
 * to list (REQ-137 D), so not for a decided case, nor under a next date it has already given.
 */
internal fun recordEmpty(what: String, hasCnr: Boolean, loaded: Boolean, awaited: Boolean = false): String = when {
    !hasCnr -> "${what.replaceFirstChar { it.uppercase() }} come from eCourts once the case has a CNR."
    !loaded -> "Update From Court to load $what."
    awaited -> "Not updated yet. Please check back again."
    else -> "eCourts lists no $what for this case yet."
}

/** The Hearings card's heading and line when no past hearing is listed. [shown]: the next date's row stands above it, so it may not say there are none. */
internal fun hearingsEmpty(hasCnr: Boolean, loaded: Boolean, shown: Boolean, awaited: Boolean): Pair<String, String> =
    when {
        !shown -> "No Hearings Yet" to recordEmpty("hearings", hasCnr, loaded, awaited)
        !hasCnr -> "Earlier Hearings Not Loaded" to recordEmpty("hearings", hasCnr, loaded)
        !loaded -> "Earlier Hearings Not Loaded" to "Update From Court to see them."
        else -> "No Earlier Hearings" to "Only this date is listed so far."
    }

/** "Listed for Arguments. Next: Fri, 28 Nov 2026, Evidence." */
internal fun hearingLine(h: BoardListing): String {
    val listed = h.purpose.takeIf { it.isNotBlank() }?.let { "Listed for $it." }
    val next = BoardDates.parse(h.nextDate)?.let { "Next: ${BoardDates.long(it)}" + (h.nextPurpose.takeIf { p -> p.isNotBlank() }?.let { p -> ", $p" } ?: "") + "." }
    return listOfNotNull(listed, next).joinToString(" ")
}

/** An empty Hearings or Orders tab: the web's reason, and Update From Court Now right there when a read would load it. */
@Composable
private fun RecordEmptyCard(text: Pair<String, String>, icon: androidx.compose.ui.graphics.vector.ImageVector, r: CaseRecord, hasCnr: Boolean, readLabel: String, onRead: (() -> Unit)?) {
    LexCard {
        LexEmpty(text.first, text.second, icon = icon,
            action = if (offerRead(hasCnr, r.loaded)) ({ if (awaitingApproval()) AwaitingApproval() else LegumSecondaryButton(readLabel, { onRead?.invoke() }, enabled = onRead != null) }) else null)
    }
}

/** A read is offered on an empty tab only when it would load something: the case has a CNR and its record is not loaded yet. */
internal fun offerRead(hasCnr: Boolean, loaded: Boolean): Boolean = hasCnr && !loaded

/** The orders not shown under any hearing (no hearing date, or a date with no listing): the rare "Other Orders". */
internal fun otherOrders(r: CaseRecord): List<BoardOrder> {
    val shown = r.listings.flatMap { l -> l.orders.map { it.id } }.toSet()
    return r.orders.filter { it.id !in shown }
}

/** One row of the hearings timeline (owner's reference, 23 Nov 2026): a date block, an eyebrow, a title, a meta line and its orders. */
data class TimelineRow(
    val date: java.time.LocalDate?, val eyebrow: String, val title: String, val meta: String?, val orders: List<BoardOrder>, val upcoming: Boolean = false,
    /** The meta's quiet caps label ("NEXT"); empty for a line that is a state of its own ("No new date yet", "In 9 days"). */
    val metaLabel: String = "",
    /** The row of the case's next date (the UPCOMING or LISTED one): it carries the eCourts mark, and [red] when passed, moved or within 2 days. */
    val next: Boolean = false, val red: Boolean = false,
    /** What took place at the hearing, from the court's business field (owner, 20 Dec 2026); null until the server sends it. */
    val business: String? = null,
)

/**
 * The case's hearings as timeline rows, newest first: the next date first as UPCOMING when it is after the last hearing; then each
 * hearing ("HEARD · judge", or "LISTED" for a date not yet passed; its purpose, else "Hearing"; "Next: 4 Dec 2026 · Arguments");
 * then OTHER ORDERS for orders under no hearing.
 */
internal fun timelineRows(r: CaseRecord, nextDate: String?, today: java.time.LocalDate, moved: Boolean = false): List<TimelineRow> {
    val out = mutableListOf<TimelineRow>()
    val next = BoardDates.parse(nextDate)
    val latest = r.listings.mapNotNull { BoardDates.parse(it.date) }.maxOrNull()
    if (next != null && (latest == null || next.isAfter(latest))) {
        // What it is listed for: the last hearing's next purpose when it named this date.
        val purpose = r.listings.firstOrNull { BoardDates.parse(it.nextDate) == next }?.nextPurpose?.takeIf { it.isNotBlank() } ?: "Hearing"
        // Owner, 24 Nov 2026: a date gone by is never UPCOMING. It is LISTED (no hearing on it is recorded, so not HEARD), with no new date yet.
        out += if (next.isBefore(today)) TimelineRow(next, "LISTED", purpose, NO_NEW_DATE.replaceFirstChar { it.uppercase() }, emptyList(), metaLabel = "")
        else TimelineRow(next, "UPCOMING", purpose, null, emptyList(), upcoming = true)
    }
    r.listings.forEach { h ->
        val d = BoardDates.parse(h.date)
        val heard = d != null && d.isBefore(today)
        out += TimelineRow(
            d, listOfNotNull(if (heard) "Heard" else "Listed", h.judge.takeIf { it.isNotBlank() }).joinToString(" · ").uppercase(),
            h.purpose.ifBlank { "Hearing" },
            // Owner, 20 Dec 2026: no "Next" line on a hearing; the row above it already shows that date.
            null, h.orders, business = h.business?.trim()?.takeIf { it.isNotEmpty() },
        )
    }
    otherOrders(r).takeIf { it.isNotEmpty() }?.let { out += TimelineRow(null, "OTHER ORDERS", "Orders", null, it) }
    // The next date's row (owner, 24 Nov 2026: in place of the next date element): its state as the meta when it has none, and red when
    // the date has passed, was just moved, or is within 2 days.
    if (next != null) out.indexOfFirst { it.date == next }.takeIf { it >= 0 }?.let { i ->
        val row = out[i]
        val passed = next.isBefore(today)
        val state = if (passed) NO_NEW_DATE.replaceFirstChar { it.uppercase() } else daysToGo(next, today).replaceFirstChar { it.uppercase() }
        out[i] = row.copy(meta = row.meta ?: state, metaLabel = if (row.meta == null) "" else row.metaLabel, next = true,
            red = passed || moved || java.time.temporal.ChronoUnit.DAYS.between(today, next) <= 2)
    }
    return out
}

/** A row's quiet labelled meta: "NEXT  4 Dec 2026 · Arguments", the label in muted letter-spaced caps; a state line ("No new date yet") stands alone. */
internal fun metaText(label: String, value: String, muted: Color): androidx.compose.ui.text.AnnotatedString = androidx.compose.ui.text.buildAnnotatedString {
    if (label.isNotEmpty()) {
        pushStyle(androidx.compose.ui.text.SpanStyle(color = muted, fontWeight = FontWeight.SemiBold, letterSpacing = 1.sp, fontSize = 10.5.sp)); append(label.uppercase()); pop()
        append("  ")
    }
    append(value)
}

/** "4 Dec 2026". */
internal fun longNoDay(d: java.time.LocalDate): String = d.format(java.time.format.DateTimeFormatter.ofPattern("d MMM yyyy", java.util.Locale.ENGLISH))

/** The timeline's geometry, shared with the Cases list card (owner, 24 Nov 2026: "symmetry and geometry"): the date block's width, where its rule falls, and the gap to the text. */
internal const val TL_DATE_COL = 56
internal const val TL_RULE_X = 64
internal const val TL_TEXT_GAP = 17

/**
 * One timeline row (owner, 20 Dec 2026): three fixed columns. The date block, centred, always with its year; the content (eyebrow with the
 * eCourts mark as a symbol alone, the title, what took place, the countdown); the orders in a column of their own behind a hairline, a faint
 * dash when there are none, so every row keeps the grid.
 */
@Composable
internal fun TimelineRowView(row: TimelineRow, enabled: Boolean, fetchingId: Int?,
                             onOpen: (BoardOrder) -> Unit, onGet: (BoardOrder) -> Unit, mark: Sym? = null, onAgain: ((BoardOrder) -> Unit)? = null) {
    val ink = if (row.red) Lex.colors.danger.solid else Lex.colors.foreground
    val line = Lex.colors.border
    Row(
        Modifier.fillMaxWidth().drawBehind {
            val a = TL_RULE_X.dp.toPx(); drawLine(line, androidx.compose.ui.geometry.Offset(a, 0f), androidx.compose.ui.geometry.Offset(a, size.height), 1.dp.toPx())
            val b = size.width - (ORDER_COLUMN + TL_ORDER_GAP).dp.toPx(); drawLine(line, androidx.compose.ui.geometry.Offset(b, 0f), androidx.compose.ui.geometry.Offset(b, size.height), 1.dp.toPx())
        }.padding(vertical = 12.dp),
    ) {
        Column(Modifier.width(TL_DATE_COL.dp).align(Alignment.CenterVertically), horizontalAlignment = Alignment.CenterHorizontally) {
            val d = row.date
            Text(d?.dayOfMonth?.toString()?.padStart(2, '0') ?: "—", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, color = ink)
            if (d != null) {
                Text(d.month.getDisplayName(java.time.format.TextStyle.SHORT, java.util.Locale.ENGLISH).uppercase(), style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.SemiBold, color = if (row.red) ink else Lex.colors.secondaryForeground)
                Text("${d.year}", style = MaterialTheme.typography.bodySmall, color = Lex.colors.mutedForeground)
            }
        }
        Spacer(Modifier.width(TL_TEXT_GAP.dp))
        Column(Modifier.weight(1f).align(Alignment.CenterVertically).padding(end = TL_ORDER_GAP.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(row.eyebrow, style = MaterialTheme.typography.labelSmall, color = Lex.colors.mutedForeground, letterSpacing = 1.sp, modifier = Modifier.weight(1f, fill = false))
                // The eCourts mark as a symbol alone (one tick, two for Confirmed Today); its name is read aloud and the legend explains it.
                if (row.next) mark?.let { m -> Spacer(Modifier.width(6.dp)); SymbolIcon(m, 15.dp) }
            }
            Text(row.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = Lex.colors.foreground)
            row.business?.let { Text(it, style = MaterialTheme.typography.bodySmall, fontSize = 13.sp, color = Lex.colors.secondaryForeground) }
            row.meta?.let { m -> Text(metaText(row.metaLabel, m, Lex.colors.mutedForeground), style = MaterialTheme.typography.bodySmall,
                fontWeight = if (row.next && row.red) FontWeight.SemiBold else null, color = if (row.next && row.red) ink else Lex.colors.secondaryForeground) }
        }
        Box(Modifier.width(ORDER_COLUMN.dp).padding(start = TL_ORDER_GAP.dp).align(Alignment.CenterVertically), contentAlignment = Alignment.Center) {
            if (row.orders.isEmpty()) Text("—", color = Lex.colors.border, style = MaterialTheme.typography.bodyMedium)
            else OrderColumn(row.orders, enabled, fetchingId, onOpen, onGet, Modifier.fillMaxWidth(), onAgain)
        }
    }
}

/** The gap either side of the orders' hairline. */
internal const val TL_ORDER_GAP = 8

/**
 * The case's hearings (owner's reference, 23 Nov 2026): one card, rows divided by hairlines, each a date block, a divider and its
 * content with the order buttons in the right fifth. The next date leads as UPCOMING. Empty: the web's reason with Update From Court
 * Now when a read helps (under the UPCOMING row, when there is one).
 */
@Composable
internal fun CaseRecordSection(
    r: CaseRecord, hasCnr: Boolean, readLabel: String, onRead: (() -> Unit)?, enabled: Boolean,
    onOpen: (BoardOrder) -> Unit, onGet: (BoardOrder) -> Unit, fetchingId: Int? = null,
    nextDate: String? = null, mark: Sym? = null, moved: Boolean = false, disposed: Boolean = false,
    /** REQ-051 D4: a kept order's Fetch Again From Court (long press). */
    onAgain: ((BoardOrder) -> Unit)? = null,
) {
    val today = BoardDates.today()
    val rows = timelineRows(r, nextDate, today, moved)
    // The section's header: "Hearings" alone; share and update are quick actions under the case card (owner, 20 Dec 2026).
    com.legumlex.client.ui.components.Eyebrow("Hearings", Modifier.padding(top = 4.dp))
    if (rows.isNotEmpty()) {
        LexCard {
            Column(Modifier.padding(horizontal = 12.dp)) {
                rows.forEachIndexed { i, row ->
                    if (i > 0) androidx.compose.material3.HorizontalDivider(color = Lex.colors.border)
                    TimelineRowView(row, enabled, fetchingId, onOpen, onGet, mark, onAgain)
                }
            }
        }
    }
    if (r.listings.isEmpty() && otherOrders(r).isEmpty()) RecordEmptyCard(
        hearingsEmpty(hasCnr, r.loaded, shown = rows.isNotEmpty(), awaited = !disposed && nextDate.isNullOrBlank()), Icons.Outlined.Event, r, hasCnr, readLabel, onRead)
}

/**
 * Getting an order (owner, 23 Nov 2026: no cost on orders, no confirm): a tap fetches it at once; its icon shows progress, then the
 * viewer opens. The server charges as before and refunds a failure; a refusal (402 with Buy Credits, and the rest) shows its words.
 */
class OrderGetter {
    /** The order being fetched now, or null. */
    var fetchingId by mutableStateOf<Int?>(null)
    var refusal by mutableStateOf<String?>(null)
    var refusalCode by mutableStateOf<String?>(null)
    val fetching: Boolean get() = fetchingId != null
}

@Composable
fun rememberOrderGetter(): OrderGetter = remember { OrderGetter() }

/** Returns the tap handler: fetch [o] of case [caseId]; on success the balance chip moves and [onOpened] opens it; a refusal re-reads the balance (refunds). */
@Composable
fun orderFetcher(g: OrderGetter, onOpened: (caseId: Int, orderId: Int, title: String) -> Unit, onChanged: (caseId: Int) -> Unit): (Int, BoardOrder) -> Unit {
    val context = LocalContext.current
    val repo = remember { BoardRepository(context) }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    lateinit var fetch: (Int, BoardOrder) -> Unit
    fetch = { caseId, o ->
        if (!g.fetching) {
            g.refusal = null; g.refusalCode = null; g.fetchingId = o.id
            scope.launch {
                repo.orderFetch(caseId, o.id).onSuccess { r ->
                    BoardHub.applyBalance(r.balance)
                    onChanged(caseId)
                    onOpened(caseId, r.order.id, orderLabel(r.order))
                }.onFailure {
                    g.refusal = it.boardMessage(); g.refusalCode = it.boardCode()
                    // REQ-101: a 402 opens the paywall sheet; once credits are bought the same order is fetched again.
                    PaywallBus.offer(it) { fetch(caseId, o) }
                    repo.credits().onSuccess { c -> BoardHub.applyBalance(c.balance) }
                    onChanged(caseId)
                }
                g.fetchingId = null
            }
        }
    }
    return fetch
}

/** Saves a PDF to Downloads (Android 10 and later); false where the system has no such store, and the share sheet is used instead. */
internal fun saveToDownloads(context: Context, file: File, name: String): Boolean {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return false
    return runCatching {
        val values = ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, name)
            put(MediaStore.Downloads.MIME_TYPE, "application/pdf")
        }
        val uri = context.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: return false
        context.contentResolver.openOutputStream(uri)?.use { out -> file.inputStream().use { it.copyTo(out) } } ?: return false
        true
    }.getOrDefault(false)
}

/** A file name for Downloads: the order's name, safe for the file system. */
internal fun downloadName(title: String): String = title.replace(Regex("[^A-Za-z0-9 ._-]"), " ").replace(Regex("\\s+"), " ").trim().ifBlank { "Order" } + ".pdf"

