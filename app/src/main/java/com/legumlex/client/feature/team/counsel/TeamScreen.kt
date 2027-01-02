package com.legumlex.client.feature.team.counsel

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.legumlex.client.data.team.TeamPerson
import com.legumlex.client.data.team.TeamView
import com.legumlex.client.feature.board.BoardDates
import com.legumlex.client.feature.board.RefreshOnResumeAndRollover
import com.legumlex.client.ui.components.LegumSecondaryButton
import com.legumlex.client.ui.components.LexCard
import com.legumlex.client.ui.components.LexEmpty
import com.legumlex.client.ui.components.PageHeader
import com.legumlex.client.ui.navigation.LocalCounselClearance
import com.legumlex.client.ui.theme.Lex

/** The counsel's Team (screens 1, 2, 3, 11, 14). [onOpen]: kind is app, resume (a new application), person or leave. */
@Composable
fun TeamScreen(onOpen: (kind: String, member: Int) -> Unit, vm: TeamViewModel = viewModel()) {
    var linkSheet by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { vm.load() }
    RefreshOnResumeAndRollover { vm.load() }
    val t = vm.team
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 12.dp)) {
        PageHeader("Counsel", "Team", plainEyebrow = true, actions = {
            if (t?.link != null) Surface(onClick = { linkSheet = true }, color = TeamGold, shape = CircleShape) {
                Row(Modifier.padding(start = 6.dp, end = 14.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(30.dp).clip(CircleShape).background(TeamInk), contentAlignment = Alignment.Center) { Icon(Icons.Outlined.Link, null, tint = Color.White, modifier = Modifier.size(16.dp)) }
                    Spacer(Modifier.width(8.dp))
                    Text("Join Link", color = Color.Black, style = MaterialTheme.typography.labelLarge)
                }
            }
        })
        when {
            t == null && vm.error != null -> LexCard(Modifier.padding(top = 16.dp)) {
                LexEmpty("The Team Could Not Be Opened", vm.error.orEmpty(), icon = Icons.Outlined.ErrorOutline, action = { LegumSecondaryButton("Try Again", { vm.load() }) })
            }
            t == null -> Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(strokeWidth = 2.dp, color = Lex.colors.mutedForeground) }
            else -> TeamBody(t, vm, onOpen, onMakeLink = { vm.link(true); linkSheet = true })
        }
        Spacer(Modifier.height(LocalCounselClearance.current))
    }
    if (linkSheet && t?.link != null) JoinLinkSheet(t.link!!, vm) { linkSheet = false }
}

@Composable
private fun TeamBody(t: TeamView, vm: TeamViewModel, onOpen: (String, Int) -> Unit, onMakeLink: () -> Unit) {
    val today = BoardDates.today()
    Places(t.places.inUse, t.places.of)
    vm.said?.let { Banner(null, it, gold = false) }
    if (t.say.isNotBlank()) Banner(stateTitle(t), t.say)
    if (noTeamYet(t)) {
        LexCard(Modifier.padding(top = 4.dp)) {
            Column(Modifier.fillMaxWidth().padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("Work With Your Juniors And Clerks", style = MaterialTheme.typography.titleMedium, color = Lex.colors.foreground, textAlign = TextAlign.Center)
                Spacer(Modifier.height(8.dp))
                Text("Give them your join link. They apply, and nobody comes in until you accept.", style = MaterialTheme.typography.bodySmall, color = Lex.colors.mutedForeground, textAlign = TextAlign.Center)
                Spacer(Modifier.height(16.dp))
                if (t.link == null) TeamButton("Make Join Link", primary = true, enabled = !vm.busy, onClick = onMakeLink)
            }
        }
        return
    }
    if (t.link == null) TeamButton("Make Join Link", Modifier.padding(top = 4.dp), enabled = !vm.busy, onClick = onMakeLink)
    val resigning = waitingResignations(t)
    if (t.applications.isNotEmpty() || resigning.isNotEmpty()) {
        Section("Waits For You", t.applications.size + resigning.size)
        t.applications.forEach { a ->
            EdgeRow(TeamGold, a.person.name, applicationLine(a), lead = { Face(a.person.name, { vm.photo(a.person.person) }, 48.dp, key = a.person.person) }, onClick = { onOpen(if (a.anotherRole) "app" else "resume", a.person.member) })
        }
        resigning.forEach { r ->
            EdgeRow(TeamGold, r.person.name, resignationLine(r), lead = { Face(r.person.name, { vm.photo(r.person.person) }, 48.dp, key = r.person.person) }, onClick = { onOpen("leave", r.person.member) })
        }
    }
    val leaving = takingLeave(t)
    if (leaving.isNotEmpty()) {
        Section("Taking Leave")
        leaving.forEach { r ->
            EdgeRow(if (r.accepted) TeamGreen else TeamGold, r.person.name, resignationLine(r), lead = { Face(r.person.name, { vm.photo(r.person.person) }, 48.dp, key = r.person.person) }, onClick = { onOpen("leave", r.person.member) })
        }
        leaving.firstOrNull { !it.accepted && it.canAccept }?.let { r ->
            LexCard {
                Column(Modifier.padding(16.dp)) {
                    Text(r.person.name, style = MaterialTheme.typography.titleSmall, color = Lex.colors.foreground)
                    Note("Your acceptance completes the record of service.")
                    TeamButton("Accept", primary = true, enabled = !vm.busy) { vm.resignation("accept", r.person.member, r.lastDay) }
                }
            }
        }
    }
    if (t.people.isNotEmpty()) {
        Section("Your People")
        val open: (TeamPerson) -> Unit = { p -> onOpen(if (resignationOf(t, p.person.member) != null) "leave" else "person", p.person.member) }
        if (peopleAsGrid(t)) t.people.chunked(2).forEach { pair ->
            Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                pair.forEach { p -> PersonTile(p, t, vm, today, Modifier.weight(1f)) { open(p) } }
                if (pair.size == 1) Spacer(Modifier.weight(1f))
            }
        } else t.people.forEach { p ->
            val edge = when (p.state) { "open" -> TeamGreen; "no_place" -> TeamGold; else -> TeamGrey }
            EdgeRow(edge, p.person.name, personLine(p, today), lead = { Face(p.person.name, { vm.photo(p.person.person) }, 48.dp, key = p.person.person) }, onClick = { open(p) })
        }
    }
}

@Composable
private fun PersonTile(p: TeamPerson, t: TeamView, vm: TeamViewModel, today: java.time.LocalDate, modifier: Modifier, onClick: () -> Unit) {
    val leave = resignationOf(t, p.person.member)
    val photo by produceState<androidx.compose.ui.graphics.ImageBitmap?>(null, p.person.person) { value = if (p.person.photo) vm.photo(p.person.person) else null }
    LexCard(modifier, onClick = onClick) {
        Box(Modifier.fillMaxWidth().aspectRatio(1.1f), contentAlignment = Alignment.Center) {
            val pic = photo
            if (pic != null) androidx.compose.foundation.Image(pic, "Photo of ${p.person.name}", Modifier.fillMaxSize(), contentScale = androidx.compose.ui.layout.ContentScale.Crop, alignment = Alignment.TopCenter)
            else Face(p.person.name, { null }, 88.dp, key = p.person.person)
            if (p.takingLeave) Text("Taking Leave", color = Color.Black, style = MaterialTheme.typography.labelSmall,
                modifier = Modifier.align(Alignment.TopStart).padding(8.dp).clip(MaterialTheme.shapes.small).background(TeamGold).padding(horizontal = 8.dp, vertical = 2.dp))
        }
        Column(Modifier.fillMaxWidth().padding(12.dp)) {
            Text(p.person.name, style = MaterialTheme.typography.titleSmall, color = Lex.colors.foreground)
            Text(p.person.roleName, style = MaterialTheme.typography.bodySmall, color = Lex.colors.mutedForeground)
            Text(if (p.takingLeave && leave != null) "Last Day ${shortDay(leave.lastDay)}" else personLine(p, today), style = MaterialTheme.typography.bodySmall, color = Lex.colors.mutedForeground)
        }
    }
}

@Composable
private fun Places(inUse: Int, of: Int) {
    if (of <= 0) return
    Row(Modifier.padding(top = 12.dp, bottom = 12.dp).semantics { contentDescription = "$inUse of $of places in use" }, verticalAlignment = Alignment.CenterVertically) {
        repeat(of) { i ->
            Box(Modifier.padding(end = 5.dp).size(width = 22.dp, height = 5.dp).clip(CircleShape).background(if (i < inUse) Lex.colors.foreground else Lex.colors.border))
        }
        Text("$inUse of $of places in use", style = MaterialTheme.typography.bodySmall, color = Lex.colors.mutedForeground, modifier = Modifier.padding(start = 4.dp))
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun JoinLinkSheet(link: String, vm: TeamViewModel, onClose: () -> Unit) {
    val context = LocalContext.current
    val clip = LocalClipboardManager.current
    var copied by remember { mutableStateOf(false) }
    var withdraw by remember { mutableStateOf(false) }
    ModalBottomSheet(onDismissRequest = onClose, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = Lex.colors.card) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, bottom = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text("Join Link", style = MaterialTheme.typography.titleLarge, color = Lex.colors.foreground, modifier = Modifier.fillMaxWidth())
            Text("Whoever has the link can apply. Nobody comes in until you accept.", style = MaterialTheme.typography.bodySmall, color = Lex.colors.mutedForeground, modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp))
            QrCode(link, 180.dp)
            Spacer(Modifier.height(16.dp))
            TeamButton("Share Link", primary = true) {
                val send = Intent(Intent.ACTION_SEND).apply { type = "text/plain"; putExtra(Intent.EXTRA_TEXT, link) }
                context.startActivity(Intent.createChooser(send, "Share Link"))
            }
            Spacer(Modifier.height(8.dp))
            TeamButton(if (copied) "Link Copied" else "Copy Link") { clip.setText(AnnotatedString(link)); copied = true }
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TeamButton("Make A New Link", Modifier.weight(1f), enabled = !vm.busy) { copied = false; vm.link(true) }
                TeamButton(if (withdraw) "Confirm Withdraw" else "Withdraw Link", Modifier.weight(1f), enabled = !vm.busy) {
                    if (withdraw) { vm.link(false); onClose() } else withdraw = true
                }
            }
            vm.said?.let { Note(it) }
        }
    }
}
