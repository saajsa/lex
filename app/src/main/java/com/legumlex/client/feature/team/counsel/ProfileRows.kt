package com.legumlex.client.feature.team.counsel

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Group
import androidx.compose.material.icons.outlined.Handshake
import androidx.compose.material3.Icon
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import com.legumlex.client.data.api.ApiClient
import com.legumlex.client.data.team.parseMe
import com.legumlex.client.data.team.teamCall
import com.legumlex.client.feature.board.BoardAccess
import com.legumlex.client.feature.board.BoardHub
import com.legumlex.client.ui.theme.Lex

/** The counsel's own profile: the seniors they assist (only when there is one), and Upgrade while Team has its place in the bar. */
@Composable
fun ProfileRows(onSeniors: () -> Unit, onUpgrade: () -> Unit) {
    val context = LocalContext.current
    var seniors by remember { mutableStateOf(0) }
    LaunchedEffect(Unit) { teamCall { ApiClient.team(context).me() }.onSuccess { seniors = parseMe(it).workspaces.size } }
    if (seniors > 0) EdgeRow(TeamInk, "Seniors You Assist", "$seniors ${if (seniors == 1) "Workspace" else "Workspaces"}, View Only",
        lead = { Icon(Icons.Outlined.Group, null, tint = Lex.colors.foreground) }, onClick = onSeniors)
    if ((BoardHub.access.collectAsState().value as? BoardAccess.Yes)?.summary?.teamWaiting != null)
        EdgeRow(TeamInk, "Upgrade", "", lead = { Icon(Icons.Outlined.Handshake, null, tint = Lex.colors.foreground) }, onClick = onUpgrade)
}
