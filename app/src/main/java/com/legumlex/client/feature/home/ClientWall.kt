package com.legumlex.client.feature.home

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.legumlex.client.data.api.ApiClient
import com.legumlex.client.feature.board.WallButton
import com.legumlex.client.feature.board.WallBody
import com.legumlex.client.feature.board.WallDrawer
import com.legumlex.client.feature.board.wallArtFor
import com.legumlex.client.feature.consultations.friendlyMessage
import kotlinx.coroutines.launch

/** What Subscribe answered: `data.state` ("requested") from dashboard/subscribe; null when the body carries none. */
internal fun subscribeState(resp: Map<String, Any?>): String? = ((resp["data"] as? Map<*, *>)?.get("state") as? String)

/**
 * REQ-103: the wall of a workspace closed to this client, from `walls` in dashboard/workspaces, in the walls' drawer over Home (Amendment 3:
 * a drawer, never a screen; swipe, a tap outside or back closes it). Projects and Registry: Subscribe sends one free enquiry (staff open the
 * workspace by hand); then the drawer says Request Sent and [onRequested] reads Home again so the card says so too. Litigation (Amendment 1):
 * no Subscribe; the server's ways to start, each through the entry the app already has ([onEnquiry] the desk enquiry, [onOffice] the
 * Digital Office, [onBooking] the consultations, where a booking is made, as the web links it); each closes the drawer.
 */
@Composable
fun ClientWallDrawer(
    ws: String, wall: WorkspaceWall, onDismiss: () -> Unit, onRequested: () -> Unit,
    onEnquiry: () -> Unit, onOffice: () -> Unit, onBooking: () -> Unit,
) {
    val context = LocalContext.current
    val api = remember { ApiClient.get(context) }
    val scope = rememberCoroutineScope()
    var w by remember(ws) { mutableStateOf(wall) }
    var busy by remember { mutableStateOf(false) }
    var note by remember { mutableStateOf<String?>(null) }
    val subscribe = {
        busy = true; note = null
        scope.launch {
            runCatching { api.subscribeWorkspace(ws) }
                .onSuccess { if (subscribeState(it) == "requested") { w = w.copy(state = "requested"); onRequested() } else note = "This could not be sent just now. Please try again." }
                .onFailure { note = it.friendlyMessage() }
            busy = false
        }
        Unit
    }
    val buttons = when {
        w.actions.isNotEmpty() -> w.actions.map { a ->
            val go = when (a.kind) { "office" -> onOffice; "booking" -> onBooking; else -> onEnquiry }
            WallButton(a.label) { onDismiss(); go() }
        }
        w.requested || w.cta.isBlank() -> emptyList()
        else -> listOf(WallButton(w.cta, subscribe))
    }
    WallDrawer(onDismiss) {
        WallBody(
            title = w.title, lead = w.lines.firstOrNull().orEmpty(), rows = w.lines.drop(1), info = w.info,
            buttons = buttons, busy = busy, note = if (w.requested) "Request Sent" else note, art = wallArtFor(ws),
        )
    }
}
