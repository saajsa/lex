package com.legumlex.client.feature.counsel

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.ui.Alignment
import com.legumlex.client.feature.board.InfoTip
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateMap
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.legumlex.client.data.api.ApiClient
import com.legumlex.client.data.auth.AuthRepository
import com.legumlex.client.data.auth.TokenStore
import com.legumlex.client.feature.lead.DocCard
import com.legumlex.client.feature.lead.Field
import com.legumlex.client.feature.lead.Locked
import com.legumlex.client.feature.lead.MobileStep
import com.legumlex.client.feature.lead.OnbPhone
import com.legumlex.client.feature.lead.s
import com.legumlex.client.feature.scanner.rememberDocumentScannerLauncher
import com.legumlex.client.ui.components.WizardDropdown
import com.legumlex.client.ui.components.WizardFrame
import com.legumlex.client.ui.components.WizardHeading
import com.legumlex.client.ui.components.WizardRows
import com.legumlex.client.ui.components.WizardTick
import com.legumlex.client.ui.theme.Lex
import kotlinx.coroutines.launch

/** REQ-116: the account opens without a certificate; Certificate comes last and can wait (Add Later). */
internal val Steps = listOf("Details", "Mobile", "Confirm", "Certificate")
internal const val STEP_DETAILS = 0
internal const val STEP_MOBILE = 1
internal const val STEP_CONFIRM = 2
internal const val STEP_CERTIFICATE = 3

/** What was typed, kept across a rotation as key, value, key, value. */
private val FieldsSaver = listSaver<SnapshotStateMap<String, String>, String>(
    save = { m -> m.flatMap { listOf(it.key, it.value) } },
    restore = { l -> mutableStateMapOf<String, String>().apply { l.chunked(2).forEach { (k, v) -> put(k, v) } } },
)

/**
 * Counsel registration, the form (REQ-010, REQ-116): Details, Mobile, Confirm, then an optional Certificate, over lead/counsel*. The
 * workspace opens on Confirm; the certificate is added after, or later from the banner. The server's words are shown as they come. Close puts the Google sign-in
 * away; the draft is kept on the server.
 */
@Composable
fun CounselWizardScreen(onClose: () -> Unit, onOpened: () -> Unit, onSignIn: () -> Unit = onClose, onClientFirst: () -> Unit = onClose) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val repo = remember { CounselRepository(context) }
    val auth = remember { AuthRepository(ApiClient.get(context), TokenStore(context.applicationContext), context.cacheDir) }

    var step by rememberSaveable { mutableIntStateOf(0) }
    var standing by remember { mutableStateOf<CounselStanding?>(null) }
    var review by remember { mutableStateOf<CounselReview?>(null) }
    var busy by remember { mutableStateOf("") }
    var error by remember { mutableStateOf("") }
    val f = rememberSaveable(saver = FieldsSaver) { mutableStateMapOf<String, String>() }
    var terms by rememberSaveable { mutableStateOf(false) }
    var phone by androidx.compose.runtime.saveable.rememberSaveable(stateSaver = com.legumlex.client.feature.lead.OnbPhoneSaver) { mutableStateOf(OnbPhone()) }
    // REQ-116: true once Confirm has opened the workspace; the Certificate step is then the only one left.
    var opened by rememberSaveable { mutableStateOf(false) }
    // REQ-085: a refusal that has a way on (sign in to the account that exists, or open the client account first).
    var way by remember { mutableStateOf(RefusalWay.None) }

    fun fill(r: CounselReview) {
        review = r
        if (f.isEmpty()) { f["full_name"] = r.fullName; f["state_bar_council"] = r.stateBar; f["state"] = r.state; f["district"] = r.district; f["pan_number"] = r.pan; enrolFill(f, r.enrolment, r.stateBar) }
    }
    LaunchedEffect(Unit) {
        repo.triage().onSuccess { t ->
            standing = t.standing
            t.standing.verified?.let { phone = phone.copy(verified = it) }
            if (!opened) repo.review().onSuccess { fill(it) }.onFailure { error = it.message.orEmpty() }
        }.onFailure { error = it.message.orEmpty() }
    }
    // After a rotation the typed fields are kept; the readings are asked for again.
    LaunchedEffect(step, standing != null) { if (!opened && step in STEP_DETAILS..STEP_CONFIRM && review == null && standing != null) repo.review().onSuccess { fill(it) } }

    val flow = remember { EnrolFlow() }
    fun saveReview() = scope.launch {
        busy = "save"; error = ""
        repo.saveReview(mapOf("full_name" to f["full_name"].orEmpty(), "state" to f["state"].orEmpty()) +
            enrolFields(f, review?.numberLocked == true, flow.choice) + panField(f) + districtFor(review, f["state"].orEmpty(), f["district"].orEmpty()).takeIf { it.isNotBlank() }?.let { mapOf("district" to it) }.orEmpty()).onSuccess { standing = it; step = STEP_MOBILE }.onFailure { error = it.message.orEmpty(); if ((it as? CounselRefused)?.field == "enrollment_number") flow.sub = SUB_NUMBER }
        busy = ""
    }

    val mobile = f["phonenumber"].orEmpty().filter { it.isDigit() }.takeLast(10)
    fun digits() = "91$mobile"
    val confirmed = phone.verified != null && phone.verified!!.filter { it.isDigit() } == digits()

    fun problem(): String = when (step) {
        STEP_DETAILS -> when {
            flow.sub != SUB_PLACE -> ""   // the number step and the match are checked by advance()
            f["full_name"].isNullOrBlank() -> "Your full name is needed."
            enrolKeyOf(f).isEmpty() -> "Your Bar Council enrolment number is needed."
            f["state"].isNullOrBlank() -> "Choose the state you practise in."
            else -> panProblem(f["pan_number"].orEmpty())
        }
        STEP_MOBILE -> if (confirmed) "" else "Please confirm your mobile number with the code the firm sends to it."
        STEP_CONFIRM -> if (!terms) "Tick to confirm before opening your Counsel workspace." else ""
        else -> ""
    }

    fun submit() = scope.launch {
        busy = "submit"; error = ""; way = RefusalWay.None
        repo.submit(mobile).onSuccess { o ->
            // The workspace is open: the lead's sign-in gives way to the account's.
            auth.switchedTo(o.token, o.clientId, o.contactId)
            opened = true; step = STEP_CERTIFICATE
        }.onFailure { e ->
            error = e.message.orEmpty()
            way = refusalWay(e)
            val field = (e as? CounselRefused)?.field.orEmpty()
            when {
                field == "phonenumber" || field == "phone_verify" || field == "phone_taken" -> { if (field == "phone_verify") phone = phone.copy(verified = null); step = STEP_MOBILE }
                field == "enrollment_number" || field == "bar_number" || field == "bar_number_taken" || field == "full_name" || field == "state" || field == "district" || field == "pan_number" || field == "pan_taken" -> step = STEP_DETAILS
            }
        }
        busy = ""
    }

    fun next() {
        val p = problem()
        when {
            p.isNotEmpty() -> error = p
            step == STEP_DETAILS -> flow.advance(scope, f, review?.numberLocked == true, review?.nameLocked == true, repo::roll, { error = it }, { saveReview() })
            step == STEP_CONFIRM -> submit()
            else -> { error = ""; step += 1 }
        }
    }

    fun close() { if (opened) onOpened() else scope.launch { if (!CounselFlow.keepSession) auth.forget(); onClose() } }
    WizardFrame(
        title = "Register As Counsel", steps = Steps, step = step,
        ready = busy.isEmpty() && !flow.looking && (step != STEP_MOBILE || confirmed), saving = busy == "submit" || busy == "save" || busy == "review" || flow.looking,
        saveLabel = "Open Counsel Workspace", savingLabel = if (busy == "submit") "Opening…" else if (flow.looking) "Looking Up…" else "Checking…",
        error = error,
        // Once opened the account is the person's own: closing goes into it, and the earlier steps are done.
        onClose = { close() },
        onBackFirst = { if (flow.back()) error = "" else close() },
        onStep = { i -> if (busy.isEmpty() && !opened) { error = ""; step = i } },
        nextLabel = if (step == STEP_CONFIRM) "Open Counsel Workspace" else if (step == STEP_DETAILS && flow.sub == SUB_MATCH) "Yes, This Is Me" else "Next",
        onNext = { next() },
        onSave = { next() },
        showActions = step != STEP_CERTIFICATE,
    ) {
        when (step) {
            STEP_DETAILS -> {
                val r = review
                val sub = if (flow.sub == SUB_MATCH && flow.roll?.match == null) SUB_PLACE else flow.sub
                when (sub) {
                    SUB_NUMBER -> {
                        SubHeading(SUB_NUMBER)
                        if (r?.numberLocked == true) Locked("Enrolment Number", f["enrollment_number"].orEmpty(), "")
                        else EnrolBlocksForm(f) { flow.reset(f, r?.nameLocked == true) }
                    }
                    SUB_MATCH -> RollMatchCard(flow.roll!!.match!!) { flow.notMe(f, r?.nameLocked == true) }
                    else -> {
                        SubHeading(SUB_PLACE)
                        RollNote(flow)
                        if (r?.nameLocked == true) Locked("Full Name", f["full_name"].orEmpty(), "") else Field(f, "full_name", "Full Name", "")
                        WizardDropdown("State You Practise In", (r?.states.orEmpty()).map { it to it }, f["state"].orEmpty(), placeholder = "Choose your state") { f["state"] = it }
                        r?.districts?.get(f["state"].orEmpty())?.takeIf { it.isNotEmpty() }?.let { ds ->
                            WizardDropdown("Where You Practise", ds.map { it to it }, districtFor(r, f["state"].orEmpty(), f["district"].orEmpty()), placeholder = "Choose A District") { f["district"] = it }
                        }
                        // REQ-116 A4: optional now; Verified needs it with the certificate.
                        if (r?.panLocked == true) Locked("PAN", f["pan_number"].orEmpty(), "") else Field(f, "pan_number", "PAN (Optional)", "", upper = true, placeholder = "ABCDE1234F")
                    }
                }
            }
            STEP_MOBILE -> {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.SpaceBetween) {
                    Box(Modifier.weight(1f)) { WizardHeading("Confirm Your Mobile", "") }
                    InfoTip("A code is sent to this number. You can sign in with it afterwards.", label = "About Confirm Your Mobile")
                }
                Spacer(Modifier.height(12.dp))
                MobileStep(f, phone, nri = false, codes = standing?.codes == true, confirmed = confirmed,
                    onNumber = { phone = phone.copy(sent = false, error = "") },
                    send = { resend ->
                        phone = phone.copy(busy = true, error = "")
                        scope.launch {
                            repo.phone("request", mapOf("number" to mobile)).onSuccess { d ->
                                if (d["ok"] == true) phone = phone.copy(sent = true, to = d["to"].s(), resendIn = (d["resend_in"] as? Number)?.toInt() ?: 60,
                                    smsIn = (d["sms_in"] as? Number)?.toInt() ?: 30, busy = false, error = if (resend) "A new code is on its way." else "")
                                else phone = phone.copy(busy = false, error = d["error"].s())
                            }.onFailure { phone = phone.copy(busy = false, error = it.message.orEmpty()) }
                        }
                    },
                    sms = { scope.launch { repo.phone("sms").onSuccess { phone = phone.copy(smsIn = Int.MAX_VALUE, error = "The code is on its way by text message.") }.onFailure { phone = phone.copy(error = it.message.orEmpty()) } } },
                    verify = { code ->
                        phone = phone.copy(busy = true, error = "")
                        scope.launch {
                            repo.phone("verify", mapOf("code" to code)).onSuccess { d ->
                                phone = phone.copy(busy = false, sent = false, verified = (d["number"] as? String) ?: ("+" + digits()))
                            }.onFailure { phone = phone.copy(busy = false, error = it.message.orEmpty()) }
                        }
                    },
                    change = { phone = phone.copy(sent = false, verified = null, error = "") },
                    tick = { phone = phone.copy(resendIn = (phone.resendIn - 1).coerceAtLeast(0), smsIn = if (phone.smsIn == Int.MAX_VALUE) phone.smsIn else (phone.smsIn - 1).coerceAtLeast(0)) },
                )
            }
            STEP_CONFIRM -> {
                WizardHeading("Check and open", "Your Counsel workspace opens as soon as you send this. Your diary and the free features are ready at once. Paid actions open once you verify your account with your certificate and PAN.")
                WizardRows(listOfNotNull(
                    "Name" to f["full_name"].orEmpty(), "Enrolment Number" to enrolKeyOf(f),
                    enrolCouncilOf(f).takeIf { it.isNotBlank() }?.let { "State Bar Council" to it },
                    "State" to f["state"].orEmpty(),
                    districtFor(review, f["state"].orEmpty(), f["district"].orEmpty()).takeIf { it.isNotBlank() }?.let { "Where You Practise" to it }, "Mobile" to (phone.verified ?: "+" + digits()),
                    f["pan_number"].orEmpty().takeIf { it.isNotBlank() }?.let { "PAN" to it.uppercase() },
                ))
                Spacer(Modifier.height(14.dp))
                WizardTick(terms, "I confirm these details are correct and mine. I understand the firm verifies my enrolment from my certificate.") { terms = it }
            }
            else -> {
                WizardHeading("Your Counsel workspace is open", "Add your Bar Council certificate and PAN to verify your account, show the Verified mark and open paid actions. You can also do it later from your Counsel home.")
                CertificatePanel(onSent = onOpened, skip = onOpened)
            }
        }
        // The server's words are the error above; this is the way on that they point to.
        when (way) {
            RefusalWay.SignIn -> androidx.compose.material3.OutlinedButton({ scope.launch { auth.forget(); onSignIn() } }, enabled = busy.isEmpty(),
                shape = androidx.compose.foundation.shape.RoundedCornerShape(8.dp)) { Text("Sign In To Your Account", color = Lex.colors.foreground) }
            RefusalWay.ClientFirst -> androidx.compose.material3.OutlinedButton(onClientFirst, enabled = busy.isEmpty(),
                shape = androidx.compose.foundation.shape.RoundedCornerShape(8.dp)) { Text("Open Your Client Account", color = Lex.colors.foreground) }
            RefusalWay.None -> Unit
        }
    }
}
