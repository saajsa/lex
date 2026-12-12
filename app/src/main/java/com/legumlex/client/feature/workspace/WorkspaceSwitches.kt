package com.legumlex.client.feature.workspace

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.platform.LocalContext
import com.legumlex.client.data.api.ApiClient
import com.legumlex.client.feature.notifications.NotifType

/**
 * Workspaces the platform has switched off (REQ-100). The server lists the ones that are on (`available` in dashboard/workspaces);
 * a server that does not send it switches nothing off. Last answer kept here for the screens and notices that need it.
 */
object WorkspaceSwitches {
    @Volatile var available: Set<String>? = null

    fun on(key: String, available: Set<String>? = this.available) = available == null || key in available

    /** A project or task notice is dropped while Projects is off. */
    fun shows(type: NotifType, available: Set<String>? = this.available) = on("projects", available) || (type != NotifType.PROJECT && type != NotifType.TASK)
}

/**
 * Wraps a Projects or Registry screen: when the workspace is off (a tapped old push, a deep link) it shows nothing and goes Home.
 * Until the list is known it asks the server once; an unreachable server lets the screen open (it answers 403 itself, quietly).
 */
@Composable
fun WorkspaceGate(key: String, home: () -> Unit, content: @Composable () -> Unit) {
    val context = LocalContext.current
    val allowed by produceState<Boolean?>(initialValue = WorkspaceSwitches.available?.let { WorkspaceSwitches.on(key) }) {
        if (value == null) {
            val d = runCatching { ApiClient.get(context).workspaces()["data"] as? Map<*, *> }.getOrNull()
            val av = (d?.get("available") as? List<*>)?.mapNotNull { it as? String }?.toSet()
            if (av != null) WorkspaceSwitches.available = av
            value = WorkspaceSwitches.on(key, av)
        }
    }
    LaunchedEffect(allowed) { if (allowed == false) home() }
    if (allowed == true) content()
}
