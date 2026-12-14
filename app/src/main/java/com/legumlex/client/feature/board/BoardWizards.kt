package com.legumlex.client.feature.board

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.legumlex.client.data.api.uriToFilePart
import com.legumlex.client.ui.components.LegumSecondaryButton
import com.legumlex.client.ui.components.WizardChoice
import com.legumlex.client.ui.components.WizardDialog
import com.legumlex.client.ui.components.WizardDropdown
import com.legumlex.client.ui.components.WizardFrame
import com.legumlex.client.ui.components.WizardHeading
import com.legumlex.client.ui.components.WizardLabel
import com.legumlex.client.ui.components.WizardRows
import com.legumlex.client.ui.components.WizardTextArea
import com.legumlex.client.ui.components.WizardTextField
import com.legumlex.client.ui.components.WizardTick
import com.legumlex.client.ui.theme.BorderStrong
import com.legumlex.client.ui.theme.Lex
import com.legumlex.client.ui.theme.PrimaryText
import com.legumlex.client.ui.theme.SecondaryText
import com.legumlex.client.ui.theme.Surface1
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import kotlinx.coroutines.launch

// Every board form is a wizard (owner rule), opened over its screen as the
// app's other wizards are (WizardDialog + WizardFrame). Each says what the
// server said when it refuses.

/** A date field: shows the date, opens the calendar; "Clear" empties it when allowed. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DateField(label: String, value: LocalDate?, onChange: (LocalDate?) -> Unit, help: String = "", clearable: Boolean = true) {
    var open by remember { mutableStateOf(false) }
    WizardLabel(label)
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(Surface1).border(1.dp, BorderStrong, RoundedCornerShape(8.dp))
            .clickable { open = true }.padding(horizontal = 16.dp, vertical = 15.dp),
    ) {
        Text(value?.let { BoardDates.long(it) } ?: "Choose A Date", color = if (value != null) PrimaryText else SecondaryText, modifier = Modifier.weight(1f))
        if (clearable && value != null) {
            Text("Clear", color = SecondaryText, modifier = Modifier.clickable { onChange(null) })
        }
    }
    if (help.isNotBlank()) { Spacer(Modifier.height(6.dp)); Text(help, color = SecondaryText, style = MaterialTheme.typography.bodySmall) }
    Spacer(Modifier.height(16.dp))
    if (open) {
        val st = rememberDatePickerState(initialSelectedDateMillis = (value ?: BoardDates.today()).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli())
        DatePickerDialog(
            onDismissRequest = { open = false },
            confirmButton = {
                TextButton(onClick = {
                    st.selectedDateMillis?.let { onChange(Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate()) }
                    open = false
                }) { Text("Choose") }
            },
            dismissButton = { TextButton(onClick = { open = false }) { Text("Cancel") } },
        ) { DatePicker(state = st) }
    }
}

private fun LocalDate?.api(): String = this?.let { BoardDates.api(it) }.orEmpty()

// ---- import -------------------------------------------------------------------

@Composable
fun ImportWizard(onClose: () -> Unit, onDone: (ImportDone) -> Unit) {
    val context = LocalContext.current
    val repo = remember { BoardRepository(context) }
    val scope = rememberCoroutineScope()
    var step by rememberSaveable { mutableStateOf(0) }
    var fileName by rememberSaveable { mutableStateOf("") }
    var uri by remember { mutableStateOf<android.net.Uri?>(null) }
    var preview by remember { mutableStateOf<ImportPreview?>(null) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { u ->
        if (u != null) {
            uri = u
            fileName = context.contentResolver.query(u, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { if (it.moveToFirst()) it.getString(0) else null } ?: "Chosen file"
            error = null
        }
    }

    // REQ-101: the gate the server still refuses with (422 import_needs_purchase) opens the paywall sheet; once bought, the upload runs again.
    fun upload() {
        val u = uri ?: return
        busy = true; error = null
        scope.launch {
            val part = uriToFilePart(context, u)
            if (part == null) error = "That file could not be read. Please choose it again."
            else repo.importPreview(part)
                .onSuccess { preview = it; step = 1 }
                .onFailure {
                    error = if (it.isOffline()) "The file is uploaded to be read, so this needs a connection. Please try again online." else it.boardMessage()
                    PaywallBus.offer(it) { upload() }
                }
            busy = false
        }
    }

    WizardDialog(onDismiss = onClose) {
        WizardFrame(
            title = "Import Cases", steps = listOf("File", "Preview"), step = step,
            ready = if (step == 0) uri != null else (preview?.let { it.new + it.existing > 0 } == true),
            saving = busy, saveLabel = "Import Cases", savingLabel = if (step == 0) "Reading…" else "Importing…",
            nextLabel = "Upload And Preview", error = error, onClose = onClose, onStep = { error = null; step = it },
            onNext = if (step == 0) {
                { upload() }
            } else null,
            onSave = {
                val p = preview
                if (p != null) {
                    busy = true; error = null
                    scope.launch {
                        repo.importConfirm(p.importId).onSuccess(onDone).onFailure { error = it.boardMessage(); PaywallBus.offer(it) }
                        busy = false
                    }
                }
            },
        ) {
            if (step == 0) {
                WizardHeading("Bring Your Cases", "Choose the myCases.txt file saved from the eCourts Services app, or a spreadsheet saved as CSV. Nothing is added until you confirm.")
                LegumSecondaryButton(if (uri == null) "Choose A File" else "Choose Another File", { pick.launch(arrayOf("text/plain", "application/json", "text/csv", "text/comma-separated-values", "application/csv", "application/octet-stream", "text/*")) })
                if (fileName.isNotBlank()) {
                    Spacer(Modifier.height(12.dp))
                    WizardRows(listOf("File" to fileName))
                }
            } else preview?.let { p ->
                WizardHeading("What Was Found", "Check this before the cases are added to your diary.")
                WizardRows(
                    listOf(
                        "Found In The File" to p.found.toString(), "New, Will Be Added" to p.new.toString(), "Already In Your Diary" to p.existing.toString(),
                        "Repeated In The File" to p.duplicates.toString(), "Could Not Be Read" to p.errorCount.toString(),
                    ),
                )
                // What the check right after confirming costs, in the server's own sentence.
                p.cost?.line?.takeIf { it.isNotBlank() }?.let {
                    Spacer(Modifier.height(14.dp))
                    Text(it, color = SecondaryText, style = MaterialTheme.typography.bodySmall)
                }
                if (p.errors.isNotEmpty()) {
                    Spacer(Modifier.height(14.dp)); WizardLabel("Problems")
                    p.errors.take(5).forEach { Text("Row ${it.row}: ${it.message}", color = SecondaryText, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(bottom = 4.dp)) }
                }
                if (p.sample.isNotEmpty()) {
                    Spacer(Modifier.height(14.dp)); WizardLabel("A Few Of Them")
                    p.sample.take(5).forEach {
                        Text(
                            listOf(it.caseNo.ifBlank { it.cnr }, it.court, BoardDates.show(it.nextDate, BoardDates.today())).filter { s -> s.isNotBlank() }.joinToString("  ·  ") + if (it.isNew) "" else "  (already in your diary)",
                            color = PrimaryText, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(bottom = 4.dp),
                        )
                    }
                }
            }
        }
    }
}

// ---- add a case by CNR: find it, see it, add it (as the web does) ------------------

/** The Review step's facts, in the web's order and words; a blank value is left out. */
internal fun cnrFacts(c: CnrPreview, today: LocalDate): List<Pair<String, String>> = listOf(
    "Case Number" to c.caseNo,
    "Court" to (c.court + if (c.bench.isNotBlank()) " · ${c.bench}" else ""),
    "Next Date" to (BoardDates.parse(c.nextDate)?.let { d -> if (d.isBefore(today)) "None yet. Last listed ${BoardDates.long(d)}." else BoardDates.long(d) } ?: "Not given"),
    "Stage" to c.stage,
).filter { it.second.isNotBlank() }

/** The sentence under the found case, in the web's words. */
internal fun cnrAddLine(charged: Int) =
    "Finding this case used ${creditsLabel(charged)}; this is the court's record of it. Adding it to your diary is free."

@Composable
fun CnrWizard(onClose: () -> Unit, onBuy: () -> Unit, onAdded: (BoardCase, Int) -> Unit) {
    val context = LocalContext.current
    val repo = remember { BoardRepository(context) }
    val scope = rememberCoroutineScope()
    var step by rememberSaveable { mutableStateOf(0) }
    var cnr by rememberSaveable { mutableStateOf("") }
    var cost by remember { mutableStateOf<Int?>(null) }
    var checkCost by remember { mutableStateOf<Int?>(null) }
    var lookup by remember { mutableStateOf<CnrLookup?>(null) }
    var saving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var code by remember { mutableStateOf<String?>(null) }
    // A plain note (not an error): what Not This Case did.
    var note by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) { repo.credits().onSuccess { cost = shownCost(it.costAdd); checkCost = shownCost(it.costCheck) } }
    // The review step needs the lookup; without it (the screen came back after the process died) the CNR step is shown.
    val found = lookup
    val at = if (step == 1 && found == null) 0 else step
    // REQ-101: a 402 opens the paywall sheet; once credits are bought the lookup runs again.
    fun find() {
        saving = true; error = null; code = null; note = null
        scope.launch {
            repo.cnrLookup(cnr.trim())
                .onSuccess { lookup = it; BoardHub.applyBalance(it.balance); step = 1 }
                .onFailure { error = it.boardMessage(); code = it.boardCode(); PaywallBus.offer(it) { find() } }
            saving = false
        }
    }

    WizardDialog(onDismiss = onClose) {
        WizardFrame(
            title = "Add By CNR", steps = listOf("Find", "Add"), step = at, ready = at == 1 || cnr.length == 16,
            saving = saving, savingLabel = if (at == 0) "Reading The Court Record…" else "Adding…",
            saveLabel = "Add To My Diary", nextLabel = "Find This Case" + (cost?.let { " (${creditsTitle(it)})" } ?: ""),
            error = error, onClose = onClose, onStep = { error = null; code = null; step = it },
            onNext = if (at == 0) ({ find() }) else null,
            onSave = {
                val l = lookup
                if (l != null) {
                    saving = true; error = null; code = null
                    scope.launch {
                        repo.cnrConfirm(l.lookupId)
                            .onSuccess { onAdded(it, l.balance) }
                            .onFailure {
                                error = it.boardMessage(); code = it.boardCode()
                                // An expired lookup (2 hours) starts again at the CNR; the server's words are kept on screen.
                                if (code == "lookup_expired") { lookup = null; step = 0 }
                            }
                        saving = false
                    }
                }
            },
        ) {
            if (at == 0) {
                WizardHeading("Find The Case", "The 16 characters on the case's page on eCourts.")
                WizardTextField("CNR", cnr, { cnr = it.uppercase().filter { ch -> !ch.isWhitespace() }.take(16) }, placeholder = "PBLD010012342026", trailing = { CnrScanButton { cnr = it } })
                note?.let { Text(it, color = PrimaryText, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(bottom = 8.dp)) }
                Text(
                    "Finding this case uses ${cost?.let { creditsLabel(it) } ?: "credits"}; you get the court's record of it. Adding it to your diary is free.",
                    color = SecondaryText, style = MaterialTheme.typography.bodySmall,
                )
                if (code == "insufficient_credits") {
                    Spacer(Modifier.height(14.dp))
                    LegumSecondaryButton("Buy Credits", onBuy)
                }
            } else found?.let { l ->
                WizardHeading(l.case.title.ifBlank { l.case.cnr }, "CNR ${l.case.cnr}" + if (l.case.caseType.isNotBlank()) " · ${l.case.caseType}" else "")
                WizardRows(cnrFacts(l.case, BoardDates.today()))
                Spacer(Modifier.height(14.dp))
                Text(cnrAddLine(l.charged), color = SecondaryText, style = MaterialTheme.typography.bodySmall)
                Spacer(Modifier.height(14.dp))
                // Not This Case: no call; the credits used to find it are kept (said plainly).
                LegumSecondaryButton("Not This Case", { lookup = null; cnr = ""; error = null; note = notThisCaseNote(l.charged); step = 0 }, enabled = !saving)
            }
        }
    }
}

// ---- add a case by case number: court, case type and number, matches, then the CNR check (REQ-109) ----

/** The case number is digits only; the year four. */
internal fun searchNumberOk(n: String) = n.isNotEmpty() && n.all { it.isDigit() }
internal fun searchYearOk(y: String) = y.length == 4 && y.all { it.isDigit() }

/** A match's facts line, in the web's order; a blank part is left out. */
internal fun matchMeta(m: CaseMatch): String = listOfNotNull(
    m.filingNo.takeIf { it.isNotBlank() }?.let { "Filing $it" }, m.filingDate?.let { d -> BoardDates.parse(d)?.let { "Filed ${BoardDates.long(it)}" } }, m.status.takeIf { it.isNotBlank() }, m.court.takeIf { it.isNotBlank() },
).joinToString(" · ")

@Composable
fun CaseNumberWizard(onClose: () -> Unit, onBuy: () -> Unit, onAdded: (BoardCase, Int) -> Unit) {
    val context = LocalContext.current
    val repo = remember { BoardRepository(context) }
    val scope = rememberCoroutineScope()
    var step by rememberSaveable { mutableStateOf(0) }
    var courtQ by rememberSaveable { mutableStateOf("") }
    var court by rememberSaveable { mutableStateOf("") }
    var courtLabel by rememberSaveable { mutableStateOf("") }
    var typeQ by rememberSaveable { mutableStateOf("") }
    var type by rememberSaveable { mutableStateOf("") }
    var number by rememberSaveable { mutableStateOf("") }
    var year by rememberSaveable { mutableStateOf(BoardDates.today().year.toString()) }
    var courts by remember { mutableStateOf<List<SearchCourt>?>(null) }
    var types by remember { mutableStateOf<List<CaseTypeOption>?>(null) }
    var found by remember { mutableStateOf<CaseSearch?>(null) }
    var lookup by remember { mutableStateOf<CnrLookup?>(null) }
    var cost by remember { mutableStateOf<Int?>(null) }
    var saving by remember { mutableStateOf(false) }
    var searching by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var code by remember { mutableStateOf<String?>(null) }
    var field by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) { repo.credits().onSuccess { cost = shownCost(it.costAdd) } }
    LaunchedEffect(courtQ) { kotlinx.coroutines.delay(250); repo.courts(courtQ.trim()).onSuccess { courts = it }.onFailure { error = it.boardMessage() } }
    LaunchedEffect(typeQ, step) { if (step == 1) { kotlinx.coroutines.delay(250); repo.caseTypes(typeQ.trim()).onSuccess { types = it }.onFailure { error = it.boardMessage() } } }
    // The later steps need what the earlier ones found; without it (the screen came back after the process died) the search step is shown.
    val at = when { step >= 2 && court.isBlank() -> 0; step == 2 && found == null && !searching -> 1; step == 3 && lookup == null -> if (found == null) 1 else 2; else -> step }

    fun search() {
        saving = true; searching = true; error = null; code = null; field = null; found = null; step = 2
        scope.launch {
            repo.caseSearch(court, type, number.trim(), year.trim())
                .onSuccess { found = it; it.balance?.let(BoardHub::applyBalance) }
                .onFailure {
                    error = it.boardMessage(); code = it.boardCode(); field = it.boardField()
                    // A refused field goes back to the step that holds it; the server's words stay on screen.
                    step = if (field == "court") 0 else 1
                    PaywallBus.offer(it) { search() }
                }
            searching = false; saving = false
        }
    }
    fun pick(m: CaseMatch) {
        saving = true; error = null; code = null
        scope.launch {
            repo.cnrLookup(m.cnr)
                .onSuccess { lookup = it; BoardHub.applyBalance(it.balance); step = 3 }
                .onFailure { error = it.boardMessage(); code = it.boardCode(); PaywallBus.offer(it) { pick(m) } }
            saving = false
        }
    }

    WizardDialog(onDismiss = onClose) {
        WizardFrame(
            title = "Add By Case Number", steps = listOf("Court", "Case", "Matches", "Add"), step = at,
            ready = when (at) { 0 -> court.isNotBlank(); 1 -> type.isNotBlank() && searchNumberOk(number) && searchYearOk(year); else -> true },
            saving = saving, savingLabel = if (at == 3) "Adding…" else "Searching eCourts…",
            saveLabel = "Add To My Diary", nextLabel = if (at == 1) "Search eCourts" else "Next",
            showActions = at != 2, error = error.takeIf { field == null || at == 2 || at == 3 },
            onClose = onClose, onStep = { error = null; code = null; field = null; step = it },
            onNext = if (at == 1) ({ search() }) else null,
            onSave = {
                val l = lookup
                if (l != null) {
                    saving = true; error = null; code = null
                    scope.launch {
                        repo.cnrConfirm(l.lookupId)
                            .onSuccess { onAdded(it, l.balance) }
                            .onFailure {
                                error = it.boardMessage(); code = it.boardCode()
                                if (code == "lookup_expired") { lookup = null; step = 2 }
                            }
                        saving = false
                    }
                }
            },
        ) {
            when (at) {
                0 -> {
                    WizardHeading("Find The Court", "Courts of Punjab, Haryana and Chandigarh. The courts in your diary come first.")
                    WizardTextField("Court", courtQ, { courtQ = it }, placeholder = "Search by court, district or code")
                    val list = courts
                    if (list != null && list.isEmpty()) Text("No court matches. Try a district or a part of the name.", color = SecondaryText, style = MaterialTheme.typography.bodySmall)
                    list?.take(40)?.forEach { c ->
                        WizardChoice(c.label, court == c.code, sub = listOf(c.district, c.code).filter { it.isNotBlank() }.joinToString(" · ") + if (c.mine) " · In Your Diary" else "") { court = c.code; courtLabel = c.label }
                    }
                }
                1 -> {
                    WizardHeading("The Case Number", courtLabel)
                    WizardTextField("Case Type", typeQ, { typeQ = it }, placeholder = "Search the case type", error = if (field == "case_type") error.orEmpty() else "")
                    val list = types
                    if (list != null && list.isEmpty()) Text("No case type matches.", color = SecondaryText, style = MaterialTheme.typography.bodySmall)
                    list?.take(30)?.forEach { t -> WizardChoice("${t.label} (${t.code})", type == t.code) { type = t.code } }
                    Spacer(Modifier.height(8.dp))
                    WizardTextField("Case Number", number, { number = it.filter(Char::isDigit).take(7) }, placeholder = "52", error = if (field == "number") error.orEmpty() else "", keyboardType = androidx.compose.ui.text.input.KeyboardType.Number)
                    WizardTextField("Year", year, { year = it.filter(Char::isDigit).take(4) }, error = if (field == "year") error.orEmpty() else "", keyboardType = androidx.compose.ui.text.input.KeyboardType.Number)
                    Text(
                        "Searching eCourts for a case number uses 0.6 credit, even when nothing is found. The same search again within a day is free.",
                        color = SecondaryText, style = MaterialTheme.typography.bodySmall,
                    )
                    if (code == "insufficient_credits") {
                        Spacer(Modifier.height(14.dp))
                        LegumSecondaryButton("Buy Credits", onBuy)
                    }
                }
                2 -> {
                    WizardHeading("Pick The Case", "")
                    val f = found
                    if (searching || f == null) {
                        Text("Searching eCourts. This can take up to a minute.", color = SecondaryText, style = MaterialTheme.typography.bodyMedium)
                    } else {
                        Text(caseSearchNote(f.matches.size, f.cached), color = SecondaryText, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(bottom = 12.dp))
                        f.matches.forEach { m ->
                            WizardChoice(m.caseNo.ifBlank { m.cnr }, false, sub = listOf(matchParties(m), matchMeta(m)).filter { it.isNotBlank() }.joinToString("\n"), enabled = !saving) { pick(m) }
                        }
                        if (f.matches.isNotEmpty()) Text(
                            "Picking a case uses ${cost?.let { creditsLabel(it) } ?: "credits"}; you get the court's record of it. Adding it to your diary is free.",
                            color = SecondaryText, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(bottom = 12.dp),
                        )
                        if (code == "insufficient_credits") { LegumSecondaryButton("Buy Credits", onBuy); Spacer(Modifier.height(10.dp)) }
                        LegumSecondaryButton(if (f.matches.isEmpty()) "Change The Search" else "None Of These", { error = null; code = null; step = 1 }, enabled = !saving)
                    }
                }
                else -> lookup?.let { l ->
                    WizardHeading(l.case.title.ifBlank { l.case.cnr }, "CNR ${l.case.cnr}" + if (l.case.caseType.isNotBlank()) " · ${l.case.caseType}" else "")
                    WizardRows(cnrFacts(l.case, BoardDates.today()))
                    Spacer(Modifier.height(14.dp))
                    Text(cnrAddLine(l.charged), color = SecondaryText, style = MaterialTheme.typography.bodySmall)
                    Spacer(Modifier.height(14.dp))
                    LegumSecondaryButton("Not This Case", { lookup = null; error = null; step = 2 }, enabled = !saving)
                }
            }
        }
    }
}

// ---- add a case by hand (a case not yet on eCourts, free) ---------------------------

/** The forums a hand case may be before, as the web's Add By Hand lists them (Board_model::FORUMS); the last is the web's refused choice (courts eCourts covers come by CNR). */
internal val HAND_FORUMS = listOf(
    "nclt" to "NCLT", "nclat" to "NCLAT", "drt" to "DRT", "drat" to "DRAT", "consumer" to "Consumer Commission", "rera" to "RERA",
    "revenue" to "Revenue Or Other Quasi-Judicial Authority", "supreme_court" to "Supreme Court", "other" to "Other Tribunal Or Authority",
    HAND_FORUM_ON_ECOURTS to "District, Family, MACT, Labour, Sessions Or Magistrate Court, Or A High Court",
)
internal const val HAND_FORUM_ON_ECOURTS = "ecourts"

/** The step a refusal's field is on: 0 the forum, 1 the case, 2 the court and date (where it stays). */
internal fun handStepFor(code: String?): Int = when (code) {
    "forum", "add_by_cnr" -> 0
    "case_no", "petitioner", "respondent", "duplicate" -> 1
    else -> 2
}

/** The fields the server takes for a hand case; never a CNR (the server refuses one: Add By CNR is the way in for those). */
internal fun handFields(forum: String, caseNo: String, pet: String, res: String, court: String, room: String, date: LocalDate?): Map<String, String> = mapOf(
    "forum" to forum.trim(), "case_no" to caseNo.trim(), "petitioner" to pet.trim(), "respondent" to res.trim(),
    "court" to court.trim(), "room" to room.trim(), "next_date" to date.api(),
)

@Composable
fun HandCaseWizard(onClose: () -> Unit, onAdded: (BoardCase) -> Unit) {
    val context = LocalContext.current
    val repo = remember { BoardRepository(context) }
    val scope = rememberCoroutineScope()
    var step by rememberSaveable { mutableStateOf(0) }
    var forum by rememberSaveable { mutableStateOf("") }
    var caseNo by rememberSaveable { mutableStateOf("") }
    var pet by rememberSaveable { mutableStateOf("") }
    var res by rememberSaveable { mutableStateOf("") }
    var court by rememberSaveable { mutableStateOf("") }
    var room by rememberSaveable { mutableStateOf("") }
    var next by rememberSaveable { mutableStateOf("") }
    var saving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val date = BoardDates.parse(next)

    WizardDialog(onDismiss = onClose) {
        WizardFrame(
            title = "Add By Hand", steps = listOf("Forum", "Case", "Court"), step = step,
            ready = when (step) { 0 -> forum.isNotBlank() && forum != HAND_FORUM_ON_ECOURTS; 1 -> caseNo.isNotBlank() && pet.isNotBlank() && res.isNotBlank(); else -> court.isNotBlank() && date != null },
            saving = saving, saveLabel = "Add To My Diary", error = error, onClose = onClose, onStep = { error = null; step = it },
            onSave = {
                saving = true; error = null
                scope.launch {
                    repo.handAdd(handFields(forum, caseNo, pet, res, court, room, date))
                        .onSuccess(onAdded)
                        .onFailure { error = it.boardMessage(); handStepFor(it.boardCode()).let { st -> if (st < 2) step = st } }
                    saving = false
                }
            },
        ) {
            if (step == 0) {
                WizardHeading("A Case Before A Tribunal Or Authority", "Add by hand only a case before a tribunal or authority that is not on eCourts. Courts on eCourts are added by CNR, or by its case number.")
                WizardDropdown("Forum", HAND_FORUMS, forum, placeholder = "Choose The Forum", onSelect = { forum = it })
                if (forum == HAND_FORUM_ON_ECOURTS) Text("This court is on eCourts. Add it by CNR, or by its case number.", color = Lex.colors.danger.softText, style = MaterialTheme.typography.bodySmall)
            } else if (step == 1) {
                WizardHeading("A Case Not Yet On eCourts", "")
                WizardTextField("Case Number", caseNo, { caseNo = it }, placeholder = "CS/123/2026")
                WizardTextField("Petitioner", pet, { pet = it })
                WizardTextField("Respondent", res, { res = it })
            } else {
                WizardTextField("Court", court, { court = it }, placeholder = "Civil Judge (Jr. Div.) Ludhiana")
                WizardTextField("Court Room", room, { room = it }, placeholder = "Court No. 12")
                DateField("Next Date", date, { next = it.api() }, clearable = false)
                Text(
                    "Adding a case by hand is free. Its Court Check is on, but eCourts can only match it once the case has a CNR.",
                    color = SecondaryText, style = MaterialTheme.typography.bodySmall,
                )
            }
        }
    }
}

// ---- Set Next Date (a hand case only) -----------------------------------------------

@Composable
fun SetDateWizard(c: BoardCase, onClose: () -> Unit, onSaved: (BoardCase) -> Unit) {
    val context = LocalContext.current
    val repo = remember { BoardRepository(context) }
    val scope = rememberCoroutineScope()
    var step by rememberSaveable { mutableStateOf(0) }
    var next by rememberSaveable { mutableStateOf(c.nextDate.orEmpty()) }
    var saving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val date = BoardDates.parse(next)

    WizardDialog(onDismiss = onClose) {
        WizardFrame(
            title = "Set Next Date", steps = listOf("Date", "Confirm"), step = step, ready = step == 1 || date != null,
            saving = saving, saveLabel = "Set Next Date", error = error, onClose = onClose, onStep = { error = null; step = it },
            onSave = {
                saving = true; error = null
                scope.launch {
                    repo.dateSet(c.id, date.api()).onSuccess(onSaved).onFailure { error = it.boardMessage(); step = 0 }
                    saving = false
                }
            },
        ) {
            if (step == 0) {
                WizardHeading("Next Date", "Choose the date the court has given for this case.")
                DateField("Next Date", date, { next = it.api() }, clearable = false)
            } else {
                WizardHeading("Check And Set", "")
                Text(
                    "This sets the next date of ${c.heading} yourself, because eCourts has no record of it yet. Once the case has a CNR its dates come from eCourts. Setting the date is free.",
                    color = SecondaryText, style = MaterialTheme.typography.bodySmall,
                )
                Spacer(Modifier.height(12.dp))
                WizardRows(listOf("Next Date" to (date?.let { BoardDates.long(it) } ?: "")))
            }
        }
    }
}

// ---- give a hand-added case its CNR (free) ----------------------------------------

@Composable
fun AddCnrWizard(caseId: Int, caseName: String, onClose: () -> Unit, onDone: (BoardCase) -> Unit) {
    val context = LocalContext.current
    val repo = remember { BoardRepository(context) }
    val scope = rememberCoroutineScope()
    var step by rememberSaveable { mutableStateOf(0) }
    var cnr by rememberSaveable { mutableStateOf("") }
    var saving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    WizardDialog(onDismiss = onClose) {
        WizardFrame(
            title = "Add The CNR", steps = listOf("CNR", "Review"), step = step, ready = cnr.length >= 16 || step == 1,
            saving = saving, savingLabel = "Saving…", saveLabel = "Add The CNR",
            error = error, onClose = onClose, onStep = { error = null; step = it },
            onSave = {
                saving = true; error = null
                scope.launch {
                    repo.caseAddCnr(caseId, cnr.trim()).onSuccess { onDone(it) }
                        .onFailure {
                            error = it.boardMessage()
                            // A refused CNR or a duplicate is put right on the first step.
                            if (it.boardCode() in setOf("cnr", "duplicate")) step = 0
                        }
                    saving = false
                }
            },
        ) {
            if (step == 0) {
                WizardHeading("The Case's CNR", "The CNR is the case's 16-character number from the eCourts site or app. Adding it is free.")
                WizardTextField("CNR", cnr, { cnr = it.uppercase().filter { ch -> !ch.isWhitespace() }.take(16) }, placeholder = "PBLD010012342026", trailing = { CnrScanButton { cnr = it } })
            } else {
                WizardHeading("Check And Add", "The CNR lets the platform run a Court Check on this case.")
                WizardRows(listOf("Case" to caseName, "CNR" to cnr))
            }
        }
    }
}

// ---- chambers (the Home profile card) -------------------------------------------

/** Where the counsel sits: address, then city and PIN code. The web's wizard, its wording and limits. */
@Composable
fun ChambersWizard(onClose: () -> Unit, onSaved: (String) -> Unit) {
    val context = LocalContext.current
    val repo = remember { BoardRepository(context) }
    val scope = rememberCoroutineScope()
    var step by rememberSaveable { mutableStateOf(0) }
    var address by rememberSaveable { mutableStateOf("") }
    var city by rememberSaveable { mutableStateOf("") }
    var zip by rememberSaveable { mutableStateOf("") }
    var saving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    WizardDialog(onDismiss = onClose) {
        WizardFrame(
            title = "Your Chambers", steps = listOf("Address", "City And PIN Code"), step = step,
            ready = step != 0 || address.isNotBlank(), saving = saving, saveLabel = "Save Chambers",
            error = error, onClose = onClose, onStep = { error = null; step = it },
            onSave = {
                saving = true; error = null
                scope.launch {
                    repo.chambersSave(address, city, zip).onSuccess(onSaved).onFailure {
                        error = it.boardMessage()
                        if (it.boardCode() == "address") step = 0
                    }
                    saving = false
                }
            },
        ) {
            if (step == 0) {
                WizardHeading("Where You Sit", "The address of your chambers.")
                WizardTextField("Address", address, { address = it.take(191) }, placeholder = "214, District Courts")
            } else {
                WizardHeading("City And PIN Code", "")
                WizardTextField("City", city, { city = it.take(100) }, placeholder = "Ludhiana")
                WizardTextField("PIN Code", zip, { zip = it.take(15) }, placeholder = "141001")
            }
        }
    }
}

/** The line shown after an import is confirmed, in the web's words. */
fun importDoneLine(d: ImportDone): String {
    var say = "${creditsText(d.added)} added, ${creditsText(d.updated)} updated. You now have ${creditsText(d.total)} ${if (d.total == 1) "case" else "cases"} in your diary."
    if (d.check.checked > 0) {
        say += " ${creditsText(d.check.checked)} given today's court check" + (if (d.check.unchecked > 0) ", ${creditsText(d.check.unchecked)} not checked (your credits did not cover them)" else "") + "."
    } else if (d.check.stopped != null) say += " Their Court Check starts from tomorrow."
    if (d.mismatches.isNotEmpty()) say += " ${creditsText(d.mismatches.size)} ${if (d.mismatches.size == 1) "date" else "dates"} to settle."
    return say
}

/**
 * The whole import, the same from Home and from the Calendar: the wizard, then what was done (added, updated, checked on eCourts, not
 * checked), then "Which Date Is Right?" for the dates eCourts and the file disagree on. [onChanged] runs when the diary has changed.
 */
@Composable
fun ImportFlow(onClose: () -> Unit, onChanged: () -> Unit) {
    val context = LocalContext.current
    var done by remember { mutableStateOf<ImportDone?>(null) }
    var mismatches by remember { mutableStateOf<List<Mismatch>>(emptyList()) }
    var wizard by remember { mutableStateOf(true) }
    // REQ-101: a counsel who has bought nothing sees the gate, with the packs, before choosing a file; buying opens the wizard in its place.
    val gate = BoardHub.view.collectAsState().value.importGate
    if (wizard && gate != null) ImportGate(gate, onClose)
    else if (wizard) ImportWizard(onClose = onClose, onDone = {
        wizard = false; done = it
        onChanged()
    })
    // The import spent credits on the checks: the header's balance follows.
    LaunchedEffect(done != null) { if (done != null) BoardRepository(context).credits().onSuccess { c -> BoardHub.applyBalance(c.balance) } }
    done?.let { d ->
        androidx.compose.material3.AlertDialog(
            onDismissRequest = {},
            title = { Text("Cases Imported") },
            text = { Text(importDoneLine(d)) },
            confirmButton = {
                TextButton({
                    done = null
                    if (d.mismatches.isNotEmpty()) mismatches = d.mismatches else onClose()
                }) { Text(if (d.mismatches.isNotEmpty()) "Settle Dates" else "Done") }
            },
            containerColor = Lex.colors.card,
        )
    }
    if (mismatches.isNotEmpty()) MismatchDialog(mismatches, BoardDates.today(), onDone = { mismatches = emptyList(); onChanged(); onClose() })
}

/** What Not This Case did, said plainly (no call is made; the lookup's credits are kept by the server). */
internal fun notThisCaseNote(charged: Int) = "Nothing was added. The ${creditsLabel(charged)} used to find it ${if (charged == 1) "is" else "are"} not returned."

// ---- Fetch Again From Court (REQ-051 D4, a kept order) -------------------------------

/** Step 1's words, the web's (board/views/case.php #bcOrderAgain); [cost] from credits.costs.order, "credits" when not known yet. */
internal fun refetchLine(cost: Int?): String =
    "We ask the court for this order's copy again and replace the copy you have. Use it when the court may have changed or corrected the order. " +
        "This uses ${cost?.let { creditsLabel(it) } ?: "credits"}, taken only if the new copy arrives; if it does not, you keep the copy you have."

/** The toast after a new copy arrived: "New copy kept. 5 credits used. Balance: 40 credits." */
internal fun refetchDoneLine(r: OrderFetch): String =
    "New copy kept." + (if (r.charged > 0) " ${creditsLabel(r.charged).replaceFirstChar { it.uppercase() }} used." else "") + " Balance: ${creditsLabel(r.balance)}."

/** Step 2's question, the web's. */
internal fun refetchQuestion(cost: Int?): String = "Fetch this order again from the court" + (cost?.let { " for ${creditsLabel(it)}" } ?: "") + "?"

/** A document with a refresh badge: the court's copy, asked for again (visual-first rule, owner 25 Nov 2026). */
@Composable
private fun RefetchPicture() {
    androidx.compose.foundation.layout.Box(Modifier.fillMaxWidth().padding(bottom = 16.dp), contentAlignment = androidx.compose.ui.Alignment.Center) {
        androidx.compose.foundation.layout.Box(Modifier.size(96.dp)) {
            androidx.compose.foundation.layout.Box(
                Modifier.matchParentSize().clip(RoundedCornerShape(12.dp)).background(Lex.colors.muted),
                contentAlignment = androidx.compose.ui.Alignment.Center,
            ) { androidx.compose.material3.Icon(androidx.compose.material.icons.Icons.Outlined.Description, null, tint = Lex.colors.foreground, modifier = Modifier.size(52.dp)) }
            androidx.compose.foundation.layout.Box(
                Modifier.align(androidx.compose.ui.Alignment.BottomEnd).offset(x = 8.dp, y = 8.dp).size(40.dp)
                    .clip(androidx.compose.foundation.shape.CircleShape).background(Lex.colors.primary)
                    .border(3.dp, Lex.colors.background, androidx.compose.foundation.shape.CircleShape),
                contentAlignment = androidx.compose.ui.Alignment.Center,
            ) { androidx.compose.material3.Icon(androidx.compose.material.icons.Icons.Outlined.Refresh, null, tint = Lex.colors.primaryForeground, modifier = Modifier.size(22.dp)) }
        }
    }
}

/**
 * Fetch Again From Court on a kept order: what it does and costs, then the charge (the web's two steps). On success the new copy replaces
 * the kept one and [onDone] gets the balance; a refusal shows the server's words, with Buy Credits for insufficient_credits.
 */
@Composable
fun RefetchWizard(caseId: Int, order: BoardOrder, onClose: () -> Unit, onBuy: () -> Unit, onDone: (OrderFetch) -> Unit) {
    val context = LocalContext.current
    val repo = remember { BoardRepository(context) }
    val scope = rememberCoroutineScope()
    var step by rememberSaveable { mutableStateOf(0) }
    var cost by remember { mutableStateOf<Int?>(null) }
    var saving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var code by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) { repo.credits().onSuccess { cost = shownCost(it.costOrder) } }
    // REQ-101: a 402 opens the paywall sheet; once credits are bought the fetch runs again.
    fun fetch() {
        saving = true; error = null; code = null
        scope.launch {
            repo.orderRefetch(caseId, order.id).onSuccess(onDone).onFailure {
                error = it.boardMessage(); code = it.boardCode(); PaywallBus.offer(it) { fetch() }
                // Refunds (order_unavailable, ecourts_failed) move the balance: the chip reads it again.
                repo.credits().onSuccess { c -> BoardHub.applyBalance(c.balance) }
            }
            saving = false
        }
    }

    WizardDialog(onDismiss = { if (!saving) onClose() }) {
        WizardFrame(
            title = "Fetch Again From Court", steps = listOf("About", "Confirm"), step = step, ready = true,
            saving = saving, savingLabel = "Asking The Court…", saveLabel = "Fetch Again",
            error = error, onClose = { if (!saving) onClose() }, onStep = { error = null; code = null; step = it },
            onSave = { fetch() },
        ) {
            RefetchPicture()
            if (step == 0) {
                WizardHeading(orderLabel(order), "")
                Text(refetchLine(cost), color = SecondaryText, style = MaterialTheme.typography.bodySmall)
            } else {
                WizardHeading("Fetch Again?", "")
                WizardRows(listOfNotNull("Order" to orderLabel(order), cost?.let { "Cost" to creditsTitle(it) }))
                Spacer(Modifier.height(12.dp))
                Text(refetchQuestion(cost), color = SecondaryText, style = MaterialTheme.typography.bodySmall)
                if (code == "insufficient_credits") {
                    Spacer(Modifier.height(14.dp))
                    LegumSecondaryButton("Buy Credits", onBuy)
                }
            }
        }
    }
}

/** The import gate shown before any upload: the server's card (title, line, (i), packs inline), then Not Now. */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
private fun ImportGate(gate: Paywall, onClose: () -> Unit) {
    val buyer = rememberPaywallBuyer()
    androidx.compose.material3.ModalBottomSheet(
        onDismissRequest = onClose, sheetState = androidx.compose.material3.rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = Lex.colors.card,
    ) {
        PaywallCard(gate, buyer, onPaid = {}, onCredits = onClose, modifier = Modifier.padding(start = 20.dp, end = 20.dp, bottom = 20.dp).navigationBarsPadding(), onClose = onClose)
    }
}
