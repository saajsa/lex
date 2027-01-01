package com.legumlex.client.feature.associate

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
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
import com.legumlex.client.feature.board.orderLabel
import com.legumlex.client.ui.components.KeyValueRow
import com.legumlex.client.ui.components.LexCard
import com.legumlex.client.ui.theme.Display
import com.legumlex.client.ui.theme.Lex
import androidx.compose.material.icons.outlined.Description

/** Mock 33: today in the counsel's diary, view only. */
@Composable
fun AssocHome(team: BoardTeam, head: @Composable () -> Unit, openCase: (Int) -> Unit, allCases: () -> Unit, alerts: () -> Unit) {
    val context = LocalContext.current
    val repo = remember { BoardRepository(context) }
    val today = BoardDates.today()
    var a by remember { mutableStateOf<Ahead?>(null) }
    var loaded by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var news by remember { mutableStateOf<List<BoardAlert>>(emptyList()) }
    var tick by remember { mutableStateOf(0) }
    LaunchedEffect(tick) {
        if (!team.sees.cases) return@LaunchedEffect
        repo.range(BoardDates.api(today), BoardDates.api(today.plusDays(30)))
            .onSuccess { a = ahead(it.days, today); loaded = true; error = null }.onFailure { error = it.boardMessage() }
        repo.alerts().onSuccess { l -> news = l.filter { !it.read }.take(2) }
    }
    Page(head) {
        Title("Today", "${team.roleName}, View Only")
        if (team.readUntil != null) Note("Plan Ended", "You can read this workspace until ${team.readUntil}.", gold = true)
        team.lastDay?.let { Says("Your last day: ${shortDay(it)}") }
        if (!team.sees.cases) { Says("The cases of this workspace are not open to you."); return@Page }
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Color(0xFF1A1A1C)).padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(today.dayOfWeek.getDisplayName(java.time.format.TextStyle.SHORT, java.util.Locale.ENGLISH) + " " + BoardDates.short(today, today), style = MaterialTheme.typography.bodySmall, color = Color(0xFFA3A19A))
            val x = a
            if (x == null) Text(if (loaded) "No hearing in the next 30 days" else error ?: "…", color = Color(0xFFD6D4CF))
            else Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("${x.count}", Modifier.alignByBaseline(), fontFamily = Display, fontWeight = FontWeight.Bold, fontSize = 34.sp, color = Color.White)
                Text(hearingsLine(x, today), Modifier.alignByBaseline(), color = Color(0xFFD6D4CF))
            }
        }
        if (error != null) { AssocSecondary("Try Again", { tick++ }) }
        a?.let {
            Section("Next Hearings")
            it.next.forEach { c -> com.legumlex.client.feature.team.counsel.HearingCard(c.title.ifBlank { c.heading }, c.heading, c.nextDate) { openCase(c.id) } }
        }
        AssocSecondary("All Cases", allCases)
        if (news.isNotEmpty()) {
            Section("Alerts")
            news.forEach { n -> com.legumlex.client.feature.team.counsel.EdgeRow(com.legumlex.client.feature.team.counsel.TeamGold, n.title, n.body, onClick = alerts) }
        }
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
