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
        if (f.isEmpty()) { f["full_name"] = r.fullName; f["enrollment_number"] = r.enrolment; f["state_bar_council"] = r.stateBar; f["state"] = r.state; f["district"] = r.district }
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

    fun problem(): String = when (step) {
        DETAILS -> when {
            f["enrollment_number"].isNullOrBlank() -> "Your Bar Council enrolment number is needed."
            f["state"].isNullOrBlank() -> "Choose the state you practise in."
            else -> ""
        }
        CONFIRM -> if (!terms) "Tick to confirm before opening your Counsel workspace." else ""
        else -> ""
    }

    fun go() {
        val p = problem()
        if (p.isNotEmpty()) { error = p; return }
        error = ""
        scope.launch {
            when (step) {
                DETAILS -> {
                    busy = "save"
                    repo.saveReview(mapOf(
                        "full_name" to f["full_name"].orEmpty(), "enrollment_number" to f["enrollment_number"].orEmpty(),
                        "state_bar_council" to f["state_bar_council"].orEmpty(), "state" to f["state"].orEmpty(),
                    ) + (districtFor(review, f["state"].orEmpty(), f["district"].orEmpty()).takeIf { it.isNotBlank() }?.let { mapOf("district" to it) } ?: emptyMap())).onSuccess { step = CONFIRM }.onFailure { error = it.message.orEmpty() }
                    busy = ""
                }
                else -> {
                    busy = "submit"
                    repo.submit().onSuccess { (_, msg) -> added = msg.ifBlank { "Your Counsel workspace is open." }; step = CERTIFICATE }
                        .onFailure { e ->
                            error = e.message.orEmpty()
                            if ((e as? com.legumlex.client.feature.counsel.CounselRefused)?.field.orEmpty().let { it == "enrollment_number" || it == "state" || it == "full_name" || it == "district" }) step = DETAILS
                        }
                    busy = ""
                }
            }
        }
    }

    WizardFrame(
        title = "Add Counsel Workspace", steps = Steps, step = step,
        ready = busy.isEmpty() && !starting, saving = busy == "submit" || busy == "save",
        saveLabel = "Open Counsel Workspace", savingLabel = if (busy == "submit") "Opening…" else "Checking…",
        error = error,
        // REQ-112 A7: closing keeps the draft on the server (begin() picks it up again); once open, closing goes on into the account.
        onClose = { added?.let(onAdded) ?: onClose() },
        onStep = { i -> if (busy.isEmpty() && added == null && i <= step) { error = ""; step = i } },
        nextLabel = if (step == CONFIRM) "Open Counsel Workspace" else "Next",
        onNext = { go() },
        onSave = { go() },
        showActions = step != CERTIFICATE,
    ) {
        when (step) {
            DETAILS -> if (starting) com.legumlex.client.ui.components.WizardPlaceholder() else com.legumlex.client.ui.components.WizardReveal {
                val r = review
                WizardHeading("Your details", "As they appear on your Bar Council enrolment. The firm checks them when you add your certificate.")
                Spacer(Modifier.height(12.dp))
                Locked("Name", f["full_name"].orEmpty(), "As on your account.")
                if (r?.numberLocked == true) Locked("Enrolment Number", f["enrollment_number"].orEmpty(), "Read from your certificate.")
                else Field(f, "enrollment_number", "Enrolment Number", "Written like P&H/123/2015: state, number, year.", upper = true)
                Field(f, "state_bar_council", "State Bar Council", "The council that enrolled you.")
                WizardDropdown("State You Practise In", (r?.states.orEmpty()).map { it to it }, f["state"].orEmpty(), placeholder = "Choose your state") { f["state"] = it }
                // REQ-112 A9: Where You Practise, as the web asks it; shown once the server offers districts for the state.
                r?.districts?.get(f["state"].orEmpty())?.takeIf { it.isNotEmpty() }?.let { ds ->
                    WizardDropdown("Where You Practise", ds.map { it to it }, districtFor(r, f["state"].orEmpty(), f["district"].orEmpty()), placeholder = "Choose A District") { f["district"] = it }
                }
            }
            CONFIRM -> {
                WizardHeading("Check and open", "Your Counsel workspace opens as soon as you send this. Paid actions open once you verify your account with your certificate. Your matters with the firm stay exactly as they are.")
                WizardRows(listOfNotNull(
                    "Name" to f["full_name"].orEmpty(),
                    "Enrolment Number" to f["enrollment_number"].orEmpty(),
                    f["state_bar_council"].orEmpty().takeIf { it.isNotBlank() }?.let { "State Bar Council" to it },
                    "State" to f["state"].orEmpty(),
                    districtFor(review, f["state"].orEmpty(), f["district"].orEmpty()).takeIf { it.isNotBlank() }?.let { "Where You Practise" to it },
                ))
                Spacer(Modifier.height(14.dp))
                WizardTick(terms, "I confirm these details are correct and mine. I understand the firm verifies my enrolment from my certificate.") { terms = it }
            }
            else -> {
                WizardHeading("Your Counsel workspace is open", "Add your Bar Council certificate to verify your account, show the Verified mark and open paid actions. You can also do it later from your Counsel home.")
                CertificatePanel(onSent = { onAdded(added.orEmpty()) }, skip = { onAdded(added.orEmpty()) })
            }
        }
    }
}
