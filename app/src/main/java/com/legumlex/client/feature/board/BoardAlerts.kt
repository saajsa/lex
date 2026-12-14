package com.legumlex.client.feature.board

import com.legumlex.client.ui.components.uniqueItems

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.background
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.HowToReg
import androidx.compose.material.icons.outlined.NotificationsNone
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.legumlex.client.ui.components.LegumSecondaryButton
import com.legumlex.client.ui.components.LexCard
import com.legumlex.client.ui.components.LexEmpty
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.EventAvailable
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import com.legumlex.client.ui.theme.Lex

// REQ-038 038.1: counsel alerts (the morning digest, a moved date), as pushes and as the Alerts list (GET board/alerts).

data class BoardAlert(val id: Int, val kind: String, val ref: String, val title: String, val body: String, val route: String, val at: String)

internal fun parseAlerts(d: Map<String, Any?>): List<BoardAlert> = d["items"].list().map {
    BoardAlert(it["id"].int(), it["kind"].str(), it["ref"].str(), it["title"].str(), it["body"].str(), it["data"].map()["route"].str().ifBlank { "board" }, it["at"].str())
}

/** Where an alert's route leads in the app: the board's Today, or one case. */
sealed interface AlertTarget {
    data object Today : AlertTarget
    data class Case(val id: Int) : AlertTarget
    /** REQ-087 A8: a credits alert opens Credits; a rejected registration opens Profile. */
    data object Credits : AlertTarget
    data object Profile : AlertTarget
}

/** "board" is Today; "board/cases/{id}" is that case; anything else is Today (the board is still the right place). */
internal fun alertTarget(route: String?): AlertTarget {
    val r = route?.trim()?.removePrefix("/")
    val id = r?.let { Regex("^board/cases/(\\d+)$").find(it)?.groupValues?.get(1)?.toIntOrNull() }
    return when {
        id != null && id > 0 -> AlertTarget.Case(id)
        r == "board/credits" -> AlertTarget.Credits
        r == "profile" -> AlertTarget.Profile
        else -> AlertTarget.Today
    }
}

/** The deep link a counsel push opens (matched by the NavGraph's counsel deep links). */
internal fun counselDeepLink(route: String?): String = when (val t = alertTarget(route)) {
    AlertTarget.Today -> "legumlex://counsel/today"
    is AlertTarget.Case -> "legumlex://counsel/case/${t.id}"
    AlertTarget.Credits -> "legumlex://counsel/credits"
    AlertTarget.Profile -> "legumlex://profile"
}

/** REQ-087 A6: the server's unread count of the alerts (GET board/alerts, data.unread). */
internal fun parseUnread(d: Map<String, Any?>): Int = d["unread"].int().coerceAtLeast(0)

/** REQ-087 A8: the icon of an alert's kind; a kind the app does not know keeps the plain bell. */
internal fun alertIcon(kind: String): androidx.compose.ui.graphics.vector.ImageVector = when (kind) {
    "order" -> Icons.Outlined.Description
    "credits" -> Icons.Outlined.AccountBalanceWallet
    "registration" -> Icons.Outlined.HowToReg
    else -> Icons.Outlined.NotificationsNone
}

/** The deep link of the Alerts list itself (the group summary's tap, REQ-087 A7). */
const val COUNSEL_ALERTS_LINK = "legumlex://counsel/alerts"

/** A counsel alert push (data workspace=counsel with an alert_id): posted under that tag so one alert never shows twice. */
internal fun isCounselAlert(data: Map<String, String>): Boolean = data["workspace"] == "counsel" && !data["alert_id"].isNullOrBlank()

/** The bell's list: newest first, each opening where it points. */
@Composable
fun BoardAlertsScreen(onOpen: (AlertTarget) -> Unit) {
    val context = LocalContext.current
    val repo = remember { BoardRepository(context) }
    var items by remember { mutableStateOf<List<BoardAlert>?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var tick by remember { mutableStateOf(0) }
    val today = BoardDates.today()
    var eye by remember { mutableStateOf<List<NeedsEye>>(emptyList()) }
    var answering by remember { mutableStateOf<Pair<NeedsEye, DateAnswer>?>(null) }
    // REQ-108: the dates eCourts shows differently, from the same call the Calendar makes.
    LaunchedEffect(tick) { repo.today().onSuccess { eye = it.needsEye } }
    LaunchedEffect(tick) {
        repo.alerts().onSuccess { items = it; error = null; repo.markAlertsRead().onSuccess { n -> BoardHub.setAlertsUnread(n) } }.onFailure { error = it.boardMessage() }
    }

    val clearance = com.legumlex.client.ui.navigation.LocalCounselClearance.current
    Column(Modifier.fillMaxSize().background(Lex.colors.background)) {
    LazyColumn(
        // Alerts on top, Need Your Eye below: each scrolls on its own, half the height each (Alerts takes it all when nothing needs an eye).
        Modifier.fillMaxWidth().weight(1f),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(start = 16.dp, top = 16.dp, end = 16.dp, bottom = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item { Text("Alerts", style = MaterialTheme.typography.titleMedium, color = Lex.colors.foreground) }
        item { com.legumlex.client.push.NotificationsOffRow() }
        val list = items
        when {
            error != null && list == null -> item { LexCard { LexEmpty("Alerts Could Not Be Opened", error.orEmpty(), icon = Icons.Outlined.ErrorOutline, action = { LegumSecondaryButton("Try Again", { tick++ }) }) } }
            list == null -> item { Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(strokeWidth = 2.dp, color = Lex.colors.mutedForeground) } }
            list.isEmpty() -> item { LexCard { LexEmpty("No Alerts Yet", "The morning list and any moved date will show here.", icon = Icons.Outlined.NotificationsNone) } }
            else -> uniqueItems(list, { it.id }) { a ->
                LexCard(onClick = { onOpen(alertTarget(a.route)) }) {
                  androidx.compose.foundation.layout.Row(Modifier.padding(14.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    androidx.compose.material3.Icon(alertIcon(a.kind), contentDescription = null, tint = Lex.colors.mutedForeground)
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(a.title, style = MaterialTheme.typography.titleSmall, color = Lex.colors.foreground)
                        if (a.body.isNotBlank()) Text(a.body, style = MaterialTheme.typography.bodySmall, color = Lex.colors.secondaryForeground)
                        BoardDates.checkedLabel(a.at, today)?.let { Text(it, style = MaterialTheme.typography.labelSmall, color = Lex.colors.mutedForeground) }
                    }
                  }
                }
            }
        }
    }
    // The Calendar's dark sheet, edge to edge down to the bottom bar.
    Column(
        Modifier.fillMaxWidth().then(if (eye.isEmpty()) Modifier else Modifier.weight(1f))
            .clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)).background(SheetBlack)
            .padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = clearance),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        androidx.compose.foundation.layout.Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Need Your Eye", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, color = Color.White)
            if (eye.isNotEmpty()) Text(eye.size.toString(), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, color = Color.White)
        }
        if (eye.isEmpty()) Text("Nothing Needs Your Eye", style = MaterialTheme.typography.bodySmall, color = Color(0xFFA3A19A))
        else Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            eye.forEach { c ->
                androidx.compose.foundation.layout.Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            androidx.compose.ui.text.buildAnnotatedString { if (c.heading.isNotBlank()) append(c.heading + "  ·  "); append(partiesText("", "", c.title, c.cnr, Color(0xFFA3A19A))) },
                            style = MaterialTheme.typography.titleSmall, color = Color.White,
                        )
                        Text(eyeLine(c, today), style = MaterialTheme.typography.bodySmall, color = Color(0xFFD6D4CF))
                    }
                    IconAction(Icons.Outlined.Check, "eCourts is right: accept its date", { answering = c to DateAnswer.EcourtsRight }, look = ActionLook.Light)
                    IconAction(Icons.Outlined.EventAvailable, "Keep my date", { answering = c to DateAnswer.KeepMine }, look = ActionLook.OnDark)
                }
            }
        }
    }
    }
    answering?.let { (c, a) ->
        DateAnswerDialog(c, a, today, onClose = { answering = null }, onDone = {
            answering = null
            android.widget.Toast.makeText(context, if (a == DateAnswer.EcourtsRight) "eCourts is right: its date is used" else "Your date is kept.", android.widget.Toast.LENGTH_SHORT).show()
            tick++
        })
    }
}
