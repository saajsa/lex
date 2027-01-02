package com.legumlex.client.feature.associate

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.zIndex
import com.legumlex.client.data.team.MePerson
import com.legumlex.client.feature.board.CounselHome
import com.legumlex.client.feature.board.CountBadge
import com.legumlex.client.feature.board.DarkPanel
import com.legumlex.client.feature.board.Fold
import com.legumlex.client.feature.board.HomeTile
import com.legumlex.client.feature.board.NotchPanel
import com.legumlex.client.feature.board.PanelInk
import com.legumlex.client.feature.board.RangeDay
import com.legumlex.client.feature.board.WeekCurve
import com.legumlex.client.feature.board.YearTicks
import com.legumlex.client.feature.board.YearsBadge
import com.legumlex.client.feature.board.yearTicks
import com.legumlex.client.ui.components.LegumSecondaryButton
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.legumlex.client.data.team.BoardTeam
import com.legumlex.client.feature.board.BoardAlert
import com.legumlex.client.feature.board.BoardCase
import com.legumlex.client.feature.board.BoardDates
import com.legumlex.client.feature.board.BoardListing
import com.legumlex.client.feature.board.BoardOrder
import com.legumlex.client.feature.board.BoardRepository
import com.legumlex.client.feature.board.boardMessage
import com.legumlex.client.feature.consultations.apiError
import com.legumlex.client.feature.board.orderLabel
import com.legumlex.client.ui.components.KeyValueRow
import com.legumlex.client.ui.components.LexCard
import com.legumlex.client.ui.theme.Display
import com.legumlex.client.ui.theme.Lex
import androidx.compose.material.icons.outlined.Description

/**
 * REQ-184 B: the office's Home in the pattern of the counsel's Home (the same panels, tiles and curve), view only. [since] is
 * when the person joined this office.
 */
@Composable
fun AssocHome(
    team: BoardTeam, since: String?, person: MePerson?, head: @Composable () -> Unit,
    openCase: (Int) -> Unit, allCases: () -> Unit, calendar: () -> Unit, alerts: () -> Unit, reread: () -> Unit,
) {
    val context = LocalContext.current
    val repo = remember { BoardRepository(context) }
    val today = BoardDates.today()
    var home by remember { mutableStateOf<CounselHome?>(null) }
    var days by remember { mutableStateOf<List<RangeDay>?>(null) }
    var news by remember { mutableStateOf<List<BoardAlert>?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var tick by remember { mutableStateOf(0) }
    LaunchedEffect(tick, team.sees) {
        error = null
        reread()
        if (!team.sees.cases && !team.sees.list) return@LaunchedEffect
        // A refusal keeps nothing read before it; only a lost connection does.
        fun failed(e: Throwable) {
            if (e.apiError().http == 403) { home = null; days = null; news = null }
            error = e.boardMessage()
        }
        if (!team.sees.list) days = null
        if (!team.sees.cases) news = null
        repo.home().onSuccess { home = it }.onFailure(::failed)
        if (team.sees.list) repo.range(BoardDates.api(today), BoardDates.api(today.plusDays(29))).onSuccess { days = it.days }.onFailure(::failed)
        if (team.sees.cases) repo.alerts().onSuccess { news = it }.onFailure { if (it.apiError().http == 403) news = null }
    }
    com.legumlex.client.feature.board.RefreshOnResumeAndRollover { tick++ }
    androidx.compose.runtime.DisposableEffect(Unit) { com.legumlex.client.feature.board.HomeBand.dark.value = true; onDispose { com.legumlex.client.feature.board.HomeBand.dark.value = false } }
    // A right taken away while the page is open takes what was read under it off the screen at once.
    val shown = shownDays(days, team.sees)
    val month = shown?.let { listedFrom(it, today, 30) }
    Column(Modifier.fillMaxSize().background(PanelInk)) {
        head()
        Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(bottom = com.legumlex.client.ui.navigation.LocalCounselClearance.current)) {
            IdentityPanel(team, since, person, home, month, Modifier.zIndex(1f))
            DarkPanel {
                val onInk = Color(0xFFFAFAFA)
                val soft = onInk.copy(alpha = 0.6f)
                if (!team.sees.cases && !team.sees.list) Text("The cases of this workspace are not open to you.", fontSize = 14.sp, color = onInk)
                error?.let {
                    Text(it, fontSize = 14.sp, color = onInk)
                    LegumSecondaryButton("Try Again", { tick++ })
                }
                if (home == null && error == null && (team.sees.cases || team.sees.list)) CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp, color = soft)
                month?.let { per ->
                    val week = per.take(7)
                    val most = maxOf(1, week.max())
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Next Seven Days", fontSize = 14.sp, color = onInk.copy(alpha = 0.75f))
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("${week.sum()}", Modifier.alignByBaseline(), fontFamily = Display, fontWeight = FontWeight.Bold, fontSize = 36.sp, color = onInk)
                            Text(if (week.sum() == 1) "hearing" else "hearings", Modifier.alignByBaseline(), fontSize = 13.sp, color = onInk.copy(alpha = 0.75f))
                        }
                        Text(nextLine(per, today), fontSize = 12.sp, color = soft)
                        WeekCurve(
                            week.map { maxOf(0.03f, it.toFloat() / most) }, 0,
                            week.mapIndexed { i, n ->
                                val day = today.plusDays(i.toLong()).dayOfWeek.getDisplayName(java.time.format.TextStyle.FULL, java.util.Locale.ENGLISH)
                                day.take(1) to "$day: $n listed"
                            },
                        )
                    }
                }
                assocTiles(team.sees, home, news, today).chunked(2).forEach { pair ->
                    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        pair.forEach { t ->
                            val open = when (t.kind) { AssocTileKind.Diary -> allCases; AssocTileKind.Month, AssocTileKind.Moved -> calendar; AssocTileKind.Alerts -> alerts }
                            HomeTile(t.title, t.number, t.unit, t.line, Modifier.weight(1f).fillMaxHeight(), open, t.gold)
                        }
                        if (pair.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
                shown?.let { ahead(it, today) }?.let { a ->
                    Column {
                        Text("Next Hearings", Modifier.padding(bottom = 8.dp), fontSize = 14.sp, color = onInk.copy(alpha = 0.75f))
                        // The team's own hearing card, in its dark colours on the dark panel.
                        CompositionLocalProvider(com.legumlex.client.ui.theme.LocalLexColors provides com.legumlex.client.ui.theme.DarkLexColors) {
                            a.next.forEach { c -> com.legumlex.client.feature.team.counsel.HearingCard(c.title.ifBlank { c.heading }, c.heading, c.nextDate, if (team.sees.cases) ({ openCase(c.id) }) else null) }
                        }
                    }
                }
            }
        }
    }
}

/** The light panel: who is signed in, what is theirs to show, and the ring of the next 30 days. */
@Composable
private fun IdentityPanel(team: BoardTeam, since: String?, person: MePerson?, home: CounselHome?, month: List<Int>?, modifier: Modifier) {
    var open by rememberSaveable { mutableStateOf(false) }
    val ink = Lex.colors.foreground
    val soft = Lex.colors.mutedForeground
    val me = home?.me
    val name = me?.name?.ifBlank { null } ?: person?.name.orEmpty()
    NotchPanel(open, { open = !open }, modifier) {
        val ring = if (maxWidth >= 340.dp) 112.dp else 96.dp
        Column(Modifier.fillMaxWidth().padding(start = 20.dp, top = 20.dp, end = 20.dp, bottom = 36.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Box(Modifier.size(56.dp).clip(CircleShape).background(com.legumlex.client.feature.board.CounselGold), contentAlignment = Alignment.Center) {
                    Text(name.split(' ').filter { it.isNotBlank() }.take(2).joinToString("") { it.take(1).uppercase() }, fontWeight = FontWeight.Medium, fontSize = 20.sp, color = Color(0xFF09090B))
                }
                Column(Modifier.weight(1f)) {
                    if (name.isNotBlank()) Text(name, fontWeight = FontWeight.Medium, fontSize = 17.sp, lineHeight = 22.sp, color = ink)
                    Text(team.roleName, fontSize = 13.sp, lineHeight = 18.sp, color = soft)
                    Text("View Only", fontSize = 13.sp, lineHeight = 18.sp, color = soft)
                }
            }
            Box(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(end = if (month != null) ring + 8.dp else 0.dp)) {
                    // A clerk, and a junior with no number sent: since when, and how many cases are open. Else the enrolment (years only once approved).
                    if (team.role == "clerk" || (home != null && me?.number.isNullOrBlank())) {
                        val words = sinceWords(since)
                        if (words.isNotEmpty()) {
                            Spacer(Modifier.height(28.dp))
                            Text("In this office since", fontSize = 12.sp, color = soft)
                            Text(words, fontSize = 26.sp, lineHeight = 34.sp, fontWeight = FontWeight.Light, color = ink)
                        }
                        home?.takeIf { team.sees.cases }?.let { CountBadge(it.tiles.ongoing, if (it.tiles.ongoing == 1) "Case\nOpen To You" else "Cases\nOpen To You") }
                    } else if (me != null && me.number.isNotBlank()) {
                        me.years?.let { y -> yearTicks(y).let { if (it > 0) YearTicks(it, ink) } }
                        Spacer(Modifier.height(14.dp))
                        Text("Enrolment", fontSize = 12.sp, color = soft)
                        Text(me.number, fontSize = 26.sp, lineHeight = 34.sp, fontWeight = FontWeight.Light, color = ink)
                        if (me.council.isNotBlank()) Text("Bar Council of ${me.council}", fontSize = 14.sp, color = ink)
                        me.years?.let { YearsBadge(it, open) }
                    }
                }
                if (month != null) Column(Modifier.align(Alignment.TopEnd).width(ring + 8.dp).padding(top = 16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    DaysRing(month, ring, ink)
                    Text("Hearings in the", Modifier.padding(top = 8.dp), fontSize = 14.sp, fontWeight = FontWeight.Medium, color = ink, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                    @OptIn(ExperimentalLayoutApi::class)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally)) {
                        Text("next", fontSize = 14.sp, fontWeight = FontWeight.Medium, color = ink)
                        Text("30 days", Modifier.clip(RoundedCornerShape(4.dp)).background(com.legumlex.client.feature.board.CounselGold).padding(horizontal = 6.dp),
                            fontSize = 14.sp, fontWeight = FontWeight.Medium, color = Color(0xFF141414))
                    }
                }
            }
            if (team.readUntil != null) Text("You can read this workspace until ${team.readUntil}.", Modifier.padding(top = 12.dp), fontSize = 13.sp, color = ink)
            team.lastDay?.let { Text("Your last day: ${shortDay(it)}", Modifier.padding(top = 8.dp), fontSize = 13.sp, color = ink) }
            Fold(open, ink, listOf("Email" to person?.email.orEmpty(), "Mobile" to person?.mobile.orEmpty()).filter { it.second.isNotBlank() })
        }
    }
}

/** Thirty ticks, one a day from today, and the number of hearings in the middle. */
@Composable
private fun DaysRing(month: List<Int>, size: androidx.compose.ui.unit.Dp, ink: Color) {
    val ticks = ringTicks(month)
    Box(Modifier.size(size).clearAndSetSemantics { contentDescription = "${month.sum()} hearings in the next 30 days" }, contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val mid = Offset(this.size.width / 2f, this.size.height / 2f)
            val outer = this.size.width / 2f - 2.dp.toPx()
            ticks.forEachIndexed { i, t ->
                val a = Math.toRadians(i * 360.0 / ticks.size - 90.0)
                val d = Offset(Math.cos(a).toFloat(), Math.sin(a).toFloat())
                val colour = when (t) { RingTick.Hearing -> com.legumlex.client.feature.board.CounselGold; RingTick.Week -> ink; RingTick.Later -> ink.copy(alpha = 0.3f) }
                drawLine(colour, mid + d * (outer - 13.dp.toPx()), mid + d * outer, strokeWidth = (if (t == RingTick.Hearing) 4.dp else 3.dp).toPx(), cap = StrokeCap.Round)
            }
        }
        Text("${month.sum()}", fontSize = 28.sp, fontWeight = FontWeight.Light, color = ink)
    }
}

/** Mock 42: one case, read only. No notes, no prices; orders only with the right, and only those already kept. */
@Composable
fun AssocCase(team: BoardTeam, id: Int, head: @Composable () -> Unit, openOrder: (Int, String) -> Unit) {
    val context = LocalContext.current
    val repo = remember { BoardRepository(context) }
    val today = BoardDates.today()
    var c by remember { mutableStateOf<BoardCase?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var tick by remember { mutableStateOf(0) }
    LaunchedEffect(id, tick) { repo.caseOrSaved(id).onSuccess { c = it.first; error = null }.onFailure { error = it.boardMessage() } }
    Page(head) {
        val x = c
        if (x == null) {
            if (error == null) Says("…") else { Refusal(error); AssocSecondary("Try Again", { tick++ }) }
            return@Page
        }
        Title(com.legumlex.client.feature.board.partiesText(x, Color.Unspecified).text.ifBlank { x.heading }, "${team.roleName}, View Only")
        LexCard {
            KeyValueRow("Case No.", x.heading, strong = true)
            if (x.courtDesig.isNotBlank() || x.court.isNotBlank()) KeyValueRow("Court", x.courtDesig.ifBlank { x.court })
            BoardDates.parse(x.nextDate)?.let { KeyValueRow("Next Date", BoardDates.short(it, today)) }
            if (x.stage.isNotBlank()) KeyValueRow("Stage", x.stage)
        }
        val orders = team.sees.orders
        // Only a kept order opens: getting one from the court is the counsel's.
        fun kept(o: BoardOrder) = orders && (o.fetched || o.held)
        if (x.record.listings.isNotEmpty()) {
            Section("Hearings")
            LexCard {
                x.record.listings.forEach { l: BoardListing ->
                    KeyValueRow(BoardDates.parse(l.date)?.let { BoardDates.short(it, today) } ?: l.date, listOfNotNull(l.purpose.takeIf { it.isNotBlank() }, l.outcome).joinToString(", "))
                }
            }
        }
        val kept = (x.record.listings.flatMap { it.orders } + x.record.orders).distinctBy { it.openId }.filter(::kept)
        if (kept.isNotEmpty()) {
            Section("Orders")
            kept.forEach { o -> PickRow(androidx.compose.material.icons.Icons.Outlined.Description, orderLabel(o)) { openOrder(o.openId, orderLabel(o)) } }
        }
        if (!orders) Says("No orders, notes or credits are shown here.")
    }
}
