package com.legumlex.client.feature.associate

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.legumlex.client.data.api.ApiClient
import com.legumlex.client.data.team.Me
import com.legumlex.client.data.team.Workspace
import com.legumlex.client.data.team.parseMe
import com.legumlex.client.data.team.teamCall
import com.legumlex.client.feature.board.Cormorant
import com.legumlex.client.ui.theme.Lex

private val Room = Color(0xFF151513)
private val Tile = Color(0xFF232321)
private val Soft = Color(0xFFC9C7C0)

/** Mock 32: every team with its state; the room is dark in either theme. */
@Composable
fun AssocWorkspaces(
    heading: String,
    said: String,
    enter: (Workspace) -> Unit,
    closed: (Workspace) -> Unit,
    profile: () -> Unit,
    askMobile: () -> Unit,
    signOut: (() -> Unit)?,
    exit: () -> Unit,
) {
    val context = LocalContext.current
    // A junior or clerk has no other screen that asks for the notification permission.
    com.legumlex.client.push.AskNotificationsOnce(active = signOut != null)
    val api = remember { ApiClient.team(context) }
    val run = rememberRunner()
    var me by remember { mutableStateOf<Me?>(null) }
    var applied by remember { mutableStateOf<Workspace?>(null) }
    var asked by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    fun load() = run.run { me = parseMe(teamCall { api.me() }.orSay()) }
    // Read on arriving and on every return to the app: a counsel may have closed or opened a workspace meanwhile.
    var note by remember { mutableStateOf(said) }
    var returns by remember { mutableStateOf(0) }
    androidx.lifecycle.compose.LifecycleResumeEffect(Unit) {
        if (returns++ > 0) note = ""
        load()
        onPauseOrDispose {}
    }
    val m = me
    // `ask_mobile`: asked once on arriving.
    LaunchedEffect(m) { if (m?.person?.askMobile == true && !asked) { asked = true; askMobile() } }

    Column(
        Modifier.fillMaxSize().background(Room).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 24.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(heading, fontFamily = Cormorant, fontWeight = FontWeight.Medium, fontSize = 34.sp, color = Color.White)
        m?.person?.let { Text(it.name, style = MaterialTheme.typography.bodyMedium, color = Soft) }
        // Not said twice: the row of the workspace carries the same sentence.
        if (note.isNotBlank() && m?.workspaces?.none { it.say == note } != false) Text(note, style = MaterialTheme.typography.bodyMedium, color = Gold)
        m?.say?.takeIf { it.isNotBlank() }?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = Soft) }
        run.error?.let {
            Text(it, style = MaterialTheme.typography.bodyMedium, color = Gold)
            Row_(title = "Try Again", sub = "", onClick = { load() })
        }
        if (m != null) {
            if (m.workspaces.isNotEmpty() && signOut != null) Text("TEAMS", style = MaterialTheme.typography.labelSmall, color = Soft)
            else if (m.workspaces.isEmpty() && m.say.isBlank()) Text("You serve in no team at the moment.", style = MaterialTheme.typography.bodyMedium, color = Soft)
            m.workspaces.forEach { w ->
                val photo = rememberPhoto("counsel:${w.clientId}".takeIf { w.photo }) { api.counselPhoto(w.clientId) }
                Row_(w.counsel, workspaceLine(w), photo = photo, name = w.counsel, dim = !w.open && w.state != "applied", onClick = {
                    when {
                        w.state == "applied" -> applied = w
                        // `ask_mobile`: no workspace opens before the mobile is confirmed.
                        w.open && m.person?.askMobile == true -> askMobile()
                        w.open -> enter(w)
                        else -> closed(w)
                    }
                })
            }
            m.person?.let { Row_("My Profile", "Photo, CV and details", onClick = profile) }
        } else if (run.error == null) Text("…", color = Soft)
        Spacer(Modifier.height(8.dp))
        OutlinedButton(
            onClick = signOut ?: exit, Modifier.fillMaxWidth().heightIn(min = 48.dp), shape = RoundedCornerShape(8.dp),
        ) { Text(if (signOut != null) "Sign Out" else "Back", color = Color.White) }
    }
    applied?.let { w ->
        AlertDialog(
            onDismissRequest = { applied = null },
            title = { Text(w.counsel) },
            text = { Text(w.say.ifBlank { workspaceLine(w) }) },
            confirmButton = {
                if (w.canWithdraw) TextButton({ applied = null; run.run { me = parseMe(teamCall { api.withdraw(w.member) }.orSay()) } }) { Text("Withdraw Application", color = Lex.colors.foreground) }
            },
            dismissButton = { TextButton({ applied = null }) { Text("Close", color = Lex.colors.foreground) } },
            containerColor = Lex.colors.card,
        )
    }
}

@Composable
private fun Row_(title: String, sub: String, photo: android.graphics.Bitmap? = null, name: String? = null, dim: Boolean = false, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().alpha(if (dim) 0.65f else 1f).clip(RoundedCornerShape(12.dp)).background(Tile).clickable(onClick = onClick).padding(14.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (name != null) Avatar(photo, name, 44.dp)
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, color = Color.White)
            if (sub.isNotBlank()) Text(sub, style = MaterialTheme.typography.bodySmall, color = Soft)
        }
        Icon(Icons.Outlined.ChevronRight, null, tint = Soft)
    }
}
