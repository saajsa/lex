package com.legumlex.client.feature.team.counsel

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Email
import androidx.compose.material.icons.outlined.Phone
import androidx.compose.material.icons.outlined.Place
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.legumlex.client.data.team.Application
import com.legumlex.client.data.team.Line
import com.legumlex.client.data.team.Person
import com.legumlex.client.data.team.Sees
import com.legumlex.client.data.team.TeamView
import com.legumlex.client.feature.board.ThreadDate
import com.legumlex.client.feature.board.hearingBody
import com.legumlex.client.feature.board.hearingThread
import com.legumlex.client.ui.components.LegumPrimaryButton
import com.legumlex.client.ui.components.LexCard
import com.legumlex.client.ui.theme.Lex

private val OnGold = Color(0xFF111111)

/** REQ-184 D: a new application as a resume. Empty parts are left out. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun Resume(t: TeamView, a: Application, vm: TeamViewModel, onBack: () -> Unit, onCv: (Int) -> Unit, accept: () -> Unit) {
    val p = a.person
    val profile = p.profile
    val work = profile.lines.filter { it.kind == "work" && (it.what + it.where).isNotBlank() }
    val study = profile.lines.filter { it.kind == "study" && (it.what + it.where).isNotBlank() }
    Column(Modifier.fillMaxSize()) {
        // Fixed, so that nothing scrolls under the clock.
        Column(Modifier.fillMaxWidth().background(Lex.colors.card).statusBarsPadding().padding(horizontal = 20.dp)) {
            FlowRow(Modifier.fillMaxWidth().heightIn(min = 52.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalArrangement = Arrangement.Center) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    // Pulled left so that the arrow, not its 48 dp target, lines up with the text.
                    IconButton(onBack, Modifier.offset(x = (-12).dp)) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Back", tint = Lex.colors.foreground) }
                    Text("New Application", Modifier.semantics { heading() }, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, color = Lex.colors.foreground)
                }
                Surface(color = TeamGold, shape = RoundedCornerShape(6.dp), modifier = Modifier.align(Alignment.CenterVertically)) {
                    Text(answerBy(a.openUntil), Modifier.padding(horizontal = 9.dp, vertical = 4.dp), style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold, color = OnGold)
                }
            }
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            Surface(color = Lex.colors.card, shape = RoundedCornerShape(bottomStart = 28.dp, bottomEnd = 28.dp), modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(start = 20.dp, end = 20.dp, bottom = 24.dp)) {
                    Row(Modifier.padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                        Face(p.name, { vm.photo(p.person) }, 92.dp, key = p.person, ring = TeamGold)
                        Column {
                            Text(p.name, Modifier.semantics { heading() }, fontSize = 25.sp, lineHeight = 29.sp, fontWeight = FontWeight.SemiBold, color = Lex.colors.foreground)
                            Text(p.roleName, style = MaterialTheme.typography.bodyMedium, color = Lex.colors.foreground)
                            if (profile.city.isNotBlank()) Fact(Icons.Outlined.Place, profile.city, Modifier.padding(top = 4.dp))
                        }
                    }
                    Enrolment(p, onCv)
                    if (p.mobile.isNotBlank() || p.email.isNotBlank()) {
                        HorizontalDivider(Modifier.padding(top = 18.dp, bottom = 16.dp), color = Lex.colors.border)
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (p.mobile.isNotBlank()) Fact(Icons.Outlined.Phone, mobileLine(p.mobile, p.mobileConfirmed))
                            if (p.email.isNotBlank()) Fact(Icons.Outlined.Email, p.email)
                        }
                    }
                }
            }
            Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 22.dp, bottom = 20.dp)) {
                if (profile.about.isNotBlank() || profile.fromCv) {
                    Part("About", first = true)
                    if (profile.about.isNotBlank()) Text(profile.about, fontSize = 15.sp, lineHeight = 23.sp, color = Lex.colors.foreground)
                    if (profile.fromCv) Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Outlined.Check, null, Modifier.size(15.dp), tint = Lex.colors.success.solid)
                        Text("Read from the CV, checked by ${firstName(p.name)}", style = MaterialTheme.typography.bodySmall, color = Lex.colors.secondaryForeground)
                    }
                } else if (work.isEmpty() && study.isEmpty() && !p.cv) {
                    Part("About", first = true)
                    Text("No profile or CV was given.", fontSize = 15.sp, lineHeight = 23.sp, color = Lex.colors.secondaryForeground)
                }
                Entries("Experience", work)
                Entries("Education", study)
                Glance(a.willSee, profile.courts, profile.worksIn, profile.languages, profile.skills.orEmpty())
            }
        }
        HorizontalDivider(color = Lex.colors.border)
        Column(Modifier.fillMaxWidth().background(Lex.colors.card).navigationBarsPadding().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            val full = !t.places.canAccept
            val say = vm.said?.takeIf { it != t.places.say } ?: t.places.say.takeIf { full }
            if (!say.isNullOrBlank()) Text(say, Modifier.fillMaxWidth(), style = MaterialTheme.typography.bodySmall, color = Lex.colors.secondaryForeground, textAlign = TextAlign.Center)
            // Full: the muted button, whose words stay legible on its grey (the black one fades them away).
            if (full) TeamButton("Accept As ${a.asksForName}", primary = true, enabled = false) {}
            else LegumPrimaryButton("Accept As ${a.asksForName}", accept)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Enrolment(p: Person, onCv: (Int) -> Unit) {
    // The server adds the card's name and number only where they differ; the disclosure itself is the heading here.
    val marks = p.marks.filter { it != "Enrolment Disclosed" }
    val bar = p.bar?.takeIf { it.number.isNotBlank() || it.council.isNotBlank() }
    if (bar != null || p.cv) FlowRow(Modifier.fillMaxWidth().padding(top = 20.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (bar != null) Column(Modifier.align(Alignment.Bottom)) {
            Text("Enrolment, As Disclosed", style = MaterialTheme.typography.bodySmall, color = Lex.colors.secondaryForeground)
            if (bar.number.isNotBlank()) Text(bar.number, fontSize = 26.sp, lineHeight = 32.sp, fontWeight = FontWeight.Light, color = Lex.colors.foreground)
            Text(bar.council, style = MaterialTheme.typography.bodySmall, color = Lex.colors.foreground)
        }
        if (p.cv) Surface(onClick = { onCv(p.person) }, color = Lex.colors.foreground, shape = MaterialTheme.shapes.large, modifier = Modifier.align(Alignment.Bottom).heightIn(min = 48.dp)) {
            Row(Modifier.padding(horizontal = 18.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                Icon(Icons.Outlined.Description, null, Modifier.size(18.dp), tint = if (Lex.colors.isDark) Lex.colors.background else TeamGold)
                Text("Read CV", style = MaterialTheme.typography.labelLarge, color = Lex.colors.background)
            }
        }
    }
    marks.forEach { Text(it, Modifier.padding(top = 6.dp), style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold, color = Lex.colors.foreground) }
}

@Composable
private fun Fact(icon: ImageVector, text: String, modifier: Modifier = Modifier) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Icon(icon, null, Modifier.size(16.dp), tint = Lex.colors.secondaryForeground)
        Text(text, style = MaterialTheme.typography.bodySmall, color = Lex.colors.secondaryForeground)
    }
}

@Composable
private fun Part(text: String, first: Boolean = false) =
    Text(text, Modifier.padding(top = if (first) 0.dp else 22.dp, bottom = 10.dp).semantics { heading() },
        style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, color = Lex.colors.foreground)

/** Experience and education on the thread of the hearings. */
@Composable
private fun Entries(title: String, lines: List<Line>) {
    if (lines.isEmpty()) return
    Part(title)
    // The date column grows with the text, or the year is cut.
    val dateWidth = 58.dp * LocalDensity.current.fontScale.coerceIn(1f, 1.6f)
    Column(Modifier.fillMaxWidth().hearingThread(Lex.colors.input, dateWidth), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        lines.forEach { l ->
            val s = span(l)
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp))
                    .hearingBody(Lex.colors.card, if (s.current) TeamGold else TeamGrey, Lex.colors.border, dateWidth)
                    .semantics(mergeDescendants = true) {},
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ThreadDate(s.year, s.month, null, Lex.colors.foreground, dateWidth)
                Column(Modifier.weight(1f).padding(horizontal = 13.dp, vertical = 10.dp)) {
                    Text(l.what.ifBlank { l.where }, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, color = Lex.colors.foreground)
                    if (l.what.isNotBlank() && l.where.isNotBlank()) Text(l.where, style = MaterialTheme.typography.bodySmall, color = Lex.colors.secondaryForeground)
                    if (s.until.isNotBlank()) Text(s.until, style = MaterialTheme.typography.bodySmall,
                        fontWeight = if (s.current) FontWeight.SemiBold else FontWeight.Normal,
                        color = if (!s.current) Lex.colors.secondaryForeground else if (Lex.colors.isDark) TeamGold else Color(0xFF6B5200))
                    if (l.did.isNotBlank()) Text(l.did, Modifier.padding(top = 5.dp), style = MaterialTheme.typography.bodySmall, color = Lex.colors.foreground)
                }
            }
        }
    }
}

/** The cards two by two, one to a row at large text; what they will see always last, across the page. */
@Composable
private fun Glance(sees: Sees, courts: List<String>, worksIn: List<String>, languages: List<String>, skills: List<String>) {
    Part("At A Glance")
    val cards = listOf(Triple("Courts", courts, false), Triple("Works In", worksIn, true), Triple("Languages", languages, true), Triple("Skills", skills, false))
        .filter { it.second.isNotEmpty() }
    val across = if (LocalDensity.current.fontScale > 1.3f) 1 else 2
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        cards.chunked(across).forEach { row ->
            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { (title, items, gold) -> Card(title, gold, Modifier.weight(1f).fillMaxHeight()) { items.forEach { Item(it, if (gold) OnGold else Lex.colors.foreground) } } }
            }
        }
        Card("Will See", false, Modifier.fillMaxWidth()) {
            See(sees.cases, "Cases, calendar", "No cases, calendar")
            See(sees.list, "Cause list", "No cause list")
            See(sees.orders, "Orders", "No orders")
        }
    }
}

@Composable
private fun Card(title: String, gold: Boolean, modifier: Modifier, content: @Composable ColumnScope.() -> Unit) =
    LexCard(modifier, container = if (gold) TeamGold else Lex.colors.card, borderColor = if (gold) TeamGold else Lex.colors.border) {
        Column(Modifier.padding(horizontal = 15.dp, vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Text(title, Modifier.padding(bottom = 5.dp).semantics { heading() }, style = MaterialTheme.typography.bodyMedium, color = if (gold) OnGold else Lex.colors.secondaryForeground)
            content()
        }
    }

@Composable
private fun Item(text: String, ink: Color) = Text(text, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium, color = ink)

@Composable
private fun See(on: Boolean, yes: String, no: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
        Icon(if (on) Icons.Outlined.Check else Icons.Outlined.Close, null, Modifier.size(17.dp), tint = if (on) Lex.colors.success.solid else Lex.colors.secondaryForeground)
        Item(if (on) yes else no, Lex.colors.foreground)
    }
}
