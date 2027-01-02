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
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.heading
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

data class BoardAlert(val id: Int, val kind: String, val ref: String, val title: String, val body: String, val route: String, val at: String, val read: Boolean = true, val orderId: Int = 0)

internal fun parseAlerts(d: Map<String, Any?>): List<BoardAlert> = d["items"].list().map {
    BoardAlert(it["id"].int(), it["kind"].str(), it["ref"].str(), it["title"].str(), it["body"].str(), it["data"].map()["route"].str().ifBlank { "board" }, it["at"].str(), it["read"] != false, it["data"].map()["order_id"].int())
}

/** Where an alert's route leads in the app: the board's Today, or one case. */
sealed interface AlertTarget {
    data object Today : AlertTarget
    /** REQ-178: [order] is the new order the alert is about; 0 for the case alone. */
    data class Case(val id: Int, val order: Int = 0) : AlertTarget
    /** REQ-087 A8: a credits alert opens Credits; a rejected registration opens Profile. */
    data object Credits : AlertTarget
    data object Profile : AlertTarget
}

/** "board" is Today; "board/cases/{id}" is that case; anything else is Today (the board is still the right place). */
internal fun alertTarget(route: String?, order: Int = 0): AlertTarget {
    val r = route?.trim()?.removePrefix("/")
    val id = r?.let { Regex("^board/cases/(\\d+)$").find(it)?.groupValues?.get(1)?.toIntOrNull() }
    return when {
        id != null && id > 0 -> AlertTarget.Case(id, order.coerceAtLeast(0))
        r == "board/credits" -> AlertTarget.Credits
        r == "profile" -> AlertTarget.Profile
        else -> AlertTarget.Today
    }
}

/** The deep link a counsel push opens (matched by the NavGraph's counsel deep links). */
internal fun counselDeepLink(route: String?, order: String? = null): String = if (route == "team") "legumlex://counsel/team" else when (val t = alertTarget(route, order?.toIntOrNull() ?: 0)) {
    AlertTarget.Today -> "legumlex://counsel/today"
    is AlertTarget.Case -> "legumlex://counsel/case/${t.id}" + (if (t.order > 0) "?order=${t.order}" else "")
    AlertTarget.Credits -> "legumlex://counsel/credits"
    AlertTarget.Profile -> "legumlex://profile"
}

/** REQ-178: the push's key for the alert's row id, the one board/alerts/read takes. */
const val PUSH_ALERT_ROW = "alert_row_id"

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

/** The route's tab arg: "eye" starts on Need Your Eye. */
internal fun isEyeTab(arg: String?): Boolean = arg == "eye"

/** The bell's list: newest first, each opening where it points. */
@Composable
fun BoardAlertsScreen(onOpen: (AlertTarget) -> Unit, startOnEye: Boolean = false) {
    val context = LocalContext.current
    val viewOnly = LocalViewOnly.current
    val repo = remember { BoardRepository(context) }
    var items by remember { mutableStateOf<List<BoardAlert>?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var tick by remember { mutableStateOf(0) }
    val today = BoardDates.today()
    var eye by remember { mutableStateOf<List<NeedsEye>>(emptyList()) }
    var answering by remember { mutableStateOf<Pair<NeedsEye, DateAnswer>?>(null) }
    // REQ-108: the dates eCourts shows differently, from the same call the Calendar makes.
    // REQ-177: an associate has no date to accept.
    LaunchedEffect(tick) { if (!viewOnly) repo.today().onSuccess { eye = it.needsEye; BoardHub.setEye(it.needsEye.size) } }
    LaunchedEffect(tick) {
        repo.alerts().onSuccess { items = it; error = null }.onFailure { error = it.boardMessage() }
    }

    var onEye by remember { mutableStateOf(startOnEye) }
    // REQ-112 A8: only the alerts shown, and only on the Alerts tab, are marked read; the New badge stays until the list is read again.
    var marked by remember { mutableStateOf(emptySet<Int>()) }
    LaunchedEffect(items, onEye) {
        val ids = if (onEye) emptyList() else items.orEmpty().filter { !it.read && it.id !in marked }.map { it.id }
        if (ids.isNotEmpty()) repo.markAlertsRead(ids).onSuccess { n -> marked = marked + ids; BoardHub.setAlertsUnread(n) }
    }
    val clearance = com.legumlex.client.ui.navigation.LocalCounselClearance.current
    LazyColumn(
        Modifier.fillMaxSize().background(Lex.colors.background),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(start = 16.dp, top = 16.dp, end = 16.dp, bottom = 16.dp + clearance),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item { Text("Alerts", Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium, color = Lex.colors.foreground) }
        if (!viewOnly) item {
            com.legumlex.client.ui.components.SegmentedToggle(
                listOf(false to "Alerts", true to "Need Your Eye"), onEye, { onEye = it },
                Modifier.fillMaxWidth(), fill = true, dotted = if (eye.isNotEmpty()) setOf(true) else emptySet(),
            )
        }
        if (onEye) {
            if (eye.isEmpty()) item { Text("Nothing Needs Your Eye", Modifier.fillMaxWidth().padding(24.dp), style = MaterialTheme.typography.bodySmall, color = Lex.colors.mutedForeground, textAlign = androidx.compose.ui.text.style.TextAlign.Center) }
            else uniqueItems(eye, { it.id }) { c ->
                LexCard {
                  androidx.compose.foundation.layout.Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            androidx.compose.ui.text.buildAnnotatedString { if (c.heading.isNotBlank()) append(c.heading + "  ·  "); append(partiesText("", "", c.title, c.cnr, Lex.colors.mutedForeground)) },
                            style = MaterialTheme.typography.titleSmall, color = Lex.colors.foreground,
                        )
                        Text(eyeLine(c, today), style = MaterialTheme.typography.bodySmall, color = Lex.colors.mutedForeground)
                    }
                    IconAction(Icons.Outlined.Check, "Accept The Court's Date", { answering = c to DateAnswer.EcourtsRight }, look = ActionLook.Ink)
                  }
                }
            }
        } else {
        item { com.legumlex.client.push.NotificationsOffRow() }
        val list = items
        when {
            error != null && list == null -> item { LexCard { LexEmpty("Alerts Could Not Be Opened", error.orEmpty(), icon = Icons.Outlined.ErrorOutline, action = { LegumSecondaryButton("Try Again", { tick++ }) }) } }
            list == null -> item { Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(strokeWidth = 2.dp, color = Lex.colors.mutedForeground) } }
            list.isEmpty() -> item { Text("No Alerts", Modifier.fillMaxWidth().padding(24.dp), style = MaterialTheme.typography.bodySmall, color = Lex.colors.mutedForeground, textAlign = androidx.compose.ui.text.style.TextAlign.Center) }
            else -> uniqueItems(list, { it.id }) { a ->
                LexCard(onClick = { onOpen(alertTarget(a.route, a.orderId)) }) {
                  androidx.compose.foundation.layout.Row(Modifier.padding(14.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    androidx.compose.material3.Icon(alertIcon(a.kind), contentDescription = null, tint = Lex.colors.mutedForeground)
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(a.title + if (!a.read) "  ·  New" else "", style = MaterialTheme.typography.titleSmall, color = Lex.colors.foreground)
                        if (a.body.isNotBlank()) Text(a.body, style = MaterialTheme.typography.bodySmall, color = Lex.colors.secondaryForeground)
                        BoardDates.checkedLabel(a.at, today)?.let { Text(it, style = MaterialTheme.typography.labelSmall, color = Lex.colors.mutedForeground) }
                    }
                  }
                }
            }
    }
        }
    }
    answering?.let { (c, a) ->
        DateAnswerDialog(c, a, today, onClose = { answering = null }, onDone = {
            answering = null
            android.widget.Toast.makeText(context, "The court's date is used", android.widget.Toast.LENGTH_SHORT).show()
            tick++
        })
    }
}
