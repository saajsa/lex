package com.legumlex.client.feature.reports

import android.content.Context
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AddPhotoAlternate
import androidx.compose.material.icons.outlined.BugReport
import androidx.compose.material.icons.outlined.Inbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.legumlex.client.BuildConfig
import com.legumlex.client.data.api.ApiClient
import com.legumlex.client.data.auth.SessionRole
import com.legumlex.client.feature.demo.ErrorReports
import com.legumlex.client.feature.demo.StepPicture
import com.legumlex.client.feature.demo.refusalText
import com.legumlex.client.feature.demo.shotJpeg
import com.legumlex.client.feature.more.MenuRow
import com.legumlex.client.ui.components.LegumSecondaryButton
import com.legumlex.client.ui.components.LexCard
import com.legumlex.client.ui.components.SegmentedToggle
import com.legumlex.client.ui.components.WizardDialog
import com.legumlex.client.ui.components.WizardFrame
import com.legumlex.client.ui.components.WizardHeading
import com.legumlex.client.ui.components.WizardTextArea
import com.legumlex.client.ui.theme.Lex
import kotlinx.coroutines.launch
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.RequestBody.Companion.toRequestBody

/** A lead's token is answered 401, which ends the sign-in; before the stored role is read, a lead cannot be told apart. */
internal fun mayAskReports(roleKnown: Boolean, lead: Boolean): Boolean = roleKnown && !lead

/** REQ-151: Report A Problem and My Reports. Everything stays hidden until GET reports has answered (an older server says 404). */
object Reports {
    var available by mutableStateOf(false)
        private set
    /** The open dialog: a screen name for the wizard ("" from the menu), or [LIST] for My Reports. */
    var open by mutableStateOf<String?>(null)
    const val LIST = "\u0000list"

    @Volatile var lastFailed: Pair<String, Int>? = null
        private set

    fun failed(path: String, code: Int) { if (!path.endsWith("/reports")) lastFailed = path to code }

    suspend fun refresh(context: Context) {
        // A lead's token is answered 401, which would end the sign-in: never asked.
        available = mayAskReports(SessionRole.known.value, SessionRole.lead.value) && runCatching { ApiClient.get(context).myReports() }.isSuccess
    }
}

internal val REPORT_KINDS = listOf("broken" to "Broken", "confusing" to "Confusing", "idea" to "Idea")
internal const val REPORT_MAX = 5000

internal fun reportReady(kind: String, text: String): Boolean = kind.isNotEmpty() && text.trim().length in 5..REPORT_MAX

/** The text fields of POST reports (REQ-151 contract); empty ones are left out. */
internal fun reportFields(kind: String, text: String, screen: String, device: String, android: String, failed: Pair<String, Int>?): List<Pair<String, String>> = listOf(
    "kind" to kind,
    "text" to text.trim(),
    "app" to "client",
    "version" to BuildConfig.VERSION_NAME,
    "screen" to screen,
    "device" to device,
    "android" to android,
    "request_path" to failed?.first.orEmpty(),
    "request_code" to failed?.second?.toString().orEmpty(),
).filter { it.second.isNotEmpty() }

/** The two menu rows, shown once the server has the reports. */
@Composable
fun ReportRows() {
    val context = LocalContext.current
    LaunchedEffect(Unit) { Reports.refresh(context) }
    if (!Reports.available) return
    LexCard {
        MenuRow(Icons.Outlined.BugReport, "Report A Problem", "Tell us what is broken or confusing", { Reports.open = "" })
        HorizontalDivider(color = Lex.colors.border)
        MenuRow(Icons.Outlined.Inbox, "My Reports", "What you sent, and where it stands", { Reports.open = Reports.LIST })
    }
}

/** Under a failed screen's Try Again. */
@Composable
fun ReportThis() {
    if (Reports.available) TextButton(onClick = { Reports.open = ErrorReports.screen }) { Text("Report This", color = Lex.colors.foreground) }
}

/** The dialogs, held by the shell. [account] changing asks the server again. */
@Composable
fun ReportsHost(account: Any?) {
    val context = LocalContext.current
    val known by SessionRole.known.collectAsState()
    LaunchedEffect(account, known) { Reports.refresh(context) }
    val open = Reports.open ?: return
    if (open == Reports.LIST) MyReports { Reports.open = null }
    else ReportWizard(open.ifEmpty { ErrorReports.screen }, onClose = { Reports.open = null })
}

@Composable
private fun ReportWizard(screen: String, onClose: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var step by rememberSaveable { mutableStateOf(0) }
    var kind by rememberSaveable { mutableStateOf("") }
    var text by rememberSaveable { mutableStateOf("") }
    var shot by rememberSaveable { mutableStateOf<String?>(null) }
    var sending by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var ticket by rememberSaveable { mutableStateOf<String?>(null) }
    var message by rememberSaveable { mutableStateOf("") }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri -> if (uri != null) { shot = uri.toString(); error = null } }

    WizardDialog(onDismiss = { if (!sending) onClose() }) {
        if (sending || ticket != null) ReportFlight(ticket, message, onMyReports = { Reports.open = Reports.LIST }, onDone = onClose)
        else WizardFrame(
            title = "Report A Problem", steps = listOf("What Happened", "Screenshot"), step = step,
            ready = step == 1 || reportReady(kind, text), saving = sending, saveLabel = "Send", savingLabel = "Sending…",
            error = error, onClose = { if (!sending) onClose() }, onStep = { error = null; step = it },
            onSave = {
                sending = true; error = null
                scope.launch {
                    val parts = reportFields(kind, text, screen, "${Build.MANUFACTURER} ${Build.MODEL}", Build.VERSION.RELEASE.orEmpty(), Reports.lastFailed)
                        .map { (k, v) -> MultipartBody.Part.createFormData(k, v) }.toMutableList()
                    shot?.let(Uri::parse)?.let { uri ->
                        val jpeg = shotJpeg(context, uri)
                        if (jpeg == null) { error = "That image could not be attached. Choose another, or send without it."; sending = false; return@launch }
                        parts += MultipartBody.Part.createFormData("screenshot", "screenshot.jpg", jpeg.toRequestBody("image/jpeg".toMediaType()))
                    }
                    runCatching { ApiClient.get(context).sendReport(parts) }
                        .onSuccess { r ->
                            message = (r["message"] as? String).orEmpty()
                            ticket = ((r["ticket"] as? Number)?.toInt() ?: r["ticket"])?.toString().orEmpty()
                        }
                        .onFailure { e -> error = refusalText(e) }
                    sending = false
                }
            },
        ) {
            if (step == 0) {
                StepPicture(Icons.Outlined.BugReport)
                WizardHeading("What Happened", "")
                SegmentedToggle(options = REPORT_KINDS, selected = kind, onSelect = { kind = it })
                Spacer(Modifier.height(12.dp))
                WizardTextArea(text, { text = it }, placeholder = "What you did, and what you saw", maxChars = REPORT_MAX, minHeight = 160)
                Spacer(Modifier.height(8.dp))
                Text("Please don't include case details or passwords.", style = MaterialTheme.typography.bodySmall, color = Lex.colors.secondaryForeground)
            } else {
                StepPicture(Icons.Outlined.AddPhotoAlternate)
                WizardHeading("Screenshot", "")
                Text("Optional. Take a screenshot of the screen first, then choose it here.", style = MaterialTheme.typography.bodySmall, color = Lex.colors.secondaryForeground)
                Spacer(Modifier.height(14.dp))
                shot?.let { s ->
                    coil.compose.AsyncImage(
                        model = Uri.parse(s), contentDescription = "The screenshot to send", contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxWidth().heightIn(max = 240.dp).clip(RoundedCornerShape(8.dp)),
                    )
                    Spacer(Modifier.height(10.dp))
                    LegumSecondaryButton("Remove Screenshot", { shot = null }, enabled = !sending)
                } ?: LegumSecondaryButton("Attach Screenshot", {
                    pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                }, enabled = !sending)
            }
        }
    }
}

@Composable
private fun MyReports(onClose: () -> Unit) {
    val context = LocalContext.current
    var rows by remember { mutableStateOf<List<Map<*, *>>?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) {
        runCatching { ApiClient.get(context).myReports() }
            .onSuccess { r -> rows = (r["data"] as? List<*>).orEmpty().filterIsInstance<Map<*, *>>() }
            .onFailure { error = "Your reports could not be read. Check your connection and try again." }
    }
    WizardDialog(onDismiss = onClose) {
        WizardFrame(
            title = "My Reports", steps = listOf("My Reports"), step = 0, ready = true, saving = false, saveLabel = "",
            error = error, onClose = onClose, onStep = { }, onSave = { }, showActions = false,
        ) {
            val list = rows
            if (list != null && list.isEmpty()) Text("You have not sent a report yet.", color = Lex.colors.secondaryForeground)
            else if (list == null && error == null) Text("Loading…", color = Lex.colors.secondaryForeground)
            list?.forEach { r ->
                Column(Modifier.fillMaxWidth().padding(vertical = 10.dp)) {
                    // Moshi reads every number as a Double.
                    Text("#${(r["ticket"] as? Number)?.toInt() ?: r["ticket"]} · ${r["status"] ?: ""}", style = MaterialTheme.typography.titleSmall, color = Lex.colors.foreground)
                    Text(r["text"]?.toString().orEmpty(), style = MaterialTheme.typography.bodySmall, color = Lex.colors.foreground)
                    Text(r["date"]?.toString().orEmpty().take(10), style = MaterialTheme.typography.bodySmall, color = Lex.colors.mutedForeground)
                }
                HorizontalDivider(color = Lex.colors.border)
            }
        }
    }
}
