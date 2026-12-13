package com.legumlex.client.feature.home

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.legumlex.client.data.api.ApiClient
import com.legumlex.client.feature.board.WallButton
import com.legumlex.client.feature.board.WallScreen
import com.legumlex.client.feature.board.wallArtFor
import com.legumlex.client.feature.consultations.friendlyMessage
import kotlinx.coroutines.launch

/** What Subscribe answered: `data.state` ("requested") from dashboard/subscribe; null when the body carries none. */
internal fun subscribeState(resp: Map<String, Any?>): String? = ((resp["data"] as? Map<*, *>)?.get("state") as? String)

/**
 * REQ-103: the wall of a workspace closed to this client, from `walls` in dashboard/workspaces: the server's title, lines and (i), under the
 * workspace's illustration. Projects and Registry: Subscribe sends one free enquiry (staff open the workspace by hand); once asked the screen
 * says Request Sent and offers no button. Litigation (Amendment 1): no Subscribe; the server's ways to start, each through the entry the app
 * already has ([onEnquiry] the desk enquiry, [onOffice] the Digital Office, [onBooking] the consultations, where a booking is made, as the web
 * links it). An older server that sends no wall leaves nothing to show, and the screen goes back.
 */
@Composable
fun ClientWallScreen(ws: String, onBack: () -> Unit, onEnquiry: () -> Unit = {}, onOffice: () -> Unit = {}, onBooking: () -> Unit = {}) {
    val context = LocalContext.current
    val api = remember { ApiClient.get(context) }
    val scope = rememberCoroutineScope()
    var wall by remember { mutableStateOf<WorkspaceWall?>(null) }
    var loaded by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var note by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(ws) {
        wall = runCatching { parseWalls((api.workspaces()["data"] as? Map<*, *>)?.get("walls"))[ws] }.getOrNull()
        loaded = true
    }
    LaunchedEffect(loaded, wall) { if (loaded && wall == null) onBack() }
    val w = wall ?: return
    val subscribe = {
        busy = true; note = null
        scope.launch {
            runCatching { api.subscribeWorkspace(ws) }
                .onSuccess { if (subscribeState(it) == "requested") wall = w.copy(state = "requested") else note = "This could not be sent just now. Please try again." }
                .onFailure { note = it.friendlyMessage() }
            busy = false
        }
        Unit
    }
    val buttons = when {
        w.actions.isNotEmpty() -> w.actions.map { a -> WallButton(a.label, when (a.kind) { "office" -> onOffice; "booking" -> onBooking; else -> onEnquiry }) }
        w.requested || w.cta.isBlank() -> emptyList()
        else -> listOf(WallButton(w.cta, subscribe))
    }
    WallScreen(
        title = w.title, lead = w.lines.firstOrNull().orEmpty(), rows = w.lines.drop(1), info = w.info,
        buttons = buttons, busy = busy, note = if (w.requested) "Request Sent" else note, art = wallArtFor(ws), onBack = onBack,
    )
}
