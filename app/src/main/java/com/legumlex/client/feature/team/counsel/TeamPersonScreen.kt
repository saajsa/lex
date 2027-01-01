package com.legumlex.client.feature.team.counsel

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.legumlex.client.data.team.Application
import com.legumlex.client.data.team.Person
import com.legumlex.client.data.team.Resignation
import com.legumlex.client.data.team.Sees
import com.legumlex.client.data.team.TeamPerson
import com.legumlex.client.data.team.TeamView
import com.legumlex.client.feature.board.BoardDates
import com.legumlex.client.feature.board.LexToggle
import com.legumlex.client.ui.components.KeyValueRow
import com.legumlex.client.ui.components.LegumSecondaryButton
import com.legumlex.client.ui.components.LexCard
import com.legumlex.client.ui.components.LexEmpty
import com.legumlex.client.ui.theme.Lex
import java.time.Instant
import java.time.ZoneOffset

/** One person of the Team: an applicant (screens 4 to 9), an associate (10) or a resignation (12, 13). */
@Composable
fun TeamPersonScreen(kind: String, member: Int, onBack: () -> Unit, onCv: (person: Int) -> Unit, vm: TeamViewModel = viewModel()) {
    LaunchedEffect(Unit) { vm.load() }
    val t = vm.team
    if (t == null) {
        Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
            vm.error?.let { LexCard { LexEmpty("The Team Could Not Be Opened", it, icon = Icons.Outlined.ErrorOutline, action = { LegumSecondaryButton("Try Again", { vm.load() }) }) } }
                ?: CircularProgressIndicator(strokeWidth = 2.dp, color = Lex.colors.mutedForeground)
        }
        return
    }
    val app = if (kind == "app") t.applications.firstOrNull { it.person.member == member } else null
    val person = if (kind == "person") t.people.firstOrNull { it.person.member == member } else null
    val leave = if (kind == "leave") resignationOf(t, member) else null
    when {
        app != null -> ApplicationView(t, app, vm, onBack, onCv)
        person != null -> AssociateView(person, vm, onCv)
        leave != null -> ResignationView(leave, vm, onCv)
        // Accepted, lapsed or withdrawn meanwhile: nothing left to show here.
        else -> LaunchedEffect(Unit) { onBack() }
    }
}

/** The page, with its answers kept at the foot when it has them. */
@Composable
private fun Page(said: String?, foot: (@Composable ColumnScope.() -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxSize()) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp)) {
            said?.let { Banner(null, it, gold = false) }
            content()
        }
        if (foot != null) Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp), content = foot)
    }
}

@Composable
private fun PersonHero(vm: TeamViewModel, p: Person, eyebrow: String, detail: String, onCv: (Int) -> Unit, dot: androidx.compose.ui.graphics.Color = TeamGreen, role: String = p.roleName) =
    Hero(eyebrow, p.name, role, detail, dot = dot, onCv = if (p.cv) ({ onCv(p.person) }) else null,
        photo = { Face(p.name, { vm.photo(p.person) }, 96.dp, key = p.person, ring = TeamGold) })

@Composable
private fun ApplicationView(t: TeamView, a: Application, vm: TeamViewModel, onBack: () -> Unit, onCv: (Int) -> Unit) {
    var accepting by rememberSaveable { mutableStateOf(false) }
    val p = a.person
    val canAccept = t.places.canAccept
    // A place taken meanwhile takes the Accept step away: no button that is sure to be refused.
    if (accepting && (canAccept || a.anotherRole)) {
        BackHandler { accepting = false }
        Page(vm.said) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                Face(t.holder.name, { vm.holderPhoto(t.holder.clientId) }, 74.dp, key = t.holder.clientId, ring = TeamGold)
                Face(p.name, { vm.photo(p.person) }, 74.dp, Modifier.offset(x = (-14).dp), key = p.person, ring = TeamGold)
            }
            Column(Modifier.fillMaxWidth().padding(vertical = 14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Heading("Accept ${p.name}")
                Text("As ${a.asksForName}", style = MaterialTheme.typography.bodySmall, color = Lex.colors.mutedForeground)
            }
            Section("Will See")
            SeesCard(a.willSee)
            Note("You can change this at any time. Your notes, plan, credits and invoices stay yours alone.")
            TeamButton("Accept", primary = true, enabled = !vm.busy) { vm.accept(p.member, a.asksFor) }
            Spacer(Modifier.height(8.dp))
            TeamButton("Back") { accepting = false }
        }
        return
    }
    Page(vm.said?.takeIf { it != t.places.say }, foot = {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TeamButton("Close", Modifier.weight(1f), onClick = onBack)
            // Another role takes no new place, so a full team does not stop it (the server has the last word).
            if (canAccept || a.anotherRole) TeamButton(if (a.anotherRole) "Accept New Role" else "Accept", Modifier.weight(1f), primary = true) { vm.said = null; accepting = true }
        }
    }) {
        PersonHero(vm, p, if (a.anotherRole) "In Your Team" else "New Application", if (a.anotherRole) t.people.firstOrNull { it.person.member == p.member }?.let { sinceLine(it.since) }.orEmpty() else p.profile.city, onCv)
        Spacer(Modifier.height(12.dp))
        if (a.anotherRole) Banner("Asks To Serve As ${a.asksForName}", "The present role stays until you accept.")
        else if (!canAccept && t.places.say.isNotBlank()) Banner(null, t.places.say)
        if (!a.anotherRole && p.profile.about.isNotBlank()) { Section("Short Profile"); Quote(p.profile.about) }
        BarDetails(p)
        if (a.anotherRole) { Section("Will See"); SeesCard(a.willSee) }
        else {
            General(p)
            if (p.profile.lines.isNotEmpty()) {
                Section("From The CV")
                p.profile.lines.forEach { l ->
                    Column(Modifier.padding(bottom = 8.dp)) {
                        Text(l.what, style = MaterialTheme.typography.bodyMedium, color = Lex.colors.foreground)
                        Text(listOf(l.where, listOf(l.from, l.to).filter { it.isNotBlank() }.joinToString(" to ")).filter { it.isNotBlank() }.joinToString(", "),
                            style = MaterialTheme.typography.bodySmall, color = Lex.colors.mutedForeground)
                    }
                }
            }
            if (p.cv) EdgeRow(TeamInk, "Read The Full CV", "PDF", lead = { Icon(Icons.Outlined.Description, null, tint = Lex.colors.foreground) }, onClick = { onCv(p.person) })
            Note("An application that is not taken up lapses on ${longDay(a.openUntil)}.")
        }
    }
}

@Composable
private fun AssociateView(x: TeamPerson, vm: TeamViewModel, onCv: (Int) -> Unit) {
    val p = x.person
    val perm = x.permissions
    Page(vm.said) {
        PersonHero(vm, p, "In Your Team", sinceLine(x.since), onCv)
        Section("Permissions")
        LexCard {
            Toggle("Access To Cases", perm.access, x.canSet && !vm.busy) { vm.permissions(p.member, !perm.access, perm.list, perm.orders) }
            Toggle("Cause List And Printing", perm.list, x.canSet && !vm.busy) { vm.permissions(p.member, perm.access, !perm.list, perm.orders) }
            Toggle("Orders", perm.orders, x.canSet && !vm.busy) { vm.permissions(p.member, perm.access, perm.list, !perm.orders) }
        }
        Note("With Access To Cases off, ${firstName(p.name)} stays a member and sees nothing of the workspace.")
        Section("Only You")
        LexCard {
            listOf("Your Notes", "Plan, Credits And Invoices", "Team", "Add, Remove Or Export Cases").forEachIndexed { i, s ->
                if (i > 0) HorizontalDivider(color = Lex.colors.border)
                Text(s, Modifier.fillMaxWidth().padding(16.dp), style = MaterialTheme.typography.bodyMedium, color = Lex.colors.mutedForeground)
            }
        }
        BarDetails(p)
        General(p)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ResignationView(r: Resignation, vm: TeamViewModel, onCv: (Int) -> Unit) {
    var later by rememberSaveable { mutableStateOf(false) }
    val p = r.person
    val choices = resignationChoices(r)
    if (later) {
        BackHandler { later = false }
        val lastDay = BoardDates.parse(r.lastDay)
        val picker = rememberDatePickerState(
            selectableDates = object : SelectableDates {
                override fun isSelectableDate(utcTimeMillis: Long) =
                    lastDay == null || Instant.ofEpochMilli(utcTimeMillis).atZone(ZoneOffset.UTC).toLocalDate().isAfter(lastDay)
            },
            initialDisplayedMonthMillis = lastDay?.plusDays(1)?.atStartOfDay(ZoneOffset.UTC)?.toInstant()?.toEpochMilli(),
        )
        val picked = picker.selectedDateMillis?.let { BoardDates.api(Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate()) }
        Page(vm.said) {
            Text("Last Day Now: ${fullDay(r.lastDay)}", style = MaterialTheme.typography.bodySmall, color = Lex.colors.mutedForeground)
            Heading("Ask For A Later Day")
            DatePicker(picker, title = null, headline = null, showModeToggle = false)
            Note("${firstName(p.name)} can agree or keep ${longDay(r.lastDay)}. You can still accept the resignation at any time.")
            TeamButton("Ask", primary = true, enabled = picked != null && !vm.busy) { vm.resignation("later", p.member, r.lastDay, picked) { later = false } }
            Spacer(Modifier.height(8.dp))
            TeamButton("Back") { later = false }
        }
        return
    }
    Page(vm.said) {
        PersonHero(vm, p, "Taking Leave", sinceLine(r.since), onCv, dot = TeamGold)
        Spacer(Modifier.height(12.dp))
        Text("Last Day", style = MaterialTheme.typography.bodySmall, color = Lex.colors.mutedForeground)
        Heading(fullDay(r.lastDay))
        Spacer(Modifier.height(10.dp))
        if (r.note.isNotBlank()) Quote(r.note)
        if (r.accepted) Banner(null, resignationLine(r), gold = false)
        askedLine(r)?.let { (title, text) -> Banner(title, text, gold = false) }
        if (r.over && !r.accepted) Note("Your acceptance completes the record of service.")
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if ("accept" in choices) TeamButton("Accept", primary = true, enabled = !vm.busy) { vm.resignation("accept", p.member, r.lastDay) }
            if ("speak" in choices || "later" in choices) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if ("speak" in choices) TeamButton("Ask To Speak First", Modifier.weight(1f), enabled = !vm.busy) { vm.resignation("speak", p.member, r.lastDay) }
                if ("later" in choices) TeamButton("Ask For A Later Day", Modifier.weight(1f), enabled = !vm.busy) { vm.said = null; later = true }
            }
        }
        if (r.hearings.isNotEmpty()) {
            Section("Hearings Until Then", r.hearings.size)
            r.hearings.forEach { h -> HearingCard(h.title, listOf(h.caseNo, h.court).filter { it.isNotBlank() }.joinToString(" · "), h.date) }
        }
    }
}

@Composable
private fun Quote(text: String) = EdgeRow(TeamGold, "", text)

@Composable
private fun Toggle(label: String, on: Boolean, enabled: Boolean, change: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall, color = Lex.colors.foreground)
        LexToggle(on, enabled, label, change)
    }
}

@Composable
private fun SeesCard(s: Sees) = LexCard {
    KeyValueRow("Cases And Calendar", yesNo(s.cases), strong = true)
    KeyValueRow("Cause List And Printing", yesNo(s.list), strong = true)
    KeyValueRow("Orders", yesNo(s.orders), strong = true)
}

@Composable
private fun BarDetails(p: Person) {
    val bar = p.bar
    if (bar != null) {
        Section("Bar Details, As Disclosed")
        LexCard {
            KeyValueRow("State Bar Council", bar.council, strong = true)
            KeyValueRow("Enrolment Number", bar.number, strong = true)
        }
    }
    if (p.marks.isNotEmpty()) @OptIn(ExperimentalLayoutApi::class) FlowRow(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        p.marks.forEach { AssistChip(onClick = {}, label = { Text(it) }) }
    }
}

@Composable
private fun General(p: Person) {
    Section("General")
    LexCard {
        listOf(
            "Mobile" to if (p.mobile.isBlank()) "" else mobileLine(p.mobile, p.mobileConfirmed),
            "Email" to p.email, "City" to p.profile.city, "Courts" to p.profile.courts.joinToString(", "),
            "Languages" to p.profile.languages.joinToString(", "), "Works In" to p.profile.worksIn.joinToString(", "),
        ).filter { it.second.isNotBlank() }.forEach { (k, v) -> KeyValueRow(k, v, strong = true) }
    }
}
