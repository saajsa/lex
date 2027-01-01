package com.legumlex.client.feature.team.counsel

import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.legumlex.client.data.api.ApiClient
import com.legumlex.client.data.api.uriToFilePart
import com.legumlex.client.data.team.teamCall
import com.legumlex.client.data.team.teamError
import com.legumlex.client.feature.associate.rememberPickers
import com.legumlex.client.feature.board.str
import com.legumlex.client.feature.profile.Profile
import com.legumlex.client.ui.theme.Lex
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** The counsel's own photo (screen 16): what those who apply see on the join link. Shown only when the server can change it. */
@Composable
internal fun MyPhoto(p: Profile, onChanged: () -> Unit) {
    val info = p.photo ?: return
    val context = LocalContext.current
    val api = remember { ApiClient.get(context) }
    val scope = rememberCoroutineScope()
    var choosing by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var said by remember { mutableStateOf<String?>(null) }
    val pickers = rememberPickers { uri: Uri ->
        busy = true; said = null
        scope.launch {
            try {
                // 12 MB, the server's limit; a file that cannot be opened is a sentence, not a crash.
                val part = runCatching { uriToFilePart(context, uri, maxBytes = 12 * 1024 * 1024) }.getOrNull()
                if (part == null) said = "That photo could not be read, or is over 12 MB." else teamCall { api.ownPhotoSet(part) }
                    .onSuccess { said = it["message"].str(); TeamPhotos.clear(); onChanged() }
                    .onFailure { said = teamError(it).say }
            } finally {
                // The camera's shot (rememberPickers) is not kept.
                java.io.File(context.cacheDir, "docs/join_photo.jpg").delete()
                busy = false
            }
        }
    }
    val load: suspend () -> androidx.compose.ui.graphics.ImageBitmap? = {
        val v = info.version
        if (v == null) null else TeamPhotos.get("own$v") ?: runCatching {
            withContext(Dispatchers.IO) { api.ownPhoto().use { val b = it.bytes(); BitmapFactory.decodeByteArray(b, 0, b.size) } }
        }.getOrNull()?.asImageBitmap()?.also { TeamPhotos.put("own$v", it) }
    }
    val face: @Composable (androidx.compose.ui.unit.Dp) -> Unit = { size -> Face(p.name, load, size, key = info.version ?: "", ring = TeamGold) }
    Column {
        Surface(color = TeamInk, shape = MaterialTheme.shapes.large, modifier = Modifier.fillMaxWidth()) {
            Row(Modifier.padding(16.dp), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Your Profile", color = TeamGold, style = MaterialTheme.typography.labelSmall)
                    Text(p.name, color = androidx.compose.ui.graphics.Color.White, style = MaterialTheme.typography.titleLarge)
                    p.position?.let { Text(it, color = androidx.compose.ui.graphics.Color.White.copy(alpha = 0.8f), style = MaterialTheme.typography.bodyMedium) }
                    Spacer(Modifier.height(10.dp))
                    Surface(onClick = { choosing = true }, enabled = !busy, color = TeamGold, shape = androidx.compose.foundation.shape.CircleShape) {
                        Row(Modifier.padding(horizontal = 14.dp, vertical = 8.dp), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                            Icon(Icons.Outlined.PhotoCamera, null, tint = androidx.compose.ui.graphics.Color.Black, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(if (busy) "Saving" else "Change Photo", color = androidx.compose.ui.graphics.Color.Black, style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
                face(96.dp)
            }
        }
        said?.let { Note(it) }
        if (info.forTeam) {
            Section("On Your Join Link")
            EdgeRow(TeamInk, p.name, p.position.orEmpty(), lead = { face(48.dp) })
        }
    }
    if (choosing) AlertDialog(
        onDismissRequest = { choosing = false },
        containerColor = Lex.colors.card,
        title = { Text("Change Photo") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                TeamButton("Take A Photo", primary = true) { choosing = false; pickers.first() }
                TeamButton("Choose From Gallery") { choosing = false; pickers.second() }
            }
        },
        confirmButton = { TextButton(onClick = { choosing = false }) { Text("Back") } },
    )
}
