package com.legumlex.client.feature.counsel

import android.content.Context
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.legumlex.client.data.api.ApiClient
import com.legumlex.client.feature.auth.DeskYellow
import com.legumlex.client.feature.board.AccountNotice
import com.legumlex.client.feature.board.BoardHub
import com.legumlex.client.feature.board.InfoTip
import com.legumlex.client.feature.board.VerifyNeeds
import com.legumlex.client.feature.board.parseNeeds
import com.legumlex.client.ui.components.WizardTextField
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.outlined.Circle
import androidx.compose.material3.Icon
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import com.legumlex.client.feature.lead.DocCard
import com.legumlex.client.feature.lead.OnbDoc
import com.legumlex.client.feature.lead.s
import com.legumlex.client.feature.scanner.rememberDocumentScannerLauncher
import com.legumlex.client.ui.components.LegumPrimaryButton
import com.legumlex.client.ui.components.LegumSecondaryButton
import com.legumlex.client.ui.theme.Lex
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/*
 * Counsel in two stages (REQ-116): a workspace opens without a certificate (Unverified); the advocate adds the Bar Council
 * certificate whenever they like, it goes for review (In Review), and the firm's check makes the account Verified. The server
 * names the stage (account.state) with its own title and message; the app draws them and the Verified mark, and decides nothing.
 */

/** The account stages the server names. */
const val STATE_UNVERIFIED = "unverified"
const val STATE_IN_REVIEW = "in_review"
const val STATE_VERIFIED = "verified"

/** Paid actions wait while the account is under the firm's review, or has no certificate yet (state "pending" is the older, single stage). */
fun AccountNotice?.awaitsApproval(): Boolean = this?.state in setOf("pending", STATE_UNVERIFIED, STATE_IN_REVIEW)

/** Only the Verified stage carries the mark. */
fun AccountNotice?.isVerified(): Boolean = this?.state == STATE_VERIFIED

/** Where a certificate can still be added: the Unverified stage alone. */
fun AccountNotice?.canAddCertificate(): Boolean = this?.state == STATE_UNVERIFIED

/** The paid-action refusal that names the stage (403, same body as pending_approval). */
const val CODE_VERIFY_REQUIRED = "verify_required"

/**
 * The server's verification stage: {state, title, message, certificate (is one on file)}; REQ-116 A4: pan (on file; the contract
 * says masked, so a string is shown as sent) and needs {certificate, pan}.
 */
data class Verification(
    val state: String, val title: String, val message: String, val certificate: Boolean,
    val pan: Boolean = false, val panShown: String = "", val needs: VerifyNeeds? = null,
)

@Suppress("UNCHECKED_CAST")
internal fun verificationOf(d: Map<String, Any?>?): Verification? {
    val v = (d?.get("verification") as? Map<String, Any?>) ?: return null
    val state = v["state"].s().takeIf { it.isNotBlank() } ?: return null
    val panShown = (v["pan"] as? String).orEmpty().trim()
    return Verification(state, v["title"].s(), v["message"].s(), v["certificate"] == true, v["pan"] == true || panShown.isNotEmpty(), panShown, parseNeeds(v["needs"]))
}

/** The PAN's shape, as the staff app and the server check it (Registration_service::counsel_review_check). */
private val PAN_RE = Regex("[A-Z]{5}[0-9]{4}[A-Z]")

/** The server's words for a PAN of the wrong shape, or "" (blank is allowed: the PAN is optional until verification). */
internal fun panProblem(pan: String): String =
    if (pan.isBlank() || PAN_RE.matches(pan.trim().uppercase())) "" else "The PAN should be ten characters, like ABCDE1234F."

/** The web's own reading (Counsel_verify): no certificate on file, and the stage's words say the last one was not accepted. */
internal fun certificateRefused(certificate: Boolean, message: String): Boolean = !certificate && message.contains("was not accepted")

/** One line of the Verify checklist: what Verified needs and where it stands. */
data class CheckRow(val label: String, val status: String, val done: Boolean, val refused: Boolean = false)

/** The two things Verified needs, each with its state, as the web's checklist shows them (Counsel_verify). */
internal fun checklist(v: Verification): List<CheckRow> {
    val refused = certificateRefused(v.certificate, v.message)
    val cert = when {
        v.certificate && v.pan -> "In Review"
        v.certificate -> "On File"
        refused -> "Not Accepted"
        else -> "Needed"
    }
    return listOf(CheckRow("Bar Council Enrolment Certificate", cert, v.certificate, refused), CheckRow("PAN", if (v.pan) "On File" else "Needed", v.pan))
}

/** "1 of 2": how many of the checklist are in. */
internal fun checkCount(rows: List<CheckRow>): String = "${rows.count { it.done }} of ${rows.size}"

/** What the account still needs, from account.needs (an older server without needs: the certificate). */
private fun AccountNotice.missing(): VerifyNeeds = needs ?: VerifyNeeds(certificate = true, pan = false)

/** The notice's title says what is missing (REQ-116 A4); the server's words stay behind the (i). Other stages keep the server's title. */
fun verifyTitle(n: AccountNotice): String {
    if (n.state != STATE_UNVERIFIED) return n.title
    val m = n.missing()
    return when {
        certificateRefused(!m.certificate, n.message) -> "Certificate Not Accepted"
        m.certificate && m.pan -> "Certificate And PAN Needed"
        m.pan -> "PAN Needed"
        m.certificate -> "Certificate Needed"
        else -> n.title
    }
}

/** The action that opens Verify Your Account: one short word, so the notice's title (what is missing) fits beside it. */
@Suppress("UNUSED_PARAMETER")
fun verifyAction(n: AccountNotice?): String = "Verify"

/** The one place anything asks for the certificate sheet (banner, First Steps, paywall). */
object VerifyBus {
    private val _open = MutableStateFlow(false)
    val open: StateFlow<Boolean> = _open.asStateFlow()
    fun show() { _open.value = true }
    fun dismiss() { _open.value = false }
}

interface VerifyApi {
    suspend fun state(): Result<Verification?>
    suspend fun upload(uri: Uri, onProgress: (Float) -> Unit): Result<Pair<OnbDoc?, String>>
    suspend fun send(pan: String?): Result<Verification?>
    suspend fun remove(): Result<Verification?>
}

class VerifyRepository(private val context: Context) : VerifyApi {
    private val api = ApiClient.get(context)

    @Suppress("UNCHECKED_CAST")
    override suspend fun state(): Result<Verification?> = runCatching { verificationOf(api.certificateState()["data"] as? Map<String, Any?>) }
        .recoverCatching { throw it.counselRefusal("Your verification could not be loaded. Please try again.") }

    /** The certificate, read as it uploads: the document as the server reports it. */
    @Suppress("UNCHECKED_CAST")
    override suspend fun upload(uri: Uri, onProgress: (Float) -> Unit): Result<Pair<OnbDoc?, String>> = runCatching {
        val d = api.certificateUpload(documentParts(context, CERT_TYPE, uri, onProgress))["data"] as? Map<String, Any?> ?: emptyMap()
        val doc = standingOfCounsel(d["standing"] as? Map<String, Any?> ?: emptyMap()).onb.documents.firstOrNull { it.type == CERT_TYPE }
        doc to listOf(d["notice"].s(), d["warning"].s()).filter { it.isNotBlank() }.distinct().joinToString(" ")
    }.recoverCatching { throw it.counselRefusal("The file could not be uploaded. Please try again.") }

    @Suppress("UNCHECKED_CAST")
    /** Sends the certificate read above and/or the PAN (null: none typed); a refusal about the PAN names field pan_number. */
    override suspend fun send(pan: String?): Result<Verification?> = runCatching { verificationOf(api.certificateSend(pan)["data"] as? Map<String, Any?>) }
        .recoverCatching { throw it.counselRefusal("Your certificate could not be sent. Please try again.") }

    @Suppress("UNCHECKED_CAST")
    override suspend fun remove(): Result<Verification?> = runCatching { verificationOf(api.certificateRemove()["data"] as? Map<String, Any?>) }
        .recoverCatching { throw it.counselRefusal("Your certificate could not be taken back. Please try again.") }
}

internal const val CERT_TYPE = "bar_council_id"

/** What a stage becomes on the shared banner state once the server has changed it (the next board load confirms it). */
internal fun noticeFor(v: Verification?): AccountNotice? = v?.let { AccountNotice(it.state, it.title, it.message, it.needs) }

/**
 * Verify Your Account, in one panel (REQ-116, A4): the stage's title (its words behind the (i)), the checklist of the two things
 * Verified needs, then the certificate (Scan or Choose File, or Remove once on file) and the PAN (typed, or shown once on file), and
 * Send For Review. A PAN alone can be sent when the certificate is on file. [skip] is the wizard's Add Later; [onSent] runs once the
 * account has left Unverified.
 */
@Composable
fun CertificatePanel(onSent: () -> Unit, skip: (() -> Unit)? = null, skipLabel: String = "Add Later") {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val repo = remember { VerifyRepository(context) }
    var v by remember { mutableStateOf<Verification?>(null) }
    var loaded by remember { mutableStateOf(false) }
    var doc by remember { mutableStateOf<OnbDoc?>(null) }
    var busy by remember { mutableStateOf("") }
    var since by remember { mutableLongStateOf(0L) }
    var progress by remember { mutableStateOf<Float?>(null) }
    var error by remember { mutableStateOf("") }
    var notice by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf(false) }
    var pan by remember { mutableStateOf("") }
    var panError by remember { mutableStateOf("") }

    LaunchedEffect(Unit) { repo.state().onSuccess { v = it }.onFailure { error = it.message.orEmpty() }; loaded = true }

    fun upload(uri: Uri) = scope.launch {
        busy = CERT_TYPE; since = System.currentTimeMillis(); error = ""; notice = ""; progress = 0f
        repo.upload(uri) { progress = it }.onSuccess { (d, n) -> doc = d; notice = n }.onFailure { error = it.message.orEmpty() }
        progress = null; busy = ""
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> if (uri != null) upload(uri) }
    val scan = rememberDocumentScannerLauncher { uri -> if (uri != null) upload(uri) }

    fun send(stage: Verification) {
        panError = panProblem(pan)
        if (panError.isNotEmpty()) return
        busy = "send"; error = ""
        scope.launch {
            repo.send(pan.trim().uppercase().ifBlank { null }).onSuccess { n ->
                v = n; doc = null; pan = ""; BoardHub.setNotice(noticeFor(n))
                if (n?.state != STATE_UNVERIFIED) onSent()
            }.onFailure { e -> if ((e as? CounselRefused)?.field == "pan_number") panError = e.message.orEmpty() else error = e.message.orEmpty() }
            busy = ""
        }
    }

    val stage = v
    // Our own title and line: the server's document label says "(Optional)", which the sheet and Add Later already say.
    val shown = (doc ?: OnbDoc(CERT_TYPE, "", "", true, false, false, null, null, emptyList(), null))
        .copy(label = "Bar Council Certificate Or ID Card", description = "Scan it with the camera, or choose a PDF, JPG or PNG of up to 10 MB.", required = true)
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (stage != null) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stage.title, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, color = Lex.colors.foreground)
                if (stage.message.isNotBlank()) InfoTip(stage.message, label = "About ${stage.title}")
            }
            if (stage.state != STATE_VERIFIED) Checklist(checklist(stage))
        }
        when {
            !loaded -> Unit
            stage == null || stage.state == STATE_VERIFIED -> if (skip != null) LegumSecondaryButton("Done", { skip() })
            stage.state == STATE_IN_REVIEW -> {
                TextButton({ confirm = true }, enabled = busy.isEmpty()) { Text("Remove Certificate", color = Lex.colors.danger.softText) }
                if (stage.panShown.isNotEmpty()) PanOnFile(stage.panShown)
                if (skip != null) LegumSecondaryButton("Done", { skip() })
            }
            else -> {
                if (stage.certificate) TextButton({ confirm = true }, enabled = busy.isEmpty()) { Text("Remove Certificate", color = Lex.colors.danger.softText) }
                else DocCard(shown, busy, since, false, onScan = { scan() }, onPick = { picker.launch(arrayOf("application/pdf", "image/jpeg", "image/png")) },
                    onRemove = { confirm = true }, canRemove = true, progress = progress, replace = true, descTip = true)
                if (stage.pan) { if (stage.panShown.isNotEmpty()) PanOnFile(stage.panShown) }
                else WizardTextField("Your PAN", pan, { pan = it.uppercase().take(10); panError = "" }, error = panError, placeholder = "ABCDE1234F", enabled = busy.isEmpty())
                val fresh = doc?.uploaded == true && doc?.problem == null
                if (fresh || (stage.certificate && pan.isNotBlank())) LegumPrimaryButton(if (busy == "send") "Sending…" else "Send For Review", { send(stage) }, enabled = busy.isEmpty())
                if (skip != null) LegumSecondaryButton(skipLabel, { skip() }, enabled = busy.isEmpty())
            }
        }
        if (error.isNotBlank()) Text(error, style = MaterialTheme.typography.bodySmall, color = Lex.colors.danger.softText)
    }
    if (confirm) androidx.compose.material3.AlertDialog(
        onDismissRequest = { confirm = false },
        title = { Text("Remove This Certificate?") },
        text = { Text("It is taken back. You can add it again whenever you like.") },
        confirmButton = {
            TextButton({
                confirm = false; busy = "remove"; error = ""
                scope.launch {
                    repo.remove().onSuccess { n -> v = n; doc = null; BoardHub.setNotice(noticeFor(n)) }.onFailure { error = it.message.orEmpty() }
                    busy = ""
                }
            }) { Text("Remove", color = Lex.colors.danger.softText) }
        },
        dismissButton = { TextButton({ confirm = false }) { Text("Cancel", color = Lex.colors.foreground) } },
        containerColor = Lex.colors.card,
    )
}

/** The checklist: "1 of 2", then each thing Verified needs with its state (On File, In Review, Not Accepted, Needed). */
@Composable
private fun Checklist(rows: List<CheckRow>) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).border(1.dp, Lex.colors.border, RoundedCornerShape(8.dp)).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Checklist", Modifier.weight(1f), style = MaterialTheme.typography.titleSmall, color = Lex.colors.foreground)
            Text(checkCount(rows), style = MaterialTheme.typography.bodySmall, color = Lex.colors.mutedForeground)
        }
        rows.forEach { r ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(when { r.done -> Icons.Filled.CheckCircle; r.refused -> Icons.Filled.Error; else -> Icons.Outlined.Circle }, null, Modifier.size(18.dp),
                    tint = when { r.done -> Lex.colors.success.softText; r.refused -> Lex.colors.danger.softText; else -> Lex.colors.mutedForeground })
                Text(r.label, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, color = Lex.colors.foreground)
                Text(r.status, style = MaterialTheme.typography.bodySmall, color = if (r.refused) Lex.colors.danger.softText else Lex.colors.mutedForeground)
            }
        }
    }
}

/** The PAN once on file, masked as the server sends it. */
@Composable
private fun PanOnFile(masked: String) = Text("PAN On File: $masked", style = MaterialTheme.typography.bodyMedium, color = Lex.colors.mutedForeground)

/** Verify Your Account: the certificate panel in a sheet, mounted once in the app's root and opened by [VerifyBus]. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VerifyHost() {
    val open by VerifyBus.open.collectAsState()
    if (!open) return
    ModalBottomSheet(onDismissRequest = { VerifyBus.dismiss() }, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = Lex.colors.card) {
        Column(Modifier.padding(start = 20.dp, end = 20.dp, bottom = 28.dp)) {
            CertificatePanel(onSent = { VerifyBus.dismiss() }, skip = { VerifyBus.dismiss() }, skipLabel = "Not Now")
            Spacer(Modifier.height(8.dp))
        }
    }
}

/** The word shown where a paid button would be, by stage; null when the stage does not lock paid actions. */
fun lockLabel(state: String?): String? = when (state) {
    STATE_UNVERIFIED -> "Verify To Unlock"
    STATE_IN_REVIEW -> "Verification In Review"
    "pending" -> "Awaiting Approval"
    else -> null
}

/**
 * Our own Verified mark: a scalloped rosette (eight soft lobes) in the brand yellow, a black check, a thin black outline so it reads on
 * yellow and on white. Sits after the advocate's name; a tap says what it is. Shown only for the account's own Verified stage.
 */
@Composable
fun VerifiedMark(modifier: Modifier = Modifier, size: Dp = 16.dp) {
    val context = LocalContext.current
    Canvas(
        modifier.size(size).semantics { contentDescription = "Verified Advocate" }
            .clickable { Toast.makeText(context, "Verified Advocate", Toast.LENGTH_SHORT).show() },
    ) {
        val c = Offset(this.size.width / 2f, this.size.height / 2f)
        val r = this.size.minDimension / 2f * 0.94f
        val rosette = Path()
        val n = 96
        for (i in 0..n) {
            val t = 2.0 * PI * i / n
            val rad = r * (0.89f + 0.11f * cos(8.0 * t).toFloat())
            val p = Offset(c.x + rad * cos(t).toFloat(), c.y + rad * sin(t).toFloat())
            if (i == 0) rosette.moveTo(p.x, p.y) else rosette.lineTo(p.x, p.y)
        }
        rosette.close()
        drawPath(rosette, DeskYellow)
        drawPath(rosette, Color.Black, style = Stroke(width = this.size.minDimension * 0.06f, join = StrokeJoin.Round))
        val u = this.size.minDimension
        val check = Path().apply {
            moveTo(c.x - 0.22f * u, c.y + 0.01f * u); lineTo(c.x - 0.06f * u, c.y + 0.17f * u); lineTo(c.x + 0.24f * u, c.y - 0.15f * u)
        }
        drawPath(check, Color.Black, style = Stroke(width = u * 0.1f, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}
