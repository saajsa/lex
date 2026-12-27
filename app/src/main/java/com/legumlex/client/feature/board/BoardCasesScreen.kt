package com.legumlex.client.feature.board

import com.legumlex.client.ui.components.uniqueItems

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.FilterList
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.HelpOutline
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.material3.Icon
import androidx.compose.material3.PlainTooltip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.legumlex.client.ui.components.KeyValueRow
import com.legumlex.client.ui.components.LegumPrimaryButton
import com.legumlex.client.ui.components.LegumSecondaryButton
import com.legumlex.client.ui.components.LegumTextField
import com.legumlex.client.ui.components.LexCard
import com.legumlex.client.ui.components.LexEmpty
import com.legumlex.client.ui.components.PageHeader
import com.legumlex.client.ui.components.Eyebrow
import com.legumlex.client.ui.components.SegmentedToggle
import com.legumlex.client.ui.theme.Lex
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * One case (owner, 23 Nov 2026): the head with its next date and symbols, a row of action icons (ⓘ details, share, update, the daily
 * check eye, folder, remove), then the hearings with their orders filling the page. The details live in a sheet behind ⓘ.
 */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun BoardCaseScreen(caseId: Int, onBack: () -> Unit, onCredits: () -> Unit, onOpenOrder: (Int, String) -> Unit = { _, _ -> }, onNextCase: (Int) -> Unit = {}) {
    val context = LocalContext.current
    val repo = remember { BoardRepository(context) }
    val scope = rememberCoroutineScope()
    var c by remember { mutableStateOf<BoardCase?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var cost by remember { mutableStateOf<Int?>(null) }
    var addingCnr by remember { mutableStateOf(false) }
    var settingDate by remember { mutableStateOf(false) }
    var confirmRead by remember { mutableStateOf(false) }
    var confirmRemove by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var refusal by remember { mutableStateOf<String?>(null) }
    var refusalCode by remember { mutableStateOf<String?>(null) }
    var checkCost by remember { mutableStateOf<Int?>(null) }
    var orderCost by remember { mutableStateOf<Int?>(null) }
    var answering by remember { mutableStateOf<Pair<NeedsEye, DateAnswer>?>(null) }
    var filing by remember { mutableStateOf(false) }
    var sharing by remember { mutableStateOf<String?>(null) }
    var details by remember { mutableStateOf(false) }
    var legend by remember { mutableStateOf(false) }
    val getter = rememberOrderGetter()
    // REQ-051 D4: the kept order whose Fetch Again From Court is open.
    var refetching by remember { mutableStateOf<BoardOrder?>(null) }
    val today = BoardDates.today()

    // 038.7: offline (or a server error) shows the copy kept on this device, with when it was saved; a 403 or 404 never does.
    var savedAt by remember { mutableStateOf<Long?>(null) }
    fun load() { scope.launch { repo.caseOrSaved(caseId).onSuccess { (k, at) -> c = k; savedAt = at; error = null }.onFailure { error = it.boardMessage() } } }
    val fetchOrder = orderFetcher(getter, onOpened = { _, oid, title -> onOpenOrder(oid, title) }, onChanged = { load() })
    LaunchedEffect(caseId) {
        load()
        repo.credits().onSuccess { cost = shownCost(it.costAdd); checkCost = shownCost(it.costCheck); orderCost = shownCost(it.costOrder) }
    }
    val live = savedAt == null
    val price = c?.let(::readPrice)
    val readLabel = if (busy) "Reading The Court Record…" else "Update From Court Now" + ((price?.label ?: cost?.let(::creditsTitle))?.let { " ($it)" } ?: "")
    val onRead: (() -> Unit)? = if (live && !busy) ({ refusal = null; confirmRead = true }) else null
    val clearance = com.legumlex.client.ui.navigation.LocalCounselClearance.current
    val shownRefusal = refusal ?: getter.refusal
    val shownCode = if (refusal != null) refusalCode else getter.refusalCode

    // The next case in the diary (owner, 20 Dec 2026): the Cases list's own order (Ongoing; the whole diary for a disposed case), however this
    // case was opened; its search and filters do not change it.
    var next by remember { mutableStateOf<NextCase?>(null) }
    var nextTry by remember { mutableStateOf(0) }
    val disposedNow = c?.disposed
    LaunchedEffect(caseId, disposedNow, nextTry) { next = null; if (disposedNow != null) next = repo.nextInDiary(caseId, disposedNow) }
    // The switch shows the new state at once; the server's answer settles it.
    var watchShown by remember { mutableStateOf<Boolean?>(null) }

    Column(Modifier.fillMaxSize().background(Lex.colors.background)) {
        // The pinned head (owner, 20 Dec 2026): the case card, with Watch in its cutout and the next case on its right.
        Column(Modifier.fillMaxWidth().padding(start = 16.dp, top = 16.dp, end = 16.dp, bottom = 4.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            val x = c
            if (x == null) Box(Modifier.fillMaxWidth().height(168.dp).clip(RoundedCornerShape(24.dp)).background(CARD_INK))
            else {
                val watching = watchShown ?: x.morningCheck
                CaseCard(x, watching, watchEnabled = !busy && live, onWatch = {
                    busy = true; refusal = null; refusalCode = null; watchShown = !watching
                    scope.launch {
                        // The action's reply has no Date History: the case page is read again so the history stays.
                        repo.caseEdit(x.id, mapOf("morning_check" to if (x.morningCheck) "0" else "1")).onSuccess { c = it.keepingRead(x); load() }
                            .onFailure { refusal = it.boardMessage(); refusalCode = it.boardCode() }
                        watchShown = null
                        busy = false
                    }
                }, next = next, onNext = onNextCase, onRetryNext = { nextTry++ })
                savedAt?.let { at -> NoteLine(BoardDates.savedLabel(at, today) + ". Connect to refresh.") }
            }
        }
        Column(
            Modifier.weight(1f).fillMaxWidth().androidScroll().padding(start = 16.dp, top = 4.dp, end = 16.dp, bottom = clearance),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            val x = c
            if (x == null) {
                if (error != null) LexCard { LexEmpty("This Case Could Not Be Opened", error.orEmpty(), icon = Icons.Outlined.ErrorOutline, action = { LegumSecondaryButton("Try Again", { load() }) }) }
                else Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(strokeWidth = 2.dp, color = Lex.colors.mutedForeground) }
            } else {
                shownRefusal?.let {
                    NoteLine(it, danger = true)
                }
                if (busy) NoteLine("Working…")
                // Owner, 20 Dec 2026: Needs Your Eye as its own block, the two dates side by side; its button gives the same answer as Alerts.
                val eyeDate = BoardDates.parse(x.ecourtsDate)
                if (x.needsEye && eyeDate != null && live) {
                    EyeBlock(eyeDate, BoardDates.parse(x.nextDate), if (x.highCourt != null) "High Court" else "eCourts") {
                        answering = NeedsEye(x.id, x.cnr, x.caseNo, x.title, x.ecourtsDate, x.nextDate) to DateAnswer.EcourtsRight
                    }
                }
                // The quick actions (owner, 20 Dec 2026): Update, Share, File, Details as symbols; Update only where a read can run.
                val hc = x.highCourt
                val canRead = x.hasCnr && !awaitingApproval() && hc == null   // the High Court is asked in the evening
                CaseQuickActions(listOfNotNull(
                    if (canRead) Triple(QUICK_UPDATE, readLabel, { onRead?.invoke(); Unit }) else null,
                    Triple(QUICK_SHARE, "Share Summary", {
                        if (!busy) { refusal = null; scope.launch { repo.shareText(x).onSuccess { sharing = it }.onFailure { refusal = it.boardMessage(); refusalCode = it.boardCode() } } }
                        Unit
                    }),
                    Triple(QUICK_FILE, "File This Case", { if (live) filing = true; Unit }),
                    Triple(QUICK_DETAILS, "Details", { details = true; Unit }),
                    // Owner, 20 Dec 2026: the three-dot menu's other actions, here instead of beside the case number.
                    if (combinedOffered(x.record.orders)) Triple(QUICK_ORDERS, "All Kept Orders As One PDF", { onOpenOrder(0, "All Kept Orders"); Unit }) else null,
                    Triple(QUICK_SYMBOLS, "What The Symbols Mean", { legend = true; Unit }),
                    Triple(QUICK_REMOVE, "Remove From Your Diary", { if (live && !busy) confirmRemove = true; Unit }),
                ))
                // The hearings carry the next date: its eCourts mark and red rules sit on the top row.
                if (hc != null) HighCourtSection(x, hc, x.record.orders, enabled = live && !getter.fetching, fetchingId = getter.fetchingId,
                    onOpen = { o -> onOpenOrder(o.openId, orderLabel(o)) }, onGet = { o -> refusal = null; fetchOrder(caseId, o) },
                    onAgain = { o -> if (live && !busy && !getter.fetching) { refusal = null; refetching = o } }, onCase = onNextCase, awaiting = awaitingApproval(), orderCost = orderCost)
                else {
                if (x.unconfirmed != null) UnconfirmedCard(x.unconfirmed)
                markedDateLine(x)?.let { LexCard { KeyValueRow("Next Date", it, strong = true) } }
                x.checkFailedText?.let { NoteLine("$it You haven't been charged.") }
                CaseRecordSection(x.record, x.hasCnr, readLabel, onRead, enabled = live && !getter.fetching,
                    nextDate = x.nextDate,
                    mark = dateMark(x, today)?.takeIf { it != Sym.Undated }, moved = movedToday(x, today), disposed = x.disposed,
                    onOpen = { o -> onOpenOrder(o.openId, orderLabel(o)) }, onGet = { o -> refusal = null; fetchOrder(caseId, o) }, fetchingId = getter.fetchingId,
                    onAgain = { o -> if (live && !busy && !getter.fetching) { refusal = null; refetching = o } })
                }
            }
            Spacer(Modifier.height(8.dp))
        }
    }

    if (legend) LegendSheet { legend = false }
    refetching?.let { o ->
        RefetchWizard(caseId, o, onClose = { refetching = null }, onDone = { r ->
            refetching = null
            BoardHub.applyBalance(r.balance)
            load()
            Toast.makeText(context, refetchDoneLine(r), Toast.LENGTH_LONG).show()
        })
    }
    c?.let { x ->
        if (details) androidx.compose.material3.ModalBottomSheet(
            onDismissRequest = { details = false },
            sheetState = androidx.compose.material3.rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = Lex.colors.background,
        ) {
            Column(Modifier.fillMaxWidth().androidScroll().padding(start = 16.dp, end = 16.dp, bottom = 24.dp).navigationBarsPadding(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Details", style = MaterialTheme.typography.titleMedium, color = Lex.colors.foreground)
                // A High Court case's details are the server's list on the page itself; only the counsel's own stay here.
                if (x.highCourt != null) {
                    if (x.note.isNotBlank()) LexCard { KeyValueRow("Note", x.note) }
                } else LexCard {
                    KeyValueRow("CNR", cnrLine(x), mono = x.hasCnr)
                    if (x.caseNo.isNotBlank()) KeyValueRow("Case Number", x.caseNo)
                    if (x.caseType.isNotBlank()) KeyValueRow("Case Type", x.caseType)
                    if (x.petitioner.isNotBlank()) KeyValueRow("Petitioner", x.petitioner)
                    if (x.respondent.isNotBlank()) KeyValueRow("Respondent", x.respondent)
                    if (x.courtShown.isNotBlank()) KeyValueRow("Court", x.courtShown)
                    if (x.judgeShown.isNotBlank()) KeyValueRow("Judge", x.judgeShown)
                    if (x.stage.isNotBlank()) KeyValueRow("Stage", x.stage)
                    x.unconfirmed?.let { KeyValueRow("Next Date", unconfirmedLine(it)) }
                    BoardDates.parse(x.nextDate)?.let { d -> if (d.isBefore(today)) KeyValueRow("Next Date", "None yet. Last listed ${BoardDates.long(d)}.") else KeyValueRow("Next Date", markedDateLine(x) ?: BoardDates.long(d)) }
                    BoardDates.parse(x.lastDate)?.let { KeyValueRow("Last Date", BoardDates.long(it)) }
                    x.checkText?.let { KeyValueRow("Court Check", it) }
                    x.check?.let { KeyValueRow("Last Check", it.label + (BoardDates.parse(it.forDate)?.let { d -> " for ${BoardDates.short(d, today)}" } ?: "")) }
                    if (x.note.isNotBlank()) KeyValueRow("Note", x.note)
                    KeyValueRow("Source", sourceLabel(x.source))
                }
                FolderAndTagsCard(x) { if (live) { details = false; filing = true } }
                // A hand case: its CNR to add, and its date the counsel's to set (eCourts has no record of it yet).
                if (!x.hasCnr) {
                    LegumPrimaryButton("Add The CNR (Free)", { details = false; addingCnr = true }, enabled = !busy && live)
                    LegumSecondaryButton("Set Next Date", { details = false; settingDate = true }, enabled = !busy && live)
                }
                if (x.highCourt?.held != true) DateHistoryCard(x.history, today)
            }
        }
    }
    sharing?.let { text -> ShareSummaryDialog(text) { sharing = null } }
    c?.let { x -> if (filing) FileCaseWizard(x, onClose = { filing = false }, onSaved = { filing = false; c = it.keepingRead(x) }) }

    answering?.let { (n, a) ->
        DateAnswerDialog(n, a, today, onClose = { answering = null }, onDone = { answering = null; load() })
    }
    c?.let { x ->
        if (settingDate) SetDateWizard(x, onClose = { settingDate = false }, onSaved = { settingDate = false; load() })
        if (addingCnr) AddCnrWizard(x.id, x.heading, onClose = { addingCnr = false }, onDone = { load(); addingCnr = false })
        // REQ-101: a 402 opens the paywall sheet; once credits are bought the read runs again.
        fun readNow() {
            busy = true; refusal = null; refusalCode = null
            scope.launch {
                repo.caseRead(x.id).onSuccess { (nc, bal) ->
                    c = nc.keepingRead(x); load()
                    BoardHub.applyBalance(bal)
                    Toast.makeText(context, "Updated. Balance: ${creditsLabel(bal)}.", Toast.LENGTH_LONG).show()
                }.onFailure {
                    refusal = it.boardMessage(); refusalCode = it.boardCode(); PaywallBus.offer(it) { readNow() }
                    // REQ-144: nothing was refreshed, but the case and the balance may have changed.
                    if (refusalCode == "not_refreshed") { load(); repo.credits().onSuccess { k -> BoardHub.applyBalance(k.balance) } }
                }
                busy = false
            }
        }
        if (confirmRead) ReadConfirm(price, cost, onUpdate = { confirmRead = false; readNow() }, onCancel = { confirmRead = false })
        if (confirmRemove) AlertDialog(
            onDismissRequest = { confirmRemove = false },
            title = { Text("Remove From Your Diary?") },
            text = { Text("The case and its date history are deleted. Credits already spent on it are not given back. You can add it again later.") },
            confirmButton = {
                TextButton({
                    confirmRemove = false; busy = true
                    scope.launch {
                        repo.caseRemove(x.id).onSuccess { onBack() }.onFailure { refusal = it.boardMessage(); refusalCode = it.boardCode() }
                        busy = false
                    }
                }) { Text("Remove", color = Lex.colors.danger.softText) }
            },
            dismissButton = { TextButton({ confirmRemove = false }) { Text("Cancel", color = Lex.colors.foreground) } },
            containerColor = Lex.colors.card,
        )
    }
}

@Composable
internal fun ReadConfirm(price: Price?, cost: Int?, onUpdate: () -> Unit, onCancel: () -> Unit) {
    AlertDialog(
        onDismissRequest = onCancel,
        title = { Text("Update From Court Now?") },
        text = { Text("The platform reads this case's record from the court and updates its next date and stage." + readCostLine(price, cost)) },
        confirmButton = { TextButton(onUpdate) { Text("Update", color = Lex.colors.foreground) } },
        dismissButton = { TextButton(onCancel) { Text("Cancel", color = Lex.colors.foreground) } },
        containerColor = Lex.colors.card,
    )
}

/** The confirm's last sentence: the server's price when it sends one ("Included.", "No Charge."), else the credits. */
internal fun readCostLine(price: Price?, cost: Int?): String = when {
    price == null -> cost?.let { " This costs ${creditsLabel(it)}." }.orEmpty()
    price.included -> " ${price.label}."
    else -> " This costs ${price.label.lowercase()}."
}

/** Watch Case (owner, 23 Nov 2026: "I was in favour of the toggle"): a real switch, green when on, its line muted; no cost shown. */
@Composable
internal fun WatchRow(on: Boolean, line: String?, enabled: Boolean, onToggle: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(WATCH_TITLE, style = MaterialTheme.typography.bodyMedium, color = Lex.colors.foreground)
            if (line != null) Text(line, style = MaterialTheme.typography.bodySmall, color = Lex.colors.mutedForeground)
        }
        LexToggle(on, enabled, WATCH_TITLE, onToggle)
    }
}

internal const val WATCH_TITLE = "Watch Case"

/** A plain, borderless icon button with its name on long-press and for screen readers. */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
internal fun PlainIcon(icon: androidx.compose.ui.graphics.vector.ImageVector, name: String, onClick: () -> Unit) {
    androidx.compose.material3.TooltipBox(positionProvider = OnScreenTooltip, tooltip = { PlainTooltip { Text(name) } }, state = androidx.compose.material3.rememberTooltipState()) {
        androidx.compose.material3.IconButton(onClick, Modifier.semantics { contentDescription = name }) { Icon(icon, null, tint = Lex.colors.secondaryForeground) }
    }
}

/** A ⋮ menu of named actions. */
@Composable
internal fun OverflowMenu(items: List<Pair<String, () -> Unit>>, tint: androidx.compose.ui.graphics.Color = Lex.colors.foreground) {
    var open by remember { mutableStateOf(false) }
    Box {
        androidx.compose.material3.IconButton({ open = true }, Modifier.semantics { contentDescription = "More" }) { Icon(Icons.Outlined.MoreVert, null, tint = tint) }
        androidx.compose.material3.DropdownMenu(open, { open = false }, containerColor = Lex.colors.card) {
            items.forEach { (label, act) -> androidx.compose.material3.DropdownMenuItem(text = { Text(label) }, onClick = { open = false; act() }) }
        }
    }
}

/** "Next: 28 Nov"; a date gone by is not next: "Listed 8 Nov · no new date yet" (owner, 24 Nov 2026); or "No Next Date". */
internal fun nextLine(c: BoardCase, today: java.time.LocalDate): String {
    val d = BoardDates.parse(c.nextDate) ?: return dateWords(c) ?: "No Next Date"
    return (if (d.isBefore(today)) listedLine(d, today) else "Next: " + BoardDates.short(d, today)) + (c.dateMark?.let { " · $it" } ?: "")
}

const val NO_NEW_DATE = "no new date yet"

/** REQ-149: "Tue, 12 Jan 2027 · Not confirmed by the court"; null without a mark. */
internal fun markedDateLine(c: BoardCase): String? = c.dateMark?.let { k -> BoardDates.parse(c.nextDate)?.let { "${BoardDates.long(it)} · $k" } ?: k }

/**
 * The one wording for a next date that has passed with no new one recorded, wherever the counsel workspace shows a next date
 * (owner, 24 Nov 2026: "Next" or "Upcoming" for a past date is wrong): "Listed 8 Nov · Appearance · no new date yet". Shown red.
 */
internal fun listedLine(d: java.time.LocalDate, today: java.time.LocalDate, purpose: String = ""): String =
    listOf("Listed " + BoardDates.short(d, today), purpose.trim(), NO_NEW_DATE).filter { it.isNotEmpty() }.joinToString(" · ")

/** The case's next date when it has passed (no new date recorded yet); null when it is today or later, or unknown. */
internal fun passedNext(nextDate: String?, today: java.time.LocalDate): java.time.LocalDate? = BoardDates.parse(nextDate)?.takeIf { it.isBefore(today) }

/** The folder glyph with its name, then "#tag" text; nothing when the case is unfiled. */
@Composable
internal fun CaseFilingLine(c: BoardCase) {
    if (c.folder == null && c.tags.isEmpty()) return
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        c.folder?.let { SymbolIcon(Sym.Folder, 14.dp); Text(it.name, style = MaterialTheme.typography.bodySmall, color = Lex.colors.secondaryForeground) }
        if (c.tags.isNotEmpty()) Text((if (c.folder != null) "  " else "") + tagsLine(c), style = MaterialTheme.typography.bodySmall, color = Lex.colors.secondaryForeground, maxLines = 1)
    }
}

@Composable
private fun Modifier.androidScroll(): Modifier = this.then(Modifier.verticalScroll(androidx.compose.foundation.rememberScrollState()))

/** Where the case's dates came from, newest first, in the server's own labels. */
@Composable
private fun DateHistoryCard(rows: List<DateHistoryRow>, today: java.time.LocalDate) {
    LexCard {
        Text("Date History", style = MaterialTheme.typography.labelLarge, color = Lex.colors.mutedForeground, modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
        if (rows.isEmpty()) {
            Text("No date has been recorded for this case yet.", style = MaterialTheme.typography.bodySmall, color = Lex.colors.mutedForeground, modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
        } else rows.forEach { r ->
            KeyValueRow(historyLabel(r), BoardDates.parse(r.date)?.let { BoardDates.long(it) } ?: r.date)
        }
    }
}


/** The Cases status segments (owner, 23 Nov 2026: Listed Today and Tomorrow left the app; the web keeps them). */
internal val STATUS_SEGMENTS = listOf("ongoing" to "Ongoing", "eye" to "Needs Your Eye", "undated" to "Undated", "disposed" to "Disposed")

/** The short labels the segments show under their counts; the long name stays in each one's content description. */
internal val SEGMENT_SHORT = mapOf("ongoing" to "Ongoing", "eye" to "Needs Eye", "undated" to "Undated", "disposed" to "Disposed")

/** While there is search text every case is searched (no status segment), so a disposed case is never missed; court, folder and tag still apply. */
internal fun asked(q: CaseQuery): CaseQuery = if (q.q.isNotBlank()) q.copy(filter = "all") else q

internal const val SEARCH_ALL_NOTE = "Searching all cases."

/** Cases opens on Ongoing (every case not disposed); there is no "All" segment: a disposed case is under Disposed. */
internal val CASES_START = CaseQuery(filter = "ongoing")

/**
 * Every case in the diary (owner, 23 Nov 2026): the header with ⓘ (symbols), the folder manager and + (Add By Hand); search with a
 * filter icon (Court, Folder, Tag in a sheet, the count on the icon); one compact status control; cards that expand in place.
 */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun BoardCasesListScreen(onOpenCase: (Int) -> Unit) {
    val context = LocalContext.current
    val repo = remember { BoardRepository(context) }
    // Kept across opening a case and coming back: the search, segment, filters, page, open cards and the scroll.
    val m: CasesListModel = androidx.lifecycle.viewmodel.compose.viewModel()
    var query by m::query
    var offset by m::offset
    var page by m::page
    var filters by m::filters
    var error by remember { mutableStateOf<String?>(null) }
    var tick by remember { mutableStateOf(0) }
    var byNumber by remember { mutableStateOf(false) }
    var managing by remember { mutableStateOf(false) }
    var legend by remember { mutableStateOf(false) }
    var filtering by remember { mutableStateOf(false) }
    var listSavedAt by m::listSavedAt
    var open by m::open
    if (byNumber) CaseNumberWizard(onClose = { byNumber = false }, onOpenCase = onOpenCase, onAdded = { _, bal ->
        byNumber = false; tick++
        BoardHub.applyBalance(bal)
        android.widget.Toast.makeText(context, "Case added. Balance: ${creditsLabel(bal)}.", android.widget.Toast.LENGTH_LONG).show()
    })
    if (managing) FoldersAndTagsDialog(onClose = { managing = false }, onChanged = { tick++ })
    if (legend) LegendSheet { legend = false }
    val today = BoardDates.today()
    LaunchedEffect(tick) { repo.filters().onSuccess { filters = it } }
    LaunchedEffect(query, offset, tick) {
        if (query.q.isNotBlank()) kotlinx.coroutines.delay(300)
        repo.casePageOrSaved(asked(query), offset).onSuccess { (pg, at) -> page = pg; listSavedAt = at; error = null }.onFailure { error = it.boardMessage() }
    }
    // A new filter or search starts again at the first page.
    val change = { nq: CaseQuery -> query = nq; offset = 0 }
    androidx.compose.foundation.lazy.LazyColumn(
        Modifier.fillMaxSize().background(Lex.colors.background), state = m.listState,
        contentPadding = androidx.compose.foundation.layout.PaddingValues(start = 16.dp, top = 16.dp, end = 16.dp, bottom = com.legumlex.client.ui.navigation.LocalCounselClearance.current),
    ) {
        // Owner, 23 Nov 2026: one +, and the rest in ⋮.
        item {
            PageHeader(eyebrow = "Your Diary", title = "Cases", actions = {
                PlainIcon(Icons.Outlined.Add, "Add By Case Number") { byNumber = true }
                OverflowMenu(listOf("Folders And Tags" to { managing = true }, "What The Symbols Mean" to { legend = true }))
            })
        }
        item {
            com.legumlex.client.ui.components.LegumTextField(query.q, { change(query.copy(q = it)) }, "Search Cases", Modifier.fillMaxWidth().padding(top = 10.dp), leadingIcon = Icons.Outlined.Search,
                trailing = {
                    val n = activeFilters(query)
                    Box {
                        androidx.compose.material3.IconButton({ filtering = true }, Modifier.semantics { contentDescription = if (n > 0) "Filters, $n on" else "Filters" }) {
                            Icon(Icons.Outlined.FilterList, null, tint = if (n > 0) Lex.colors.foreground else Lex.colors.mutedForeground)
                        }
                        if (n > 0) Box(Modifier.align(Alignment.TopEnd).padding(6.dp).size(16.dp).clip(androidx.compose.foundation.shape.CircleShape).background(Lex.colors.foreground), contentAlignment = Alignment.Center) {
                            Text("$n", fontSize = 10.sp, color = Lex.colors.background)
                        }
                    }
                })
        }
        item {
            StatusSegments(filters?.counts.orEmpty(), query.filter.takeIf { f -> STATUS_SEGMENTS.any { it.first == f } } ?: "ongoing") { change(query.copy(filter = it)) }
        }
        if (query.q.isNotBlank()) item { NoteLine(SEARCH_ALL_NOTE) }
        listSavedAt?.let { at -> item { NoteLine(BoardDates.savedLabel(at, today) + ". Connect to refresh.") } }
        val p = page
        when {
            error != null && p == null -> item { LexCard { LexEmpty("The Cases Could Not Be Opened", error.orEmpty(), icon = Icons.Outlined.ErrorOutline, action = { LegumSecondaryButton("Try Again", { error = null; tick++ }) }) } }
            p == null -> item { Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(strokeWidth = 2.dp, color = Lex.colors.mutedForeground) } }
            p.items.isEmpty() -> item { Text(if (query == CASES_START) "No cases yet." else "No case matches.", style = MaterialTheme.typography.bodyMedium, color = Lex.colors.mutedForeground) }
            else -> {
                uniqueItems(p.items, { it.id }) { c ->
                    val ex = c.id in open
                    CaseRow(c, today, { onOpenCase(c.id) }, expanded = ex, onToggle = { open = if (ex) open - c.id else open + c.id })
                }
                pagerLine(p)?.let { line ->
                    item {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(line, style = MaterialTheme.typography.bodySmall, color = Lex.colors.secondaryForeground, modifier = Modifier.weight(1f))
                            if (p.offset > 0) TextButton({ offset = maxOf(0, p.offset - CASES_PAGE) }) { Text("Previous") }
                            if (p.offset + CASES_PAGE < p.total) TextButton({ offset = p.offset + CASES_PAGE }) { Text("Next") }
                        }
                    }
                }
            }
        }
    }
    if (filtering) CaseFilterSheet(filters, query, change) { filtering = false }
}

/**
 * One case as a list row (owner, 23 Nov 2026: minimal, list-like, colour as the symbol): the number bold with the next date and its mark
 * on the right; the parties; the court small and muted with the folder and #tags. A watched case is tinted green with a green start
 * edge; Needs Your Eye or a recent move gives a red edge. A hairline under it; the whole row opens the case.
 */
@Composable
internal fun CaseRow(c: BoardCase, today: java.time.LocalDate, onClick: () -> Unit, expanded: Boolean = false, onToggle: (() -> Unit)? = null) {
    // Owner, 23 Nov 2026: plain card tiles, radius 8, 8dp apart; the status in the 4dp left edge alone (red, black, green, grey).
    // Owner, 24 Nov 2026 ("symmetry and geometry"): the hearing row's own geometry. The case number in the date block's column and rule
    // (type, number, year), the badge, title and court with the hearing text's insets, and the next date in a mirrored block on the right.
    // No toggle icon: with a toggle the whole card opens and closes (Open Case goes to the case); without one (Days Ahead) a tap opens it.
    // Lines and the edge are drawn behind, so the tile needs no intrinsic measurement.
    val edge = edgeColor(rowEdge(c, today))
    val rule = Lex.colors.border
    val no = caseNoBlock(c.caseNo, c.heading)
    val next = BoardDates.parse(c.nextDate)
    val red = next != null && (next.isBefore(today) || movedToday(c, today))
    val nextInk = if (red) Lex.colors.danger.solid else Lex.colors.foreground
    Column(
        Modifier.padding(bottom = 8.dp).fillMaxWidth().clip(RoundedCornerShape(8.dp))
            .background(Lex.colors.card).drawBehind { drawRect(edge, size = Size(4.dp.toPx(), size.height)) }
            .clickable(role = androidx.compose.ui.semantics.Role.Button, onClick = onToggle ?: onClick)
            .semantics {
                contentDescription = rowSpeech(c, today)
                if (onToggle != null) stateDescription = if (expanded) "Open" else "Closed"
            },
    ) {
        Row(
            Modifier.fillMaxWidth().drawBehind {
                val l = (CARD_INSET + TL_RULE_X).dp.toPx(); val r = size.width - (CARD_INSET + TL_RULE_X).dp.toPx(); val w = 1.dp.toPx()
                drawLine(rule, androidx.compose.ui.geometry.Offset(l, 0f), androidx.compose.ui.geometry.Offset(l, size.height), w)
                drawLine(rule, androidx.compose.ui.geometry.Offset(r, 0f), androidx.compose.ui.geometry.Offset(r, size.height), w)
            }.padding(horizontal = CARD_INSET.dp, vertical = 12.dp),
            verticalAlignment = Alignment.Top,
        ) {
            // Left: the case number as the hearing date block is set ("CS" small, "777" large, "2021" small), centred both ways.
            Column(Modifier.width(TL_DATE_COL.dp).align(Alignment.CenterVertically), horizontalAlignment = Alignment.CenterHorizontally) {
                if (no.type.isNotEmpty()) Text(no.type.uppercase(), style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold, color = Lex.colors.secondaryForeground,
                    letterSpacing = 1.sp, maxLines = 1, softWrap = false)
                Text(no.number, style = MaterialTheme.typography.headlineSmall.copy(fontSize = caseNoFontSp(no.number.length).sp), fontWeight = FontWeight.Bold,
                    color = Lex.colors.foreground, maxLines = 1, softWrap = false, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                if (no.year.isNotEmpty()) Text(no.year, style = MaterialTheme.typography.bodySmall, color = Lex.colors.mutedForeground, maxLines = 1)
            }
            Spacer(Modifier.width(TL_TEXT_GAP.dp))
            // Middle: the hearing text's insets; the badge, the title, the court.
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                lastHeardBadge(c.lastDate, today)?.let { b ->
                    Text(b, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = Lex.colors.secondaryForeground, maxLines = 1,
                        modifier = Modifier.clip(RoundedCornerShape(4.dp)).background(Lex.colors.muted).padding(horizontal = 6.dp, vertical = 2.dp))
                }
                Text(partiesText(c, Lex.colors.mutedForeground), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, color = Lex.colors.foreground)
                courtLine(c).takeIf { it.isNotBlank() }?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = Lex.colors.mutedForeground, maxLines = 2,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis) }
            }
            Spacer(Modifier.width(TL_TEXT_GAP.dp))
            // Right: the next date, mirrored ("12" over "DEC"), its mark under it; red when moved or passed; none: a dash, muted.
            Column(Modifier.width(TL_DATE_COL.dp).align(Alignment.CenterVertically), horizontalAlignment = Alignment.CenterHorizontally) {
                val words = dateWords(c)
                if (next == null && words != null) Text(words, style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 0.sp), fontWeight = FontWeight.SemiBold,
                    color = Lex.colors.secondaryForeground, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                else if (next == null) Text("—", style = MaterialTheme.typography.headlineSmall, color = Lex.colors.mutedForeground)
                else {
                    Text(next.dayOfMonth.toString().padStart(2, '0'), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, color = nextInk)
                    Text(next.month.getDisplayName(java.time.format.TextStyle.SHORT, java.util.Locale.ENGLISH).uppercase(), style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold, color = if (red) nextInk else Lex.colors.secondaryForeground)
                    if (next.year != today.year) Text("${next.year}", style = MaterialTheme.typography.bodySmall, color = Lex.colors.mutedForeground)
                    c.dateMark?.let { Text(it, style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 0.sp), fontWeight = FontWeight.SemiBold,
                        color = Lex.colors.secondaryForeground, textAlign = androidx.compose.ui.text.style.TextAlign.Center) }
                    dateMark(c, today)?.let { Spacer(Modifier.height(4.dp)); SymbolIcon(it, 14.dp) }
                }
            }
        }
        if (expanded) {
            androidx.compose.material3.HorizontalDivider(color = rule)
            Column(Modifier.fillMaxWidth().padding(horizontal = CARD_INSET.dp, vertical = 12.dp)) {
                // Owner, 24 Nov 2026 ("Next date + purpose"): the next listing, its purpose and the days to go; red when moved or within 2 days.
                val line = openNextLine(c, today)
                Text(line?.first ?: noNextDate(c), style = MaterialTheme.typography.bodyMedium,
                    fontWeight = if (line != null) FontWeight.SemiBold else null,
                    color = when { line == null -> Lex.colors.mutedForeground; line.second -> Lex.colors.danger.solid; else -> Lex.colors.foreground },
                    modifier = Modifier.padding(bottom = 10.dp))
                LegumPrimaryButton("Open Case", onClick)
            }
        }
    }
}

/** The card's inner side inset: the hearings card's own (its LexCard rows sit 12dp in), after the 4dp status edge. */
internal const val CARD_INSET = 12

/** A case number set like a date block: "CS/777/2021" gives type CS, number 777, year 2021; another form is the number whole; none, the CNR. */
internal data class CaseNoBlock(val type: String, val number: String, val year: String)

internal fun caseNoBlock(caseNo: String, fallback: String): CaseNoBlock {
    val m = Regex("""^\s*(.+?)\s*/\s*(\w+)\s*/\s*(\d{4})\s*$""").find(caseNo)
    if (m != null) return CaseNoBlock(m.groupValues[1], m.groupValues[2], m.groupValues[3])
    if (caseNo.isNotBlank()) return CaseNoBlock("", caseNo.trim(), "")
    return cnrBlock(fallback.trim())
}

/**
 * No case number yet (REQ-051 polish): "CNR" small, then the CNR's tail whole, never cut. A CNR (4 letters, 2 digits of court, a 6-digit
 * serial, the 4-digit year) gives its serial and year, as the number and year of a case number; another form gives its last 6 characters.
 */
internal fun cnrBlock(cnr: String): CaseNoBlock {
    if (cnr.isEmpty()) return CaseNoBlock("", "", "")
    val m = Regex("""^[A-Za-z]{4}\d{2}(\d{6})(\d{4})$""").find(cnr)
    return if (m != null) CaseNoBlock("CNR", m.groupValues[1], m.groupValues[2]) else CaseNoBlock("CNR", cnr.takeLast(6), "")
}

/** The number's size in the 56dp block: the hearing day's 24sp for up to 3 characters, then smaller so it never wraps. */
internal fun caseNoFontSp(len: Int): Int = when {
    len <= 3 -> 24
    len == 4 -> 20
    len == 5 -> 17
    len == 6 -> 14
    len <= 8 -> 12
    else -> 9
}

/** "today", "tomorrow", "in 9 days" (a date to come; a date gone by is read by [openNextLine] as listed, with no new date yet). */
internal fun daysToGo(d: java.time.LocalDate, today: java.time.LocalDate): String = when (val n = java.time.temporal.ChronoUnit.DAYS.between(today, d)) {
    0L -> "today"
    1L -> "tomorrow"
    else -> "in $n days"
}

/** Red when the date was just moved (the list's Moved mark, date_moved_on) or is within 2 days. */
internal fun nextIsUrgent(c: BoardCase, d: java.time.LocalDate, today: java.time.LocalDate): Boolean =
    movedToday(c, today) || java.time.temporal.ChronoUnit.DAYS.between(today, d) <= 2

/**
 * The open card's line and whether it is red; null when no next date is known. A date to come: "Next: 3 Dec · Arguments · in 9 days". A date gone by is
 * not "next": "Listed 8 Nov · Appearance · no new date yet", always red (the counsel must find the new date).
 */
internal fun openNextLine(c: BoardCase, today: java.time.LocalDate): Pair<String, Boolean>? {
    val d = BoardDates.parse(c.nextDate) ?: return null
    val when_ = BoardDates.short(d, today)
    return if (d.isBefore(today)) listedLine(d, today, c.stage) to true
    else listOf("Next: $when_", c.stage.trim(), daysToGo(d, today)).filter { it.isNotEmpty() }.joinToString(" · ") to nextIsUrgent(c, d, today)
}

/** The open card's line for a case with no next date: the registry's silence, once the court's record was read; else plain. */
internal fun noNextDate(c: BoardCase): String =
    c.unconfirmed?.let(::unconfirmedLine) ?: c.dateText ?: if (c.hasCnr && c.readAt != null && !c.disposed) "Next date isn't updated yet." else "No next date yet"

/** The badge above the title: "Last heard 12 Nov" (the year added when it is not this year's); none without a last date. */
internal fun lastHeardBadge(lastDate: String?, today: java.time.LocalDate): String? =
    BoardDates.show(lastDate, today).takeIf { it.isNotBlank() }?.let { "Last heard $it" }

/** The row's third line: the court, then the folder and the #tags. */
internal fun courtLine(c: BoardCase): String = listOf(c.courtShown, c.folder?.name.orEmpty(), tagsLine(c)).filter { it.isNotBlank() }.joinToString(" · ")

/** What a screen reader says for a row: the case, its next date and mark, and whether it is watched. */
internal fun rowSpeech(c: BoardCase, today: java.time.LocalDate): String =
    listOfNotNull(c.heading, nextLine(c, today), dateMark(c, today)?.label, if (c.morningCheck) "Watched" else null).joinToString(". ")

/** Court, Folder and Tag in a sheet (the filter icon), the server's options with their counts; Clear sets all three back. */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
private fun CaseFilterSheet(f: BoardFilters?, q: CaseQuery, onChange: (CaseQuery) -> Unit, onClose: () -> Unit) {
    androidx.compose.material3.ModalBottomSheet(onDismissRequest = onClose, sheetState = androidx.compose.material3.rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = Lex.colors.card) {
        Column(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, bottom = 24.dp).navigationBarsPadding()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Filters", style = MaterialTheme.typography.titleMedium, color = Lex.colors.foreground, modifier = Modifier.weight(1f))
                if (activeFilters(q) > 0) TextButton({ onChange(q.copy(court = "", folder = "", tag = 0)) }) { Text("Clear") }
            }
            Spacer(Modifier.height(8.dp))
            val fs = f ?: BoardFilters(emptyMap(), emptyList(), emptyList(), emptyList())
            com.legumlex.client.ui.components.WizardDropdown("Court", listOf("" to "Every Court") + courtOptions(fs).map { it.value to "${it.name} (${creditsText(it.cases ?: 0)})" }, q.court) { onChange(q.copy(court = it)) }
            com.legumlex.client.ui.components.WizardDropdown("Folder", listOf("" to "Every Folder") + folderOptions(fs).map { it.value to (it.name + (it.cases?.let { n -> " (${creditsText(n)})" } ?: "")) }, q.folder) { onChange(q.copy(folder = it)) }
            com.legumlex.client.ui.components.WizardDropdown("Tag", listOf("0" to "Every Tag") + tagOptions(fs).map { it.value to "${it.name} (${creditsText(it.cases ?: 0)})" }, q.tag.toString()) { onChange(q.copy(tag = it.toIntOrNull() ?: 0)) }
            LegumPrimaryButton("Show Cases", onClose)
        }
    }
}

/** The CNR row: a hand case has none yet (the web's own words). */
internal fun cnrLine(c: BoardCase): String = if (c.hasCnr) c.cnr else "Not yet. This case was added by hand."

/** A cost to show: 0 means the server has none set (it refuses with cost_unset), so no figure is shown. */
internal fun shownCost(cost: Int?): Int? = cost?.takeIf { it > 0 }

/** A board case's source as a label: the server's keys (cnr, import, hand, sheet). */
internal fun sourceLabel(s: String): String =
    mapOf("cnr" to "CNR", "import" to "Import", "hand" to "By Hand", "sheet" to "Sheet")[s] ?: s.replaceFirstChar { it.uppercase() }

/** "1 Credit" / "5 Credits", for a button label. */
internal fun creditsTitle(n: Int): String = creditsLabel(n).replaceFirstChar { it.uppercase() }.replace(" credit", " Credit")

/** A Date History row's label as the server words it; a date that was replaced, rejected or never adopted is marked "Replaced", as on the web. */
internal fun historyLabel(r: DateHistoryRow): String =
    r.label.ifBlank { r.source.replaceFirstChar { it.uppercase() } } + if (r.superseded) " · Replaced" else ""

/** Share Summary (REQ-038 038.6): the server's text to read first, then Copy or the share sheet. No link, no note. */
@Composable
private fun ShareSummaryDialog(text: String, onClose: () -> Unit) {
    val context = LocalContext.current
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("Share Summary") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("What You Will Share", style = MaterialTheme.typography.labelMedium, color = Lex.colors.mutedForeground)
                androidx.compose.foundation.text.selection.SelectionContainer {
                    Text(text, style = MaterialTheme.typography.bodyMedium, color = Lex.colors.foreground,
                        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(6.dp)).background(Lex.colors.muted).padding(12.dp))
                }
                Text(SHARE_NOTE, style = MaterialTheme.typography.bodySmall, color = Lex.colors.secondaryForeground)
            }
        },
        confirmButton = {
            TextButton({
                val cm = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                cm.setPrimaryClip(android.content.ClipData.newPlainText("Case Summary", text))
                Toast.makeText(context, "Copied.", Toast.LENGTH_SHORT).show()
            }) { Text("Copy The Text") }
        },
        dismissButton = {
            Row {
                TextButton(onClose) { Text("Close") }
                TextButton({
                    val send = android.content.Intent(android.content.Intent.ACTION_SEND).apply { type = "text/plain"; putExtra(android.content.Intent.EXTRA_TEXT, text) }
                    context.startActivity(android.content.Intent.createChooser(send, "Share Summary"))
                }) { Text("Share") }
            }
        },
    )
}

/** The web's line under the preview. */
internal const val SHARE_NOTE = "No link and no note of yours goes with it."




/** The Cases list's state, held by the screen's back-stack entry so it survives opening a case and coming back. */
class CasesListModel : androidx.lifecycle.ViewModel() {
    var query by mutableStateOf(CASES_START)
    var offset by mutableStateOf(0)
    var page by mutableStateOf<CasePage?>(null)
    var filters by mutableStateOf<BoardFilters?>(null)
    var listSavedAt by mutableStateOf<Long?>(null)
    var open by mutableStateOf(setOf<Int>())
    val listState = androidx.compose.foundation.lazy.LazyListState()
}

/**
 * The four status segments, sharing the full width with no scroll (owner, 23 Nov 2026): each its count, bold and larger, over a short
 * label; the chosen one filled ink with white text. Read aloud with the long name and the count.
 */
@Composable
internal fun StatusSegments(counts: Map<String, Int>, selected: String, onSelect: (String) -> Unit) {
    val shape = RoundedCornerShape(8.dp)
    Row(Modifier.fillMaxWidth().padding(vertical = 10.dp).height(androidx.compose.foundation.layout.IntrinsicSize.Min).clip(shape).border(1.dp, Lex.colors.input, shape)) {
        STATUS_SEGMENTS.forEachIndexed { i, (key, long) ->
            if (i > 0) Box(Modifier.width(1.dp).fillMaxHeight().background(Lex.colors.input))
            val on = key == selected
            val n = counts[key] ?: 0
            Column(
                Modifier.weight(1f).background(if (on) Lex.colors.foreground else Lex.colors.card).clickable { onSelect(key) }
                    .semantics { contentDescription = "$long, ${creditsText(n)}" + if (on) ", selected" else "" }.padding(vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(creditsText(n), style = MaterialTheme.typography.titleMedium, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
                    color = if (on) androidx.compose.ui.graphics.Color.White else Lex.colors.foreground)
                Text(SEGMENT_SHORT[key] ?: long, style = MaterialTheme.typography.bodySmall, maxLines = 1,
                    color = if (on) androidx.compose.ui.graphics.Color.White else Lex.colors.secondaryForeground)
            }
        }
    }
}
