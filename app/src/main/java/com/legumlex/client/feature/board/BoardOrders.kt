package com.legumlex.client.feature.board

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.os.Build
import android.provider.MediaStore
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
    /** REQ-178: the platform has the file although this counsel has not opened it. */
    val held: Boolean = false,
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
    /** REQ-164: the judge as the server addresses them; blank for none, null on a server without the field. */
    val judgeShown: String? = null,
)
data class CaseRecord(val loaded: Boolean, val listings: List<BoardListing>, val orders: List<BoardOrder>)
data class OrderFetch(val charged: Int, val balance: Int, val order: BoardOrder)

internal fun parseCourtOrder(m: Map<String, Any?>) = BoardOrder(
    id = m["id"].int(), label = m["label"].str(), date = m["date"].strOrNull(), kind = m["kind"].str().ifBlank { "Order" },
    // An unknown or absent state is treated as not fetched: the server then answers the fetch as it sees fit.
    state = m["state"].str().takeIf { it in setOf("available", "on_file", "signed", "encrypted") } ?: "available",
    cost = m["cost"].int(), pages = m["pages"].intOrNull(), size = m["size"].intOrNull(), fetchedAt = m["fetched_at"].strOrNull(),
    price = parsePrice(m["price"]), courtHides = m["court_hides"] == true, oneFile = m["one_file"] == true, copyId = m["copy_id"].intOrNull(),
    held = m["held"] == true,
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
            it["next_date"].strOrNull(), it["next_purpose"].str(), it["orders"].list().map(::parseCourtOrder), it["judge_shown"] as? String)
    },
    orders = sharedCopies(d["orders"].list().map(::parseCourtOrder)),
)

internal fun parseOrderFetch(d: Map<String, Any?>) = OrderFetch(d["charged"].int(), d["balance"].int(), parseCourtOrder(d["order"].map()))

/** The order's name: the server's label ("Order of 12 Nov 2026"), else its kind and date the same way. */
internal fun orderLabel(o: BoardOrder): String = o.label.ifBlank {
    o.kind + (BoardDates.parse(o.date)?.let { " of " + it.format(java.time.format.DateTimeFormatter.ofPattern("d MMM yyyy", java.util.Locale.ENGLISH)) } ?: "")
}

/** The web offers the combined PDF once any order is on file (signed and encrypted copies never join it). */
internal fun combinedOffered(orders: List<BoardOrder>): Boolean = orders.any { it.state == "on_file" }

/** The ids the server left out of the combined PDF, from its X-Orders-Left-Out header ("" when none). */
internal fun leftOutIds(header: String?): List<Int> = header.orEmpty().split(',').mapNotNull { it.trim().toIntOrNull() }

/** The viewer's note for what the combined PDF left out. */
internal fun leftOutNote(n: Int): String? = if (n <= 0) null else "${creditsText(n)} kept ${if (n == 1) "order is" else "orders are"} not in this PDF: ${if (n == 1) "it opens" else "they open"} on its own."

/**
 * Why a tab is empty: no CNR yet, not read yet, or eCourts lists none. [what] is "hearings" or "orders". [awaited]: hearings the registry has yet
 * to list (REQ-137 D), so not for a decided case, nor under a next date it has already given.
 */
internal fun recordEmpty(what: String, hasCnr: Boolean, loaded: Boolean, awaited: Boolean = false): String = when {
    !hasCnr -> "${what.replaceFirstChar { it.uppercase() }} come from the court once the case has a CNR."
    !loaded -> "Update From Court to load $what."
    awaited -> "Not updated yet. Please check back again."
    else -> "No $what for this case yet."
}

/** The Hearings card's heading and line when no past hearing is listed. [shown]: the next date's row stands above it, so it may not say there are none. */
internal fun hearingsEmpty(hasCnr: Boolean, loaded: Boolean, shown: Boolean, awaited: Boolean): Pair<String, String> =
    when {
        !shown -> "No Hearings Yet" to recordEmpty("hearings", hasCnr, loaded, awaited)
        !hasCnr -> "Earlier Hearings Not Loaded" to recordEmpty("hearings", hasCnr, loaded)
        !loaded -> "Earlier Hearings Not Loaded" to "Update From Court to see them."
        else -> "No Earlier Hearings" to "Only this date is listed so far."
    }

/** An empty Hearings or Orders tab: the web's reason, and Update From Court Now right there when a read would load it. */
@Composable
internal fun RecordEmptyCard(text: Pair<String, String>, icon: androidx.compose.ui.graphics.vector.ImageVector, r: CaseRecord, hasCnr: Boolean, readLabel: String, onRead: (() -> Unit)?) {
    LexCard {
        LexEmpty(text.first, text.second, icon = icon,
            action = if (offerRead(hasCnr, r.loaded)) ({ if (awaitingApproval()) AwaitingApproval() else LegumSecondaryButton(readLabel, { onRead?.invoke() }, enabled = onRead != null) }) else null)
    }
}

/** A read is offered on an empty tab only when it would load something: the case has a CNR and its record is not loaded yet. */
internal fun offerRead(hasCnr: Boolean, loaded: Boolean): Boolean = hasCnr && !loaded

/** The timeline's geometry, shared with the Cases list card (owner, 24 Nov 2026: "symmetry and geometry"): the date block's width, where its rule falls, and the gap to the text. */
internal const val TL_DATE_COL = 56
internal const val TL_RULE_X = 64
internal const val TL_TEXT_GAP = 17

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

