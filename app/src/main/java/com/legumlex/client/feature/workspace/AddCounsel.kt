package com.legumlex.client.feature.workspace

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import com.legumlex.client.feature.counsel.CounselReview
import com.legumlex.client.feature.counsel.districtFor
import com.legumlex.client.feature.counsel.CertificatePanel
import com.legumlex.client.feature.counsel.EnrolBlocksForm
import com.legumlex.client.feature.counsel.EnrolFlow
import com.legumlex.client.feature.counsel.RollMatchCard
import com.legumlex.client.feature.counsel.RollNote
import com.legumlex.client.feature.counsel.SUB_MATCH
import com.legumlex.client.feature.counsel.SUB_NUMBER
import com.legumlex.client.feature.counsel.SUB_PLACE
import com.legumlex.client.feature.counsel.SubHeading
import com.legumlex.client.feature.counsel.advance
import com.legumlex.client.feature.counsel.enrolCouncilOf
import com.legumlex.client.feature.counsel.enrolFields
import com.legumlex.client.feature.counsel.enrolFill
import com.legumlex.client.feature.counsel.enrolKeyOf
import com.legumlex.client.feature.lead.Field
import com.legumlex.client.feature.lead.Locked
import com.legumlex.client.ui.components.WizardDropdown
import com.legumlex.client.ui.components.WizardFrame
import com.legumlex.client.ui.components.WizardHeading
import com.legumlex.client.ui.components.WizardRows
import com.legumlex.client.ui.components.WizardTick
import com.legumlex.client.ui.theme.Lex
import kotlinx.coroutines.launch

/** REQ-116: the workspace opens without a certificate; Certificate comes last and can wait (Add Later). */
private val Steps = listOf("Details", "Confirm", "Certificate")
private const val DETAILS = 0
private const val CONFIRM = 1
private const val CERTIFICATE = 2

private val FieldsSaver = listSaver<SnapshotStateMap<String, String>, String>(
    save = { m -> m.flatMap { listOf(it.key, it.value) } },
    restore = { l -> mutableStateMapOf<String, String>().apply { l.chunked(2).forEach { (k, v) -> put(k, v) } } },
)

/**
 * Add Counsel Workspace (REQ-010, canvas 10b; REQ-116), from Profile: the details and the confirmation, over the workspace
 * endpoints, then an optional certificate. The mobile and PAN (if any) are already on the account. The workspace opens as soon as
 * it is sent; the certificate verifies it, now or later. The server's words are shown as they come.
 */
@Composable
fun AddCounselScreen(onClose: () -> Unit, onAdded: (String) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val repo = remember { WorkspaceRepository(context) }

    var step by rememberSaveable { mutableIntStateOf(DETAILS) }
    var review by remember { mutableStateOf<CounselReview?>(null) }
    var busy by remember { mutableStateOf("") }
    var error by remember { mutableStateOf("") }
    var starting by remember { mutableStateOf(true) }
    val f = rememberSaveable(saver = FieldsSaver) { mutableStateMapOf<String, String>() }
    var terms by rememberSaveable { mutableStateOf(false) }
    // Set once Confirm has opened the workspace: the server's words, handed on when the certificate step is left.
    var added by rememberSaveable { mutableStateOf<String?>(null) }
    // A non-primary contact (and any other not_eligible): the server's words, and no Try Again that cannot succeed.
    var refused by remember { mutableStateOf(false) }

    fun fill(r: CounselReview) {
        review = r
        if (f.isEmpty()) { f["full_name"] = r.fullName; f["state_bar_council"] = r.stateBar; f["state"] = r.state; f["district"] = r.district; enrolFill(f, r.enrolment, r.stateBar) }
    }

    LaunchedEffect(Unit) {
        // A draft already held is picked up; otherwise one is started. Either way the details are read for the form.
        if (added == null) {
            val asked = repo.state()
            val held = asked.getOrNull()?.draft
            val ok = when {
                held != null -> true
                asked.isFailure -> { error = asked.exceptionOrNull()?.message.orEmpty(); false }
                else -> repo.begin().fold({ true }, { error = it.message.orEmpty(); refused = (it as? com.legumlex.client.feature.counsel.CounselRefused)?.code == "not_eligible"; false })
            }
            if (ok) repo.review().onSuccess { fill(it) }.onFailure { error = it.message.orEmpty() }
        }
        starting = false
    }

    val flow = remember { EnrolFlow() }
    fun problem(): String = when (step) {
        DETAILS -> when {
            flow.sub != SUB_PLACE -> ""   // the number step and the match are checked by advance()
            enrolKeyOf(f).isEmpty() -> "Your Bar Council enrolment number is needed."
            f["state"].isNullOrBlank() -> "Choose the state you practise in."
            else -> com.legumlex.client.feature.counsel.panProblem(f["pan_number"].orEmpty())
        }
        CONFIRM -> if (!terms) "Tick to confirm before opening your Counsel workspace." else ""
        else -> ""
    }

    fun go() {
        val p = problem()
        if (p.isNotEmpty()) { error = p; return }
        error = ""
        if (step == DETAILS && flow.sub != SUB_PLACE) {
            flow.advance(scope, f, review?.numberLocked == true, true, repo::roll, { error = it }, {})
            return
        }
        scope.launch {
            when (step) {
                DETAILS -> {
                    busy = "save"
                    repo.saveReview(mapOf("full_name" to f["full_name"].orEmpty(), "state" to f["state"].orEmpty()) + enrolFields(f, review?.numberLocked == true, flow.choice) + com.legumlex.client.feature.counsel.panField(f) +
                        (districtFor(review, f["state"].orEmpty(), f["district"].orEmpty()).takeIf { it.isNotBlank() }?.let { mapOf("district" to it) } ?: emptyMap())).onSuccess { step = CONFIRM }.onFailure { error = it.message.orEmpty(); if ((it as? com.legumlex.client.feature.counsel.CounselRefused)?.field == "enrollment_number") flow.sub = SUB_NUMBER }
                    busy = ""
                }
                else -> {
                    busy = "submit"
                    repo.submit().onSuccess { (_, msg) -> added = msg.ifBlank { "Your Counsel workspace is open." }; step = CERTIFICATE }
                        .onFailure { e ->
                            error = e.message.orEmpty()
                            if ((e as? com.legumlex.client.feature.counsel.CounselRefused)?.field.orEmpty().let { it == "enrollment_number" || it == "state" || it == "full_name" || it == "district" || it == "pan_number" }) step = DETAILS
                        }
                    busy = ""
                }
            }
        }
    }

    WizardFrame(
        title = "Add Counsel Workspace", steps = Steps, step = step,
        ready = busy.isEmpty() && !starting && !flow.looking, saving = busy == "submit" || busy == "save" || flow.looking,
        saveLabel = "Open Counsel Workspace", savingLabel = if (busy == "submit") "Opening…" else if (flow.looking) "Looking Up…" else "Checking…",
        error = error,
        // REQ-112 A7: closing keeps the draft on the server (begin() picks it up again); once open, closing goes on into the account.
        onClose = { added?.let(onAdded) ?: onClose() },
        onBackFirst = { if (flow.back()) error = "" else onClose() },
        onStep = { i -> if (busy.isEmpty() && added == null && i <= step) { error = ""; step = i } },
        nextLabel = if (step == CONFIRM) "Open Counsel Workspace" else if (step == DETAILS && flow.sub == SUB_MATCH) "Yes, This Is Me" else "Next",
        onNext = { go() },
        onSave = { go() },
        showActions = step != CERTIFICATE,
    ) {
        when (step) {
            DETAILS -> if (starting) com.legumlex.client.ui.components.WizardPlaceholder() else com.legumlex.client.ui.components.WizardReveal {
                val r = review
                val sub = if (flow.sub == SUB_MATCH && flow.roll?.match == null) SUB_PLACE else flow.sub
                when (sub) {
                    SUB_NUMBER -> {
                        SubHeading(SUB_NUMBER)
                        if (r?.numberLocked == true) Locked("Enrolment Number", f["enrollment_number"].orEmpty(), "")
                        else EnrolBlocksForm(f) { flow.reset(f, true) }
                    }
                    SUB_MATCH -> RollMatchCard(flow.roll!!.match!!) { flow.notMe(f, true) }
                    else -> {
                        SubHeading(SUB_PLACE)
                        RollNote(flow)
                        Locked("Name", f["full_name"].orEmpty(), "")
                        WizardDropdown("State You Practise In", (r?.states.orEmpty()).map { it to it }, f["state"].orEmpty(), placeholder = "Choose your state") { f["state"] = it }
                        r?.districts?.get(f["state"].orEmpty())?.takeIf { it.isNotEmpty() }?.let { ds ->
                            WizardDropdown("Where You Practise", ds.map { it to it }, districtFor(r, f["state"].orEmpty(), f["district"].orEmpty()), placeholder = "Choose A District") { f["district"] = it }
                        }
                        // REQ-116 A4: asked only when no PAN is on the account; optional now, Verified needs it.
                        if (r?.panAsked == true) com.legumlex.client.feature.lead.Field(f, "pan_number", "PAN (Optional)", "", upper = true, placeholder = "ABCDE1234F")
                    }
                }
            }
            CONFIRM -> {
                WizardHeading("Check and open", "Your Counsel workspace opens as soon as you send this. Paid actions open once you verify your account with your certificate and PAN. Your matters with the firm stay exactly as they are.")
                WizardRows(listOfNotNull(
                    "Name" to f["full_name"].orEmpty(),
                    "Enrolment Number" to enrolKeyOf(f),
                    enrolCouncilOf(f).takeIf { it.isNotBlank() }?.let { "State Bar Council" to it },
                    "State" to f["state"].orEmpty(),
                    districtFor(review, f["state"].orEmpty(), f["district"].orEmpty()).takeIf { it.isNotBlank() }?.let { "Where You Practise" to it },
                    f["pan_number"].orEmpty().takeIf { it.isNotBlank() }?.let { "PAN" to it.uppercase() },
                ))
                Spacer(Modifier.height(14.dp))
                WizardTick(terms, "I confirm these details are correct and mine. I understand the firm verifies my enrolment from my certificate.") { terms = it }
            }
            else -> {
                WizardHeading("Your Counsel workspace is open", "Add your Bar Council certificate and PAN to verify your account, show the Verified mark and open paid actions. You can also do it later from your Counsel home.")
                CertificatePanel(onSent = { onAdded(added.orEmpty()) }, skip = { onAdded(added.orEmpty()) })
            }
        }
    }
}
