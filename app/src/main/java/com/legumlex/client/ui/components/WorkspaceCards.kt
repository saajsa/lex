package com.legumlex.client.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalTextStyle
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.legumlex.client.ahc.theme.Inter
import com.legumlex.client.data.auth.DoorChoice
import com.legumlex.client.data.team.Workspace
import com.legumlex.client.feature.associate.dayWords
import com.legumlex.client.feature.board.Cormorant
import com.legumlex.client.ui.theme.Lex
import com.legumlex.client.ui.theme.LexColors
import com.legumlex.client.ui.brand.LegumMark
import com.legumlex.client.ui.navigation.BrandWord
import com.legumlex.client.ui.theme.grain

// REQ-184: one page for every choice between workspaces, or between opening one.

/** One card. [line] and [figure] are left out when blank; [link] is a quiet second action (Withdraw Application). */
data class WorkCard(
    val key: String, val over: String, val name: String, val under: String, val ticks: List<String>,
    val figure: String, val figureSmall: String, val line: String, val button: String,
    val enabled: Boolean = true, val link: String? = null,
    /** In place of the ticks: the server's sentence on a workspace that cannot be opened. */
    val note: String = "",
)

private val OWN_TICKS = listOf("Your diary and cases", "Cause lists and court dates", "Your people")

/** The counsel's own workspace. A figure the server did not send is left out. */
fun personalCard(name: String, listedToday: Int?, cases: Int?, key: String = "own"): WorkCard = WorkCard(
    key, "Personal Workspace", name, "Your own practice", OWN_TICKS,
    figure = listedToday?.toString().orEmpty(), figureSmall = if (listedToday == null) "" else "listed today",
    line = cases?.let { "$it ${if (it == 1) "case" else "cases"} in your diary" }.orEmpty(), button = "Open My Workspace",
)

/** An office the person assists in, or has applied to. The server's state decides; its sentences are shown as they are. */
fun officeCard(w: Workspace, under: String? = null, key: String = "office:${w.member}"): WorkCard {
    val withdraw = "Withdraw Application".takeIf { w.canWithdraw }
    return when (w.state) {
        "applied" -> WorkCard(
            key, "Office Of", w.counsel, "Your application",
            listOfNotNull(w.appliedAt?.let { "Sent on ${dayWords(it)}" }, "As ${w.askedName ?: w.roleName}", "The counsel has been told"),
            "Waiting", "", "The office opens once you are accepted", "Waiting For The Counsel", enabled = false, link = withdraw,
        )
        else -> if (w.open) WorkCard(
            key, "Office Of", w.counsel, under ?: "You assist here",
            listOf(
                if (w.sees?.orders == true) "Cases and orders" else if (w.sees?.list == true) "Cases and cause list" else "Cases",
                "Calendar and alerts", "View only",
            ),
            w.roleName, "",
            when {
                w.state == "reading" && w.readUntil != null -> "Open until ${dayWords(w.readUntil)}"
                w.lastDay != null -> "Until ${dayWords(w.lastDay)}"
                else -> w.since?.let { "Since ${dayWords(it)}" }.orEmpty()
            },
            "Open Office",
        ) else {
            val waits = w.state == "awaiting_acceptance"
            WorkCard(
                key, "Office Of", w.counsel, if (waits) "Resignation given" else "Not open at the moment", emptyList(),
                w.roleName, "", w.lastDay?.let { "Until ${dayWords(it)}" }.orEmpty(), if (waits) "Awaiting Acceptance" else "Not Open",
                enabled = false, link = withdraw, note = w.say,
            )
        }
    }
}

/** The heading and its line: by what the cards are, not by who is signed in. */
fun choiceWords(own: Boolean, none: Boolean): Pair<String, String> = when {
    none -> "No workspace yet." to "Open your own, or join the office of a counsel."
    own -> "Choose a workspace." to "Your own practice, and the offices where you assist."
    else -> "Choose an office." to "The counsel you work with."
}

/** REQ-184: the counsel's own workspace while it is paused: greyed, with the server's sentence. */
fun pausedCard(name: String, why: String): WorkCard =
    personalCard(name, null, null).copy(ticks = emptyList(), button = "Not Open", enabled = false, note = why)

/** Opening a workspace: one's own (the server allows it) and joining a counsel (the team is on). */
fun offerCards(canOpen: Boolean, canJoin: Boolean): List<WorkCard> = listOfNotNull(
    WorkCard(
        "open", "Open", "Your Own Workspace", "For advocates", listOf("Your enrolment number", "Your mobile number", "Your Bar Council certificate, later"),
        "Three Steps", "", "You need your Bar Council card", "Open My Workspace",
    ).takeIf { canOpen },
    WorkCard(
        "join", "Join", "A Counsel's Office", "For juniors and clerks", listOf("Ask the counsel for the join link", "Paste it, or scan the code", "The counsel accepts you"),
        "By Invitation", "", "Only with the counsel's link", "Join An Office",
    ).takeIf { canJoin },
)

/** Who is signing in: the counsel's own card, then one for each open office. The Client Area is never offered at the Counsel door. */
fun doorCards(choices: List<DoorChoice>, door: String?): List<WorkCard> =
    choices.filterNot { door == "counsel" && it.name == "Client Area" }.flatMap { c ->
        val open = c.offices.filter { it.open }
        val whose = c.person.takeIf { it.isNotBlank() }?.let { "For $it" }
        when {
            c.own != null -> listOf(personalCard(c.own.name, c.own.listedToday, c.own.cases, key = c.to))
            c.to == "workspace" && open.isNotEmpty() -> open.map { officeCard(it, under = whose, key = "${c.to}:${it.clientId}") }
            else -> listOf(WorkCard(c.to, "", c.person.ifBlank { c.name }, "", emptyList(), c.role, "", c.say, "Open"))
        }
    }

/** The small words of a card: on the dark card the second ink falls under 4.5:1 with the grain. */
internal fun smallInk(c: LexColors) = if (c.isDark) c.foreground else c.secondaryForeground

/** A heading of two lines breaks evenly, as in the mock. */
@Composable
private fun evenLines() = LocalTextStyle.current.copy(lineBreak = LineBreak.Heading)

/**
 * The page: close at the top right, a heading and one line, the cards (one alone centred, more swiped with the next one showing), quiet
 * links below. The caller makes Back do what [onClose] does.
 */
@Composable
fun ChoicePage(
    title: String, say: String, cards: List<WorkCard>, onPress: (WorkCard) -> Unit, onClose: () -> Unit,
    links: List<Pair<String, () -> Unit>> = emptyList(), onLink: (WorkCard) -> Unit = {}, notes: List<String> = emptyList(), busy: Boolean = false,
    /** Over the sign-in window, which draws edge to edge: the page keeps clear of the bars, grains itself and sets their icons. */
    edge: Boolean = false,
) {
    val c = Lex.colors
    if (edge) BarIcons(dark = !c.isDark)
    Box(Modifier.fillMaxSize().background(c.background).then(if (edge) Modifier.grain() else Modifier).clickable(interactionSource = null, indication = null) {}) {
        BoxWithConstraints(Modifier.fillMaxSize().then(if (edge) Modifier.statusBarsPadding().navigationBarsPadding() else Modifier)) {
            val height = maxHeight
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()).heightIn(min = height).padding(top = 72.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Column(Modifier.padding(horizontal = 28.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(title, Modifier.semantics { heading() }, fontFamily = Inter, fontWeight = FontWeight.SemiBold, fontSize = 24.sp, lineHeight = 30.sp, letterSpacing = (-0.5).sp, color = c.foreground, textAlign = TextAlign.Center, style = evenLines())
                    (listOf(say) + notes).filter { it.isNotBlank() }.forEach {
                        Text(it, Modifier.padding(top = 8.dp), fontFamily = Inter, fontWeight = FontWeight.Medium, fontSize = 15.sp, lineHeight = 21.sp, color = c.mutedForeground, textAlign = TextAlign.Center, style = evenLines())
                    }
                }
                Spacer(Modifier.height(32.dp))
                if (cards.size == 1) Card(cards[0], true, busy, onPress, onLink, Modifier.widthIn(max = 330.dp).padding(horizontal = 24.dp))
                else if (cards.isNotEmpty()) {
                    val pager = rememberPagerState { cards.size }
                    HorizontalPager(pager, contentPadding = PaddingValues(start = 24.dp, end = 57.dp), pageSpacing = 12.dp, verticalAlignment = Alignment.Top) { i ->
                        Card(cards[i], i == 0, busy, onPress, onLink, Modifier.fillMaxWidth())
                    }
                }
                Spacer(Modifier.height(20.dp))
                @OptIn(ExperimentalLayoutApi::class)
                FlowRow(Modifier.padding(horizontal = 24.dp), horizontalArrangement = Arrangement.spacedBy(22.dp, Alignment.CenterHorizontally)) {
                    links.forEach { (words, act) ->
                        Box(Modifier.heightIn(min = 48.dp).clickable(enabled = !busy, role = Role.Button, onClick = act), contentAlignment = Alignment.Center) {
                            Text(words, fontFamily = Inter, fontWeight = FontWeight.Medium, fontSize = 13.sp, color = c.secondaryForeground)
                        }
                    }
                }
            }
            // Owner, 2 Jan 2027: the brand, on the line of the close.
            Row(Modifier.align(Alignment.TopStart).padding(top = 12.dp, start = 24.dp).heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                LegumMark(size = 24.dp, fillColor = c.foreground)
                Spacer(Modifier.width(10.dp))
                BrandWord()
            }
            IconButton(onClose, Modifier.align(Alignment.TopEnd).padding(top = 12.dp, end = 12.dp), enabled = !busy) { Icon(Icons.Outlined.Close, "Close", tint = c.foreground) }
        }
    }
}

/** The system bars' icons while the page is up; what was there comes back with the window below. */
@Composable
internal fun BarIcons(dark: Boolean) {
    val view = LocalView.current
    DisposableEffect(dark) {
        val bars = (view.context as? android.app.Activity)?.window?.let { WindowCompat.getInsetsController(it, view) }
        val was = bars?.let { it.isAppearanceLightStatusBars to it.isAppearanceLightNavigationBars }
        bars?.isAppearanceLightStatusBars = dark
        bars?.isAppearanceLightNavigationBars = dark
        onDispose { was?.let { bars.isAppearanceLightStatusBars = it.first; bars.isAppearanceLightNavigationBars = it.second } }
    }
}

@Composable
private fun Card(card: WorkCard, first: Boolean, busy: Boolean, onPress: (WorkCard) -> Unit, onLink: (WorkCard) -> Unit, modifier: Modifier) {
    val c = Lex.colors
    val ink = Color(0xFF1B1B1A)
    val fill = when { !card.enabled -> c.muted; first -> if (c.isDark) c.foreground else ink; else -> if (c.isDark) c.secondary else Color.White }
    val words = when { !card.enabled -> c.mutedForeground; first -> if (c.isDark) c.background else Color.White; else -> if (c.isDark) c.foreground else ink }
    Column(modifier.heightIn(min = 372.dp).clip(RoundedCornerShape(16.dp)).background(c.card).padding(start = 22.dp, end = 22.dp, top = 22.dp, bottom = 20.dp)) {
        Column(Modifier.semantics(mergeDescendants = true) { heading() }) {
            if (card.over.isNotBlank()) Text(card.over, fontFamily = Cormorant, fontStyle = FontStyle.Italic, fontWeight = FontWeight.SemiBold, fontSize = 21.sp, lineHeight = 23.sp, color = c.foreground)
            Text(card.name, fontFamily = Cormorant, fontWeight = FontWeight.Medium, fontSize = 30.sp, lineHeight = 33.sp, color = c.foreground)
        }
        if (card.under.isNotBlank()) Text(card.under, Modifier.padding(top = 5.dp), fontFamily = Inter, fontSize = 13.5.sp, lineHeight = 18.sp, color = smallInk(c))
        Spacer(Modifier.height(18.dp))
        if (card.note.isNotBlank()) Text(card.note, fontFamily = Inter, fontSize = 13.5.sp, lineHeight = 18.sp, color = c.foreground)
        card.ticks.forEach {
            Row(Modifier.padding(bottom = 11.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                Icon(Icons.Filled.CheckCircle, null, Modifier.size(16.dp), tint = c.faint)
                Text(it, fontFamily = Inter, fontSize = 13.5.sp, lineHeight = 18.sp, color = c.foreground)
            }
        }
        Spacer(Modifier.weight(1f))
        HorizontalDivider(color = c.border)
        Spacer(Modifier.height(14.dp))
        if (card.figure.isNotBlank()) Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            Text(card.figure, Modifier.alignByBaseline(), fontFamily = Inter, fontWeight = FontWeight.SemiBold, fontSize = 18.sp, letterSpacing = (-0.3).sp, color = c.foreground)
            if (card.figureSmall.isNotBlank()) Text(card.figureSmall, Modifier.alignByBaseline(), fontFamily = Inter, fontWeight = FontWeight.Medium, fontSize = 13.sp, color = c.foreground)
        }
        if (card.line.isNotBlank()) Text(card.line, Modifier.padding(top = 2.dp), fontFamily = Inter, fontSize = 12.sp, lineHeight = 16.sp, color = smallInk(c))
        Spacer(Modifier.height(14.dp))
        Box(
            Modifier.fillMaxWidth().heightIn(min = 46.dp).clip(RoundedCornerShape(50)).background(fill)
                .clickable(enabled = card.enabled && !busy, role = Role.Button) { onPress(card) },
            contentAlignment = Alignment.Center,
        ) { Text(card.button, Modifier.clearAndSetSemantics { contentDescription = "${card.button}, ${card.name}" }, fontFamily = Inter, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, color = words) }
        card.link?.let {
            Box(Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable(enabled = !busy, role = Role.Button) { onLink(card) }, contentAlignment = Alignment.Center) {
                Text(it, fontFamily = Inter, fontWeight = FontWeight.Medium, fontSize = 13.sp, color = c.secondaryForeground)
            }
        }
    }
}
