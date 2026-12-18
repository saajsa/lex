package com.legumlex.client.feature.counsel

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.TextButton
import androidx.compose.runtime.remember
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.sp
import com.legumlex.client.ahc.theme.Inter
import com.legumlex.client.ui.components.DigitBoxes
import com.legumlex.client.ui.components.WizardLabel
import com.legumlex.client.ui.theme.BorderStrong
import com.legumlex.client.ui.theme.PrimaryText
import com.legumlex.client.ui.theme.Surface1
import com.legumlex.client.ui.theme.TertiaryText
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
import com.legumlex.client.ui.components.WizardHeading
import com.legumlex.client.ui.components.WizardRows
import com.legumlex.client.ui.components.WizardTextField
import com.legumlex.client.ui.theme.Lex

/*
 * REQ-117: the enrolment number in three blocks (State Bar Code, Roll No. with an optional Series, Year), stored by the server as
 * CODE/ROLL[-SERIES]/YEAR, and the Bar Council roll as a reference that only fills the form (a match never verifies).
 * The server decides the standard form (P to 2018, PH from 2019); the app's key is guidance for "Saved as".
 */

internal const val COUNCIL_PH = "Bar Council of Punjab & Haryana"

/** The state the blocks live in (the screen's field map): keys enrol_code (the State Bar Code), enrol_number, enrol_suffix, enrol_year. */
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

internal fun enrolPrefixOf(f: Map<String, String>): String = f["enrol_code"].orEmpty()

internal fun isPhCode(code: String) = code == "P" || code == "PH"

internal fun enrolCouncilOf(f: Map<String, String>): String =
    if (isPhCode(f["enrol_code"].orEmpty())) COUNCIL_PH else f["state_bar_council"].orEmpty().trim()

/** A whole number pasted into any box (PH/1234/2021, P/52-A/1949, P/777-TRF-9/2015); null when it is not one, so the box takes it as plain text. */
internal fun enrolPaste(s: String): EnrolParts? = enrolParse(s.filter { !it.isWhitespace() })

/** A state bar code as typed: capitals, letters only. */
internal fun codeOf(s: String) = s.uppercase().filter { it in 'A'..'Z' }.take(5)

/** A series as typed: capitals, digits, hyphen and brackets (A, TRF-9, (SEN)). */
internal fun seriesOf(s: String) = s.uppercase().filter { it.isLetterOrDigit() || it == '-' || it == '(' || it == ')' }.take(14)

/** The standard number from the blocks; the number read from the certificate (or the saved one) when the blocks were never used. */
internal fun enrolKeyOf(f: Map<String, String>): String =
    enrolKey(enrolPrefixOf(f), f["enrol_number"].orEmpty(), f["enrol_suffix"].orEmpty(), f["enrol_year"].orEmpty())
        .ifEmpty { if (f["enrol_code"].isNullOrEmpty()) f["enrollment_number"].orEmpty() else "" }

/** Puts a saved number into the blocks. */
internal fun enrolFill(f: MutableMap<String, String>, number: String, council: String) {
    f["enrollment_number"] = number
    val p = enrolParse(number) ?: return
    f["enrol_code"] = p.prefix
    f["enrol_number"] = p.number; f["enrol_suffix"] = p.suffix; f["enrol_year"] = p.year
    if (!isPhCode(p.prefix)) f["state_bar_council"] = council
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
    "Type the state bar code, roll number and year, as on your Bar Council certificate. The Bar Council of Punjab & Haryana writes P or PH. You can also paste the whole number.",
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
            enrolKeyOf(f).isEmpty() -> fail("Please give the state bar code, the roll number and the year.")
            !isPhCode(enrolPrefixOf(f)) && enrolCouncilOf(f).isEmpty() -> fail("Please name the state bar council.")
            else -> { looking = true; scope.launch {
                ask(enrolFields(f, false, "")).onSuccess { applyRoll(it) }
                    .onFailure { if ((it as? CounselRefused)?.code == "bad_number") { looking = false; fail(it.message.orEmpty()) } else typeInstead() }
            } }
        }
        SUB_MATCH -> yes(f, nameLocked)
        else -> save()
    }
}

/** State Bar Code / Roll No. - Series / Year as one segmented field; the council beneath; "Saved as" last. A whole pasted number fills every box. */
@Composable
internal fun EnrolBlocksForm(f: MutableMap<String, String>, onChanged: () -> Unit) {
    val focus = LocalFocusManager.current
    val rollFocus = remember { FocusRequester() }; val seriesFocus = remember { FocusRequester() }; val yearFocus = remember { FocusRequester() }
    var wantSeries by remember { mutableStateOf(false) }
    var seriesOpen by remember { mutableStateOf(f["enrol_suffix"].orEmpty().isNotEmpty()) }
    fun set(k: String, v: String) { f[k] = v; onChanged() }
    LaunchedEffect(wantSeries) { if (wantSeries) { seriesFocus.requestFocus(); wantSeries = false } }
    /** True when [v] was a whole number: every box is filled from it. */
    fun pasted(v: String): Boolean {
        val p = v.takeIf { it.length > 4 && '/' in it }?.let { enrolPaste(it) } ?: return false
        enrolFill(f, "${p.prefix}/${p.number}${if (p.suffix.isNotEmpty()) "-" + p.suffix else ""}/${p.year}", f["state_bar_council"].orEmpty())
        seriesOpen = p.suffix.isNotEmpty(); onChanged(); focus.clearFocus(); return true
    }
    val code = f["enrol_code"].orEmpty()
    Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Labelled("State Bar Code", Modifier.width(112.dp)) { SegBox(code, { v -> if (!pasted(v)) { if ('/' in v) rollFocus.requestFocus(); set("enrol_code", codeOf(v)) } }, "P", Modifier.fillMaxWidth(), KeyboardType.Ascii, caps = true) }
        Text("/", color = Lex.colors.mutedForeground, modifier = Modifier.padding(bottom = 14.dp))
        Labelled("Roll No.", Modifier.weight(1f)) {
            SegBox(f["enrol_number"].orEmpty(), { v ->
                if (!pasted(v)) {
                    if ('-' in v) { seriesOpen = true; wantSeries = true } else if ('/' in v) yearFocus.requestFocus()
                    set("enrol_number", v.filter { it.isDigit() }.take(8))
                }
            }, "Roll No.", Modifier.fillMaxWidth().focusRequester(rollFocus), KeyboardType.Number)
        }
        if (seriesOpen) {
            Text("-", color = Lex.colors.mutedForeground, modifier = Modifier.padding(bottom = 14.dp))
            Labelled("Series", Modifier.width(96.dp)) { SegBox(f["enrol_suffix"].orEmpty(), { v -> if (!pasted(v)) { if ('/' in v) yearFocus.requestFocus(); set("enrol_suffix", seriesOf(v)) } }, "Series", Modifier.fillMaxWidth().focusRequester(seriesFocus), KeyboardType.Ascii, caps = true) }
        }
    }
    if (!seriesOpen) TextButton({ seriesOpen = true }, contentPadding = PaddingValues(0.dp)) { Text("Add Series", color = Lex.colors.foreground) }
    Spacer(Modifier.height(12.dp))
    if (code.isNotEmpty()) {
        if (isPhCode(code)) Text(COUNCIL_PH, color = Lex.colors.mutedForeground)
        else {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f)) { WizardTextField("State Bar Council", f["state_bar_council"].orEmpty(), { set("state_bar_council", it.take(80)) }, placeholder = "Bar Council of Delhi") }
                InfoTip("We do not know this code yet. Name the Bar Council that issued your enrolment number, as on your certificate.", label = "About State Bar Council")
            }
        }
        Spacer(Modifier.height(12.dp))
    }
    WizardLabel("Year")
    DigitBoxes(f["enrol_year"].orEmpty(), 4, { set("enrol_year", it) }, Modifier.focusRequester(yearFocus))
    Spacer(Modifier.height(12.dp))
    val k = enrolKeyOf(f)
    if (k.isNotEmpty()) Text("Saved as $k", color = Lex.colors.mutedForeground)
}

/** A small label above one box of the segmented field; the label is the box's own title, never a placeholder alone. */
@Composable
private fun Labelled(label: String, modifier: Modifier, content: @Composable () -> Unit) {
    Column(modifier) { WizardLabel(label); content(); Spacer(Modifier.height(6.dp)) }
}

@Composable
private fun SegBox(value: String, onChange: (String) -> Unit, placeholder: String, modifier: Modifier, keyboard: KeyboardType, caps: Boolean = false) {
    BasicTextField(
        value = value, onValueChange = onChange, singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = keyboard, capitalization = if (caps) KeyboardCapitalization.Characters else KeyboardCapitalization.None),
        textStyle = TextStyle(color = PrimaryText, fontFamily = Inter, fontSize = 18.sp),
        cursorBrush = SolidColor(PrimaryText),
        modifier = modifier,
        decorationBox = { inner ->
            Box(Modifier.height(52.dp).background(Surface1, RoundedCornerShape(8.dp)).border(1.dp, BorderStrong, RoundedCornerShape(8.dp)).padding(horizontal = 12.dp),
                contentAlignment = Alignment.CenterStart) {
                if (value.isEmpty()) Text(placeholder, color = TertiaryText, fontFamily = Inter, fontSize = 16.sp)
                inner()
            }
        },
    )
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
