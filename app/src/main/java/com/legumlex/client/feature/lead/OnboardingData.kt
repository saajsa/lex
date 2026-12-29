package com.legumlex.client.feature.lead

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DocumentScanner
import androidx.compose.material.icons.outlined.UploadFile
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.legumlex.client.ui.components.WizardTextField
import com.legumlex.client.ui.theme.Lex
import org.json.JSONObject
import retrofit2.HttpException

// The registration's documents as the server reports them (lead/onboarding), and the card the certificate panel draws.

data class OnbDoc(val type: String, val label: String, val description: String, val required: Boolean,
                  val uploaded: Boolean, val kept: Boolean, val name: String?, val read: Boolean?, val fields: List<Pair<String, String>>,
                  val problem: String?)

data class OnbStanding(val email: String, val problem: String, val types: List<Pair<String, String>>,
                       val entityType: String?, val documents: List<OnbDoc>, val allUploaded: Boolean,
                       val reopened: Boolean, val reviewNote: String,
                       /** What each kind asks for, when the server says ("You will need …"). */
                       val needs: Map<String, List<String>> = emptyMap())

internal fun Any?.s(): String = (this as? String).orEmpty()

@Suppress("UNCHECKED_CAST")
internal fun standingOf(d: Map<String, Any?>) = OnbStanding(
    email = d["email"].s(),
    problem = d["problem"].s(),
    types = (d["entity_types"] as? List<Map<String, Any?>>).orEmpty().map { it["value"].s() to it["label"].s() },
    entityType = (d["entity_type"] as? String)?.takeIf { it.isNotBlank() },
    documents = (d["documents"] as? List<Map<String, Any?>>).orEmpty().map { x ->
        OnbDoc(x["type"].s(), x["label"].s(), x["description"].s(), x["required"] == true, x["uploaded"] == true,
            x["kept"] == true, x["name"] as? String, x["read"] as? Boolean,
            (x["fields"] as? List<Map<String, Any?>>).orEmpty().map { it["label"].s() to it["value"].s() },
            (x["problem"] as? String)?.takeIf { it.isNotBlank() })
    },
    allUploaded = d["all_uploaded"] == true,
    reopened = d["reopened"] == true,
    reviewNote = d["review_note"].s(),
    needs = (d["entity_types"] as? List<Map<String, Any?>>).orEmpty().associate { it["value"].s() to (it["needs"] as? List<*>).orEmpty().mapNotNull { n -> n as? String } },
)

/** The server's own words, from a refusal. */
internal fun Throwable.said(fallback: String): String = when (this) {
    is HttpException -> runCatching { JSONObject(response()?.errorBody()?.string().orEmpty()).optString("message") }.getOrNull()
        .orEmpty().ifBlank { fallback }
    else -> fallback
}

/** One document: what it is, then Scan / Choose, its reading, or what is on file. */
@Composable
internal fun DocCard(d: OnbDoc, busy: String, busySince: Long, reopened: Boolean,
                    onScan: () -> Unit, onPick: () -> Unit, onRemove: () -> Unit, canRemove: Boolean = true, progress: Float? = null,
                    /** Scan Again and Replace on a document that is fine too (the web's Add Counsel offers Replace on every upload). */
                    replace: Boolean = false,
                    /** The description goes behind an (i) beside the title (titles-only cards). */
                    descTip: Boolean = false) {
    val bad = d.problem != null
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Lex.colors.card)
            .border(1.dp, if (bad) Lex.colors.danger.solid else Lex.colors.border, RoundedCornerShape(12.dp)).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                val hasDesc = d.description.isNotBlank() && d.description != d.label
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(d.label + if (d.required) "" else " (Optional)", style = MaterialTheme.typography.titleSmall, color = Lex.colors.foreground)
                    if (hasDesc && descTip) com.legumlex.client.feature.board.InfoTip(d.description, label = "About ${d.label}")
                }
                if (hasDesc && !descTip)
                    Text(d.description, style = MaterialTheme.typography.bodySmall, color = Lex.colors.mutedForeground)
            }
            val tag = when {
                busy == d.type -> null
                bad -> "Needs Replacing"
                d.kept -> "On File"
                d.uploaded -> (if (reopened) "New · " else "") + (if (d.read == true) "Read" else "Not Read")
                else -> null
            }
            tag?.let {
                Text(it, style = MaterialTheme.typography.labelMedium,
                    color = if (bad) Lex.colors.danger.softText else if (d.uploaded && d.read == true || d.kept) Lex.colors.foreground else Lex.colors.mutedForeground,
                    modifier = Modifier.clip(RoundedCornerShape(6.dp)).background(Lex.colors.muted).padding(horizontal = 8.dp, vertical = 3.dp))
            }
        }
        when {
            busy == d.type && progress != null && progress < 1f -> Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                androidx.compose.material3.LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth(), color = Lex.colors.foreground, trackColor = Lex.colors.muted)
                Text("Sending " + (progress * 100).toInt() + "%", style = MaterialTheme.typography.bodySmall, color = Lex.colors.mutedForeground)
            }
            busy == d.type -> Reading(busySince)
            d.kept || d.uploaded -> {
                if (d.kept) Text("On file from your registration.", style = MaterialTheme.typography.bodyMedium, color = Lex.colors.foreground)
                else if (!d.name.isNullOrBlank()) Text(d.name, style = MaterialTheme.typography.bodyMedium, color = Lex.colors.foreground)
                d.problem?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = Lex.colors.danger.softText) }
                d.fields.forEach { (k, v) ->
                    Row { Text(k, Modifier.width(120.dp), style = MaterialTheme.typography.bodySmall, color = Lex.colors.mutedForeground)
                        Text(v, style = MaterialTheme.typography.bodySmall, color = Lex.colors.foreground) }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (d.kept || bad || replace) {
                        DocButton("Scan Again", Icons.Outlined.DocumentScanner, busy.isEmpty(), onScan)
                        DocButton("Replace", Icons.Outlined.UploadFile, busy.isEmpty(), onPick)
                    }
                    Spacer(Modifier.weight(1f))
                    if (canRemove) TextButton(onClick = onRemove, enabled = busy.isEmpty()) { Text("Remove", color = Lex.colors.danger.softText) }
                }
            }
            else -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                DocButton("Scan", Icons.Outlined.DocumentScanner, busy.isEmpty(), onScan)
                DocButton("Choose File", Icons.Outlined.UploadFile, busy.isEmpty(), onPick)
            }
        }
    }
}

@Composable
private fun DocButton(text: String, icon: androidx.compose.ui.graphics.vector.ImageVector, enabled: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.clip(RoundedCornerShape(8.dp)).border(1.dp, Lex.colors.input, RoundedCornerShape(8.dp))
            .clickable(enabled = enabled, onClick = onClick).padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = if (enabled) Lex.colors.foreground else Lex.colors.faint, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Text(text, style = MaterialTheme.typography.labelLarge, color = if (enabled) Lex.colors.foreground else Lex.colors.faint)
    }
}

/** A document being uploaded and read: the whole call (up to two minutes). */
@Composable
internal fun Reading(since: Long) {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(since) { while (true) { kotlinx.coroutines.delay(1000); now = System.currentTimeMillis() } }
    Row(verticalAlignment = Alignment.CenterVertically) {
        CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = Lex.colors.mutedForeground)
        Spacer(Modifier.width(10.dp))
        Text(if (now - since < 20_000) "Reading…" else "Still reading your document…",
            style = MaterialTheme.typography.bodyMedium, color = Lex.colors.foreground)
    }
}

@Composable
internal fun Field(f: MutableMap<String, String>, key: String, label: String, help: String, upper: Boolean = false,
                  lines: Int = 1, digits: Boolean = false, phone: Boolean = false, placeholder: String = "") {
    WizardTextField(label, f[key].orEmpty(), { v -> f[key] = if (upper) v.uppercase() else v }, help = help, lines = lines, placeholder = placeholder,
        keyboardType = when { digits -> KeyboardType.Number; phone -> KeyboardType.Phone; else -> KeyboardType.Text },
        prefix = if (key == "phonenumber" && digits) "+91" else "")
}

@Composable
internal fun Locked(label: String, value: String, help: String) = WizardTextField(label, value, help = help, locked = true)
