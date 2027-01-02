package com.legumlex.client.feature.associate

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import com.legumlex.client.feature.board.readOnlyOrder
import com.legumlex.client.feature.board.movedToday
import com.legumlex.client.feature.board.dateMark
import com.legumlex.client.feature.board.Sym
import com.legumlex.client.feature.board.NextCase
import com.legumlex.client.feature.board.HearingsSection
import com.legumlex.client.feature.board.CaseDetailsSheet
import com.legumlex.client.feature.board.CaseCard
import androidx.compose.material3.IconButton
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import com.legumlex.client.data.api.ApiClient
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.material3.Icon
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.Icons
import androidx.compose.foundation.border
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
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
import com.legumlex.client.feature.board.BoardRepository
import com.legumlex.client.feature.board.boardMessage
import com.legumlex.client.feature.consultations.apiError
import com.legumlex.client.feature.board.orderLabel
import com.legumlex.client.ui.theme.Lex

/**
 * REQ-184 C: the junior's or clerk's Home: no head bar, the office and a welcome on the light panel, then the four tiles. View only.
 * [since] is when the person joined this office.
 */
@Composable
fun AssocHome(
    team: BoardTeam, since: String?, person: MePerson?, offices: () -> Unit, profile: () -> Unit,
    allCases: () -> Unit, calendar: () -> Unit, alerts: () -> Unit, reread: () -> Unit,
) {
    val context = LocalContext.current
    val repo = remember { BoardRepository(context) }
    val today = BoardDates.today()
    var home by remember { mutableStateOf<CounselHome?>(null) }
    var news by remember { mutableStateOf<List<BoardAlert>?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var tick by remember { mutableStateOf(0) }
    LaunchedEffect(tick, team.sees) {
        error = null
        reread()
        if (!team.sees.cases) news = null
        if (!team.sees.cases && !team.sees.list) return@LaunchedEffect
        // A refusal keeps nothing read before it; only a lost connection does.
        repo.home().onSuccess { home = it }.onFailure {
            if (it.apiError().http == 403) { home = null; news = null }
            error = it.boardMessage()
        }
        if (team.sees.cases) repo.alerts().onSuccess { news = it }.onFailure { if (it.apiError().http == 403) news = null }
    }
    com.legumlex.client.feature.board.RefreshOnResumeAndRollover { tick++ }
    androidx.compose.runtime.DisposableEffect(Unit) { com.legumlex.client.feature.board.HomeBand.dark.value = true; onDispose { com.legumlex.client.feature.board.HomeBand.dark.value = false } }
    Column(Modifier.fillMaxSize().background(PanelInk)) {
        // The panel starts under the status bar: the strip behind the clock is the panel's colour.
        Spacer(Modifier.fillMaxWidth().background(Lex.colors.card).windowInsetsTopHeight(WindowInsets.statusBars))
        Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(bottom = com.legumlex.client.ui.navigation.LocalCounselClearance.current)) {
            IdentityPanel(team, since, person, home, today, offices, profile, Modifier.zIndex(1f))
            DarkPanel {
                val onInk = Color(0xFFFAFAFA)
                if (!team.sees.cases && !team.sees.list) Text("The cases of this workspace are not open to you.", fontSize = 14.sp, color = onInk)
                error?.let {
                    Text(it, fontSize = 14.sp, color = onInk)
                    LegumSecondaryButton("Try Again", { tick++ })
                }
                if (home == null && error == null && (team.sees.cases || team.sees.list)) CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp, color = onInk.copy(alpha = 0.6f))
                assocTiles(team.sees, home, news, today).chunked(2).forEach { pair ->
                    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        pair.forEach { t ->
                            val open = when (t.kind) { AssocTileKind.Diary -> allCases; AssocTileKind.Month, AssocTileKind.Moved -> calendar; AssocTileKind.Alerts -> alerts }
                            HomeTile(t.title, t.number, t.unit, t.line, Modifier.weight(1f).fillMaxHeight(), open, t.gold)
                        }
                        if (pair.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

/** The light panel: the office, the welcome, the role and the day, and what is theirs to show. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun IdentityPanel(
    team: BoardTeam, since: String?, person: MePerson?, home: CounselHome?, today: java.time.LocalDate,
    offices: () -> Unit, profile: () -> Unit, modifier: Modifier,
) {
    var open by rememberSaveable { mutableStateOf(false) }
    val context = LocalContext.current
    val ink = Lex.colors.foreground
    val soft = Lex.colors.secondaryForeground
    val serif = com.legumlex.client.feature.board.Cormorant
    val me = home?.me
    val name = me?.name?.ifBlank { null } ?: person?.name.orEmpty()
    val photo = rememberPhoto(person?.takeIf { it.photo }?.let { "me:${it.id}" }) { ApiClient.team(context).myFile("photo", person!!.id) }
    NotchPanel(open, { open = !open }, modifier) {
        Column(Modifier.fillMaxWidth().padding(start = 20.dp, top = 12.dp, end = 20.dp, bottom = 36.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Column(Modifier.weight(1f)) {
                    Text("Office Of", fontFamily = serif, fontStyle = FontStyle.Italic, fontWeight = FontWeight.SemiBold, fontSize = 18.sp, lineHeight = 19.sp, color = ink)
                    Text(team.counsel, fontFamily = serif, fontWeight = FontWeight.SemiBold, fontSize = 23.sp, lineHeight = 26.sp, color = ink)
                }
                Box(
                    Modifier.size(40.dp).clip(CircleShape).border(1.dp, Lex.colors.input, CircleShape).clickable(role = Role.Button, onClick = offices),
                    contentAlignment = Alignment.Center,
                ) { Icon(Icons.Outlined.SwapHoriz, "Your Workspaces", Modifier.size(22.dp), tint = ink) }
                Box(
                    Modifier.size(40.dp).clip(CircleShape).background(com.legumlex.client.feature.board.CounselGold).clickable(role = Role.Button, onClick = profile)
                        .semantics { contentDescription = "My Profile" },
                    contentAlignment = Alignment.Center,
                ) {
                    if (photo != null) androidx.compose.foundation.Image(photo.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                    else Text(name.split(' ').filter { it.isNotBlank() }.take(2).joinToString("") { it.take(1).uppercase() }, fontWeight = FontWeight.Medium, fontSize = 14.sp, color = Color(0xFF09090B))
                }
            }
            val first = name.trim().substringBefore(' ')
            Column(Modifier.padding(top = 24.dp).semantics(mergeDescendants = true) { heading() }) {
                Text(if (first.isEmpty()) "Welcome Back" else "Welcome Back,", fontWeight = FontWeight.Light, fontSize = 34.sp, lineHeight = 38.sp, letterSpacing = (-0.9).sp, color = ink)
                if (first.isNotEmpty()) Text(first, fontWeight = FontWeight.SemiBold, fontSize = 34.sp, lineHeight = 40.sp, letterSpacing = (-1).sp, color = ink)
            }
            FlowRow(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(team.roleName, fontWeight = FontWeight.Medium, fontSize = 14.sp, color = ink)
                Text("|", fontSize = 14.sp, color = Lex.colors.input, modifier = Modifier.clearAndSetSemantics {})
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(Icons.Outlined.CalendarMonth, null, Modifier.size(15.dp), tint = soft)
                    Text("Today, " + today.format(java.time.format.DateTimeFormatter.ofPattern("d MMMM", java.util.Locale.ENGLISH)), fontSize = 14.sp, color = soft)
                }
            }
            FlowRow(Modifier.fillMaxWidth().padding(top = 24.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                // The number the counsel accepted them with; without one (and for a clerk), since when.
                Column {
                    if (team.role != "clerk" && me != null && me.number.isNotBlank()) {
                        Text("Enrolment", fontSize = 14.sp, color = soft)
                        Text(me.number, fontSize = 26.sp, lineHeight = 34.sp, fontWeight = FontWeight.Light, color = ink)
                        val council = listOfNotNull(me.council.takeIf { it.isNotBlank() }?.let { "Bar Council of $it" }, me.years?.let { if (it == 1) "1 year" else "$it years" })
                        if (council.isNotEmpty()) Text(council.joinToString(", "), fontSize = 14.sp, color = soft)
                    } else if ((team.role == "clerk" || home != null) && sinceWords(since).isNotEmpty()) {
                        Text("In this office since", fontSize = 14.sp, color = soft)
                        Text(sinceWords(since), fontSize = 26.sp, lineHeight = 34.sp, fontWeight = FontWeight.Light, color = ink)
                    }
                }
                home?.takeIf { team.sees.cases }?.let {
                    Box(Modifier.align(Alignment.CenterVertically)) { CountBadge(it.tiles.ongoing, if (it.tiles.ongoing == 1) "Case\nOpen To You" else "Cases\nOpen To You") }
                }
            }
            if (team.readUntil != null) Text("You can read this workspace until ${team.readUntil}.", Modifier.padding(top = 12.dp), fontSize = 13.sp, color = ink)
            team.lastDay?.let { Text("Your last day: ${shortDay(it)}", Modifier.padding(top = 8.dp), fontSize = 13.sp, color = ink) }
            Fold(open, ink, listOf("Email" to person?.email.orEmpty(), "Mobile" to person?.mobile.orEmpty()).filter { it.second.isNotBlank() })
        }
    }
}

/** REQ-184: one case in the counsel's case page design, read only: the card, its details, the hearings with their kept orders. */
@Composable
fun AssocCase(team: BoardTeam, id: Int, back: () -> Unit, openOrder: (Int, String) -> Unit, openCase: (Int) -> Unit) {
    val context = LocalContext.current
    val repo = remember { BoardRepository(context) }
    val today = BoardDates.today()
    // Keyed by the case: the next-case arrow keeps this page and changes only [id], so nothing of the case before stays on it.
    var c by remember(id) { mutableStateOf<BoardCase?>(null) }
    var error by remember(id) { mutableStateOf<String?>(null) }
    var tick by remember { mutableStateOf(0) }
    var details by remember(id) { mutableStateOf(false) }
    var next by remember(id) { mutableStateOf<NextCase?>(null) }
    var nextTry by remember { mutableStateOf(0) }
    LaunchedEffect(id, tick) { repo.caseOrSaved(id).onSuccess { c = it.first; error = null }.onFailure { error = it.boardMessage() } }
    val disposed = c?.disposed
    LaunchedEffect(id, disposed, nextTry) { next = null; if (disposed != null) next = repo.nextInDiary(id, disposed) }
    Column(Modifier.fillMaxSize().background(Lex.colors.background)) {
        Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 4.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            IconButton(back, Modifier.size(40.dp)) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Back", tint = Lex.colors.foreground) }
            c?.let { x ->
                CaseCard(x, watchOn = false, watchEnabled = false, onWatch = null, next = next, onNext = openCase, onRetryNext = { nextTry++ },
                    onDetails = { details = true }, refreshLabel = "", onRefresh = null, connected = 0, onConnected = {})
            }
        }
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(start = 16.dp, top = 4.dp, end = 16.dp, bottom = com.legumlex.client.ui.navigation.LocalCounselClearance.current),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            val x = c
            if (x == null) {
                if (error == null) CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp, color = Lex.colors.mutedForeground)
                else { Refusal(error); AssocSecondary("Try Again", { tick++ }) }
            } else HearingsSection(
                x.record, x.highCourt, x.hasCnr, readLabel = "", onRead = null, enabled = false,
                onOpen = { o -> openOrder(o.openId, orderLabel(o)) }, onGet = {}, onAgain = {},
                nextDate = x.nextDate, mark = dateMark(x, today)?.takeIf { it != Sym.Undated }, moved = movedToday(x, today), disposed = x.disposed,
                readOnly = { readOnlyOrder(it, team.sees.orders) },
            )
            Spacer(Modifier.height(8.dp))
        }
    }
    c?.let { x -> if (details) CaseDetailsSheet(x, today, onDismiss = { details = false }) }
}
