package com.legumlex.client.feature.counsel

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import com.legumlex.client.feature.board.InfoTip
import com.legumlex.client.ui.components.WizardDropdown
import com.legumlex.client.ui.components.WizardHeading
import com.legumlex.client.ui.components.WizardRows
import com.legumlex.client.ui.components.WizardTextField
import com.legumlex.client.ui.theme.Lex

/*
 * REQ-117: the enrolment number in three blocks (Prefix, Number with an optional suffix, Year), stored by the server as
 * PREFIX/NUMBER[-SUFFIX]/YEAR, and the Bar Council roll as a reference that only fills the form (a match never verifies).
 * The server decides the standard form (P to 2018, PH from 2019); the app's key is guidance for "Saved as".
 */

internal const val COUNCIL_PH = "Bar Council of Punjab & Haryana"

/** The state the blocks live in (the screen's field map): keys enrol_choice (P | PH | OTHER), enrol_other, enrol_number, enrol_suffix, enrol_year. */
internal data class EnrolParts(val prefix: String, val number: String, val suffix: String, val year: String)

/** Reads a standard (or typed) number such as PH/4/2021, P/123-A/2015 or P&H/9/2015 into its parts; null when it does not fit. */
internal fun enrolParse(s: String): EnrolParts? {
    val seg = s.trim().uppercase().split('/').map { it.trim() }
    if (seg.size != 3) return null
    val m = Regex("^(\\d+)(?:-(.+))?$").find(seg[1]) ?: return null
    val year = seg[2]
    if (seg[0].isEmpty() || !year.matches(Regex("\\d{4}"))) return null
    return EnrolParts(seg[0], m.groupValues[1], m.groupValues[2], year)
}

/** The standard form as far as typed ('' until prefix, number and a four-digit year are there). P and PH follow the year, as the server does. */
internal fun enrolKey(prefix: String, number: String, suffix: String, year: String): String {
    val n = number.filter { it.isDigit() }.trimStart('0')
    val y = year.filter { it.isDigit() }
    var p = prefix.trim().uppercase().filter { it.isLetter() || it == '&' || it == '.' }
    val s = suffix.trim().uppercase().filter { it.isLetterOrDigit() || it == '(' || it == ')' || it == '-' }.trimStart('-')
    if (p.isEmpty() || n.isEmpty() || y.length != 4) return ""
    if (p == "P" || p == "PH") p = if (y.toInt() <= 2018) "P" else "PH"
    return "$p/$n${if (s.isNotEmpty()) "-$s" else ""}/$y"
}

internal fun enrolPrefixOf(f: Map<String, String>): String =
    if (f["enrol_choice"] == "OTHER") f["enrol_other"].orEmpty() else f["enrol_choice"].orEmpty()

internal fun enrolCouncilOf(f: Map<String, String>): String =
    if (f["enrol_choice"] == "P" || f["enrol_choice"] == "PH") COUNCIL_PH else f["state_bar_council"].orEmpty().trim()

/** The standard number from the blocks; the number read from the certificate (or the saved one) when the blocks were never used. */
internal fun enrolKeyOf(f: Map<String, String>): String =
    enrolKey(enrolPrefixOf(f), f["enrol_number"].orEmpty(), f["enrol_suffix"].orEmpty(), f["enrol_year"].orEmpty())
        .ifEmpty { if (f["enrol_choice"].isNullOrEmpty()) f["enrollment_number"].orEmpty() else "" }

/** Puts a saved number into the blocks. */
internal fun enrolFill(f: MutableMap<String, String>, number: String, council: String) {
    f["enrollment_number"] = number
    val p = enrolParse(number) ?: return
    val known = p.prefix == "P" || p.prefix == "PH"
    f["enrol_choice"] = if (known) p.prefix else "OTHER"
    f["enrol_other"] = if (known) "" else p.prefix
    f["enrol_number"] = p.number; f["enrol_suffix"] = p.suffix; f["enrol_year"] = p.year
    if (!known) f["state_bar_council"] = council
}

/** What the review POST carries for the number: the blocks, the standard form and the council; the roll choice (yes | not_me | not_on_roll) when one was made. */
internal fun enrolFields(f: Map<String, String>, locked: Boolean, choice: String): Map<String, String> {
    if (locked) return mapOf("enrollment_number" to f["enrollment_number"].orEmpty())
    return mapOf(
        "enrol_prefix" to enrolPrefixOf(f).uppercase(), "enrol_number" to f["enrol_number"].orEmpty().filter { it.isDigit() },
        "enrol_suffix" to f["enrol_suffix"].orEmpty().trim().uppercase(), "enrol_year" to f["enrol_year"].orEmpty().filter { it.isDigit() },
        "enrollment_number" to enrolKeyOf(f), "state_bar_council" to enrolCouncilOf(f),
    ) + (if (choice.isNotEmpty()) mapOf("roll_choice" to choice) else emptyMap())
}

/** The roll's answer for one number: what to prefill (names, never an address), whether the number is already held, and the list's date. */
data class RollMatch(val name: String, val station: String, val district: String, val state: String)
data class RollAnswer(val match: RollMatch?, val claimed: Boolean, val list: String)

internal fun rollOf(d: Map<String, Any?>): RollAnswer {
    val m = d["match"] as? Map<*, *>
    fun g(k: String) = (m?.get(k) as? String).orEmpty()
    return RollAnswer(m?.let { RollMatch(g("name"), g("station"), g("district"), g("state")) }, d["claimed"] == true, (d["list"] as? String).orEmpty())
}

/** True when the refusal means "try again later": the roll is a convenience, so the person types the details instead. */
internal fun rollLimited(e: Throwable): Boolean = (e as? CounselRefused)?.code.let { it == "rate_limited" || it.isNullOrEmpty() }

/** Parses a roll POST body; used by both repositories. */
@Suppress("UNCHECKED_CAST")
internal fun rollBody(r: Map<String, Any?>): RollAnswer = rollOf(r["data"] as? Map<String, Any?> ?: emptyMap())

/** The three steps inside Details (REQ-117): the number, Is This You?, Where You Practise. */
internal const val SUB_NUMBER = 0
internal const val SUB_MATCH = 1
internal const val SUB_PLACE = 2

/** Where the person is inside Details and what the roll said. Not kept across a rotation (what was typed is). */
internal class EnrolFlow {
    var sub by mutableIntStateOf(SUB_NUMBER)
    var roll by mutableStateOf<RollAnswer?>(null)
    var choice by mutableStateOf("")
    var note by mutableStateOf("")
    var noteInfo by mutableStateOf("")
    var looking by mutableStateOf(false)
    var station by mutableStateOf("")
    private var filled = false

    /** Back from inside Details; false when already at its first step (the screen then leaves Details). */
    fun back(): Boolean {
        if (sub == SUB_NUMBER) return false
        sub = if (sub == SUB_PLACE && roll?.match != null) SUB_MATCH else SUB_NUMBER
        return true
    }

    /** Applies the roll's answer for a typed number. */
    fun applyRoll(a: RollAnswer) {
        roll = a; looking = false
        when {
            a.claimed -> { choice = ""; note = "Already Claimed: Add Certificate To Claim"; noteInfo = "This enrolment number already has an account. If it is yours, add your Bar Council certificate after you sign up and it will be reviewed and moved to you."; sub = SUB_PLACE }
            a.match != null -> { choice = ""; note = ""; noteInfo = ""; sub = SUB_MATCH }
            else -> { choice = "not_on_roll"; note = "Not On Roll" + if (a.list.isNotBlank()) " (List Of ${a.list})" else ""; noteInfo = "This number is not on the Bar Council list we hold, which may be older than your enrolment. Type your details; the firm checks them against your certificate."; sub = SUB_PLACE }
        }
    }

    /** The lookup failed or was limited: type the details instead. */
    fun typeInstead() {
        roll = null; looking = false; choice = ""; note = "Try Again Later"; noteInfo = "The Bar Council list could not be used just now. Type your details; the firm checks them against your certificate."; sub = SUB_PLACE
    }

    /** Yes, This Is Me: the list's details fill the form (the name only when it is not fixed). */
    fun yes(f: MutableMap<String, String>, nameLocked: Boolean) {
        roll?.match?.let { m ->
            if (!nameLocked) f["full_name"] = m.name
            if (m.state.isNotBlank()) { f["state"] = m.state; f["district"] = m.district }
        }
        filled = true; station = roll?.match?.station.orEmpty(); choice = "yes"; note = "Filled From The Bar Council List"; noteInfo = "This only fills in your details. Your Bar Council certificate is what verifies you."; sub = SUB_PLACE
    }

    /** Not Me: nothing of the list stays in the form (a Yes given earlier is undone). */
    fun notMe(f: MutableMap<String, String>, nameLocked: Boolean) { val keep = roll; reset(f, nameLocked); roll = keep; choice = "not_me"; sub = SUB_PLACE }

    /** The number was changed: nothing of the last lookup stays. */
    fun reset(f: MutableMap<String, String>, nameLocked: Boolean) {
        if (filled) { if (!nameLocked) f["full_name"] = ""; f["state"] = ""; f["district"] = ""; filled = false }
        roll = null; choice = ""; note = ""; noteInfo = ""; station = ""
    }
}

internal val SubTitles = listOf("Enrolment Number", "Is This You?", "Where You Practise")
private val SubInfos = listOf(
    "Choose the prefix and type the number and year, as on your Bar Council certificate. The Bar Council of Punjab & Haryana writes P or PH.",
    "This is how the number appears on the Bar Council list. It only fills in your details; your Bar Council certificate is what verifies you.",
    "Check these and correct anything that is wrong. The firm verifies you from your certificate.",
)

/** The title of the sub-step, with its explanation behind an info icon. */
@Composable
internal fun SubHeading(sub: Int) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.SpaceBetween) {
        Box(Modifier.weight(1f)) { WizardHeading(SubTitles[sub], "") }
        InfoTip(SubInfos[sub], label = "About ${SubTitles[sub]}")
    }
    Spacer(Modifier.height(12.dp))
}

/** Next inside Details: look the number up, take the match, or save (the screen's own save). The roll only fills; a failed lookup means "type the details". */
internal fun EnrolFlow.advance(
    scope: kotlinx.coroutines.CoroutineScope, f: MutableMap<String, String>, numberLocked: Boolean, nameLocked: Boolean,
    ask: suspend (Map<String, String>) -> Result<RollAnswer>, fail: (String) -> Unit, save: () -> Unit,
) {
    when (sub) {
        SUB_NUMBER -> when {
            numberLocked -> sub = SUB_PLACE
            enrolKeyOf(f).isEmpty() -> fail("Please choose the prefix and give the number and the year.")
            f["enrol_choice"] == "OTHER" && enrolCouncilOf(f).isEmpty() -> fail("Please name the state bar council.")
            else -> { looking = true; scope.launch {
                ask(enrolFields(f, false, "")).onSuccess { applyRoll(it) }
                    .onFailure { if ((it as? CounselRefused)?.code == "bad_number") { looking = false; fail(it.message.orEmpty()) } else typeInstead() }
            } }
        }
        SUB_MATCH -> yes(f, nameLocked)
        else -> save()
    }
}

/** Prefix, Number (with an optional suffix), Year; the council for any other prefix; "Saved as" beneath. */
@Composable
internal fun EnrolBlocksForm(f: MutableMap<String, String>, onChanged: () -> Unit) {
    fun set(k: String, v: String) { f[k] = v; onChanged() }
    WizardDropdown("Prefix", listOf("P" to "P", "PH" to "PH", "OTHER" to "Other"), f["enrol_choice"].orEmpty(), placeholder = "Choose") { set("enrol_choice", it) }
    WizardTextField("Number", f["enrol_number"].orEmpty(), { set("enrol_number", it.filter { c -> c.isDigit() }.take(8)) }, placeholder = "123", keyboardType = KeyboardType.Number)
    WizardTextField("Suffix", f["enrol_suffix"].orEmpty(), { set("enrol_suffix", it.uppercase().take(14)) }, placeholder = "-A")
    WizardTextField("Year", f["enrol_year"].orEmpty(), { set("enrol_year", it.filter { c -> c.isDigit() }.take(4)) }, placeholder = "2015", keyboardType = KeyboardType.Number)
    if (f["enrol_choice"] == "OTHER") {
        WizardTextField("Prefix As On Your Certificate", f["enrol_other"].orEmpty(), { set("enrol_other", it.uppercase().filter { c -> c.isLetter() || c == '&' || c == '.' }.take(5)) }, placeholder = "D")
        WizardTextField("State Bar Council", f["state_bar_council"].orEmpty(), { set("state_bar_council", it.take(80)) }, placeholder = "Bar Council of Delhi")
    }
    val k = enrolKeyOf(f)
    if (k.isNotEmpty()) {
        val c = enrolCouncilOf(f)
        Text("Saved as $k" + if (c.isNotEmpty()) " ($c)" else "", color = Lex.colors.mutedForeground)
    }
}

/** Is This You?: what the list holds, the name, place of practice and district; Not Me types them instead. */
@Composable
internal fun RollMatchCard(m: RollMatch, onNotMe: () -> Unit) {
    SubHeading(SUB_MATCH)
    WizardRows(listOf("Name" to m.name, "Place Of Practice" to m.station.ifBlank { "Not Given" }, "District" to m.district.ifBlank { "Not Given" }))
    Spacer(Modifier.height(14.dp))
    OutlinedButton(onNotMe, shape = RoundedCornerShape(8.dp)) { Text("Not Me", color = Lex.colors.foreground) }
}

/** A short line above the form: what the roll said about the number (or that it could not be used). */
@Composable
internal fun RollNote(flow: EnrolFlow) {
    if (flow.note.isNotBlank()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(flow.note, color = Lex.colors.foreground)
            if (flow.noteInfo.isNotBlank()) InfoTip(flow.noteInfo, label = "About ${flow.note}")
        }
        Spacer(Modifier.height(12.dp))
    }
    if (flow.station.isNotBlank()) {
        Text("Place of practice on the list: ${flow.station}", color = Lex.colors.mutedForeground)
        Spacer(Modifier.height(12.dp))
    }
}
