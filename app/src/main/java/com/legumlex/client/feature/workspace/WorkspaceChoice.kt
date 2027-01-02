package com.legumlex.client.feature.workspace

import com.legumlex.client.feature.counsel.isVerified
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.legumlex.client.feature.board.Cormorant
import com.legumlex.client.ui.brand.LegumMark

private val Ink = Color(0xFF151513)
private val Paper = Color(0xFFF4F3EF)
private val Gold = Color(0xFFF5C518)

/**
 * Profile's Workspace card (REQ-010, 10a and 10b): the server's list with the status in its own word and note, Add Counsel
 * Workspace or Fix And Resubmit where the server says it can be added, Remove where it can be removed. The server decides which of
 * them show (can_add, can_remove). No row to the other side (REQ-184): sign out and use the other door.
 */
@Composable
fun WorkspaceCard(onAdd: () -> Unit, onRemoved: (String) -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val repo = remember { WorkspaceRepository(context) }
    val ws by WorkspaceSession.workspaces.collectAsState()
    var confirm by remember { androidx.compose.runtime.mutableStateOf(false) }
    var busy by remember { androidx.compose.runtime.mutableStateOf(false) }
    var error by remember { androidx.compose.runtime.mutableStateOf("") }
    // Read afresh each time Profile opens: the firm may have verified, sent back or suspended the workspace since.
    LaunchedEffect(Unit) { repo.state() }
    val w = ws ?: return
    val counsel = w.counsel
    if (counsel == null) return
    com.legumlex.client.ui.components.LexCard(title = "Workspaces") {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            val body = androidx.compose.material3.MaterialTheme.typography.bodyMedium
            val ink = com.legumlex.client.ui.theme.Lex.colors.foreground
            val soft = com.legumlex.client.ui.theme.Lex.colors.mutedForeground
            run {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Counsel: " + counsel.statusText, style = body, color = ink)
                    // REQ-116: the Verified mark, once the firm has checked the certificate.
                    if (com.legumlex.client.feature.board.BoardHub.notice.collectAsState().value.isVerified()) com.legumlex.client.feature.counsel.VerifiedMark(Modifier.padding(start = 6.dp))
                }
                if (counsel.note.isNotBlank()) Text(counsel.note, style = androidx.compose.material3.MaterialTheme.typography.bodySmall, color = soft)
            }
            if (error.isNotBlank()) Text(error, style = androidx.compose.material3.MaterialTheme.typography.bodySmall, color = com.legumlex.client.ui.theme.Lex.colors.danger.softText)
            if (counsel.canAdd) androidx.compose.material3.OutlinedButton(onClick = onAdd, shape = RoundedCornerShape(8.dp)) {
                Text(if (counsel.status == "rejected") "Fix And Resubmit" else "Add Counsel Workspace", color = ink)
            }
            // Aligned with the text above (no button inset), at the card's own gap.
            if (counsel.canRemove) androidx.compose.material3.TextButton(onClick = { confirm = true }, enabled = !busy,
                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 0.dp, vertical = 8.dp)) {
                Text("Remove Counsel Workspace", color = com.legumlex.client.ui.theme.Lex.colors.danger.softText)
            }
        }
    }
    if (confirm) androidx.compose.material3.AlertDialog(
        onDismissRequest = { confirm = false },
        title = { Text("Remove Counsel Workspace?") },
        text = { Text("Your Counsel workspace and its Daily Board are closed on this account. Your Client Area stays as it is.") },
        confirmButton = {
            androidx.compose.material3.TextButton({
                confirm = false; busy = true; error = ""
                scope.launch {
                    repo.remove().onSuccess { (_, msg) -> busy = false; onRemoved(msg.ifBlank { "Your Counsel workspace has been removed." }) }
                        .onFailure { busy = false; error = it.message.orEmpty() }
                }
            }) { Text("Remove", color = com.legumlex.client.ui.theme.Lex.colors.danger.softText) }
        },
        dismissButton = { androidx.compose.material3.TextButton({ confirm = false }) { Text("Cancel", color = com.legumlex.client.ui.theme.Lex.colors.foreground) } },
        containerColor = com.legumlex.client.ui.theme.Lex.colors.card,
    )
}

/**
 * The paused screen, as the web's /board/paused: a counsel-only account whose workspace is paused while the person is engaged with
 * the firm. Sign Out is the only way on; the cases and credits are kept.
 */
@Composable
fun WorkspacePausedScreen(onSignOut: () -> Unit) {
    Box(Modifier.fillMaxSize().background(Ink)) {
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(horizontal = 28.dp), verticalArrangement = Arrangement.Center) {
            LegumMark(26.dp, fillColor = Paper)
            Spacer(Modifier.height(10.dp))
            Text("COUNSEL", fontFamily = com.legumlex.client.ui.theme.Display, fontWeight = FontWeight.SemiBold, fontSize = 11.sp, letterSpacing = 2.2.sp, color = Gold)
            Spacer(Modifier.height(30.dp))
            Text("Paused,", fontFamily = Cormorant, fontWeight = FontWeight.Medium, fontSize = 36.sp, lineHeight = 40.sp, color = Paper)
            Text("for now.", fontFamily = Cormorant, fontStyle = FontStyle.Italic, fontSize = 36.sp, lineHeight = 40.sp, color = Paper)
            Spacer(Modifier.height(16.dp))
            Text(pausedText(com.legumlex.client.feature.board.BoardHub.pausedMessage.collectAsState().value), fontSize = 15.sp, lineHeight = 23.sp, color = Color(0xFFA3A19A))
            Spacer(Modifier.height(36.dp))
            Box(
                Modifier.fillMaxWidth().height(52.dp).clip(RoundedCornerShape(12.dp)).background(Paper).clickable(onClick = onSignOut),
                contentAlignment = Alignment.Center,
            ) { Text("Sign Out", fontWeight = FontWeight.Medium, fontSize = 15.sp, color = Ink) }
        }
    }
}

/** The server's words for the pause when it sent them, else the web's sentence. */
internal fun pausedText(server: String?): String = server?.takeIf { it.isNotBlank() } ?: PAUSED_TEXT

const val PAUSED_TEXT = "Your Counsel workspace is paused while you are engaged with the firm. Your cases and credits are kept."
