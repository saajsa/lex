package com.legumlex.client.feature.associate

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Email
import androidx.compose.material.icons.outlined.PhoneAndroid
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.codescanner.GmsBarcodeScannerOptions
import com.google.mlkit.vision.codescanner.GmsBarcodeScanning
import com.legumlex.client.BuildConfig
import com.legumlex.client.data.api.ApiClient
import com.legumlex.client.data.team.Code
import com.legumlex.client.data.team.parseCode
import com.legumlex.client.data.team.teamCall
import com.legumlex.client.data.team.TeamError
import com.legumlex.client.feature.auth.requestGoogleIdToken
import com.legumlex.client.feature.auth.requireActivity
import com.legumlex.client.feature.board.map
import com.legumlex.client.ui.components.DigitBoxes
import com.legumlex.client.ui.components.LexCard
import com.legumlex.client.ui.theme.Lex
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Seconds counted down from [start]; null stays null. Restarts when [key] changes. */
@Composable
fun rememberCountdown(start: Int?, key: Any?): Int? {
    var left by remember(key) { mutableStateOf(start) }
    LaunchedEffect(key) { while ((left ?: 0) > 0) { delay(1000); left = (left ?: 1) - 1 } }
    return left
}

private enum class Way { Choose, Mobile, Email, Code }

/** Mock 18, and the code: a junior or clerk signs in by mobile, Google or email. [signedIn] once the token is kept. */
@Composable
fun AssocSignIn(signedIn: () -> Unit, openJoin: (String) -> Unit, back: () -> Unit) {
    val context = LocalContext.current
    val api = remember { ApiClient.team(context) }
    val run = rememberRunner()
    val scope = rememberCoroutineScope()
    var way by rememberSaveable { mutableStateOf(Way.Choose) }
    var byMobile by rememberSaveable { mutableStateOf(true) }
    var value by rememberSaveable { mutableStateOf("") }
    var typed by rememberSaveable { mutableStateOf("") }
    var state by rememberSaveable { mutableStateOf<String?>(null) }
    var code by remember { mutableStateOf<Code?>(null) }
    var sentCount by remember { mutableStateOf(0) }
    var said by remember { mutableStateOf("") }
    var pasting by rememberSaveable { mutableStateOf(false) }
    var googleClient by remember { mutableStateOf("") }
    LaunchedEffect(Unit) { teamCall { api.config() }.onSuccess { googleClient = it["google_client_id"] as? String ?: "" } }

    /** Keeps the newest `state`, also that of a refusal. */
    suspend fun step(call: suspend () -> Map<String, Any?>): Map<String, Any?> {
        val r = teamCall(call)
        (r.exceptionOrNull() as? TeamError)?.state?.let { state = it }
        val d = r.orSay()
        (d["state"] as? String)?.let { state = it }
        return d
    }
    fun send() = run.run {
        val d = step { if (byMobile) api.signInMobile(value.trim(), state) else api.signInEmail(value.trim(), state) }
        code = parseCode(d["code"]); sentCount++
        said = d["message"] as? String ?: ""
        typed = ""; way = Way.Code
    }
    suspend fun enter(d: Map<String, Any?>) { AssocSession.keep(context, d); signedIn() }
    fun google() {
        scope.launch {
            requestGoogleIdToken(context, context.requireActivity(), googleClient.ifBlank { BuildConfig.GOOGLE_WEB_CLIENT_ID },
                onToken = { t -> run.run { enter(step { api.signInGoogle(t) }) } },
                onError = { Toast.makeText(context, it, Toast.LENGTH_LONG).show() }, onCancel = {})
        }
    }
    val goBack = { if (way == Way.Choose) back() else way = if (way == Way.Code) { if (byMobile) Way.Mobile else Way.Email } else Way.Choose }
    BackHandler(onBack = goBack)

    Page {
        Title("Sign In")
        when (way) {
            Way.Choose -> {
                Says("For juniors and clerks of a counsel. There is no password.")
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Tile(Icons.Outlined.PhoneAndroid, "Mobile", Modifier.weight(1f)) { byMobile = true; value = ""; way = Way.Mobile }
                    Tile(null, "Google", Modifier.weight(1f)) { google() }
                    Tile(Icons.Outlined.Email, "Email", Modifier.weight(1f)) { byMobile = false; value = ""; way = Way.Email }
                }
                Note("New Here?", "Ask the counsel you work with for the join link, and open it on this phone.")
                if (pasting) {
                    AssocField("Join Link", value, { value = it }, placeholder = "Paste the link here")
                    AssocPrimary("Continue", { joinKey(value)?.let(openJoin) ?: Toast.makeText(context, "That is not a join link.", Toast.LENGTH_LONG).show() }, enabled = value.isNotBlank())
                }
                AssocSecondary("Open Join Link", { value = ""; pasting = !pasting })
                AssocSecondary("Scan Join Link", {
                    GmsBarcodeScanning.getClient(context, GmsBarcodeScannerOptions.Builder().setBarcodeFormats(Barcode.FORMAT_QR_CODE).build()).startScan()
                        .addOnSuccessListener { c -> joinKey(c.rawValue)?.let(openJoin) ?: Toast.makeText(context, "That is not a join link.", Toast.LENGTH_LONG).show() }
                })
                AssocSecondary("Back", back)
            }
            Way.Mobile, Way.Email -> {
                if (way == Way.Mobile) AssocField("Mobile", value, { value = it }, keyboardType = KeyboardType.Phone, prefix = "+91")
                else AssocField("Email", value, { value = it }, keyboardType = KeyboardType.Email)
                Refusal(run.error)
                AssocPrimary("Send Me A Code", { send() }, enabled = !run.busy && value.isNotBlank())
                AssocSecondary("Back", goBack)
            }
            Way.Code -> CodeEntry(said, code, sentCount, typed, { typed = it }, run,
                onVerify = { run.run { enter(step { api.signInVerify(state, typed) }) } },
                onSms = { run.run { val d = step { api.signInSms(state) }; code = parseCode(d["code"]); sentCount++; said = d["message"] as? String ?: said } },
                onNew = { send() }, onBack = goBack)
        }
    }
}

/** The code's boxes, the SMS after its wait, a new code, and the server's sentences. */
@Composable
fun CodeEntry(said: String, code: Code?, sent: Int, typed: String, onTyped: (String) -> Unit, run: Runner, onVerify: () -> Unit, onSms: () -> Unit, onNew: () -> Unit, onBack: () -> Unit, later: (() -> Unit)? = null) {
    val wait = rememberCountdown(code?.smsIn, sent)
    Says(said)
    DigitBoxes(typed, 6, onTyped, enabled = !run.busy)
    Refusal(run.error)
    AssocPrimary("Continue", onVerify, enabled = !run.busy && typed.length == 6)
    if (wait != null) AssocSecondary(if (wait > 0) "Send It By SMS, In $wait Seconds" else "Send It By SMS", onSms, enabled = !run.busy && wait == 0)
    AssocSecondary("Send A New Code", onNew, enabled = !run.busy)
    later?.let { AssocSecondary("Later", it, enabled = !run.busy) }
    AssocSecondary("Back", onBack)
}

@Composable
private fun Tile(icon: ImageVector?, label: String, modifier: Modifier, onClick: () -> Unit) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        LexCard(onClick = onClick) {
            Box(Modifier.fillMaxWidth().height(64.dp), contentAlignment = Alignment.Center) {
                if (icon != null) Icon(icon, label, tint = Lex.colors.foreground) else Text("G", style = MaterialTheme.typography.titleLarge, color = Lex.colors.foreground)
            }
        }
        Text(label, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, color = Lex.colors.foreground)
    }
}
