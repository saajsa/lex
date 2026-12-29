package com.legumlex.client.feature.counsel

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.legumlex.client.ahc.theme.Inter
import com.legumlex.client.feature.auth.BigButton
import com.legumlex.client.feature.auth.DocCard
import com.legumlex.client.feature.auth.DocState
import com.legumlex.client.feature.auth.DoneScreen
import com.legumlex.client.feature.auth.EntryHeadline
import com.legumlex.client.feature.auth.Labelled
import com.legumlex.client.feature.auth.Pick
import com.legumlex.client.feature.auth.Said
import com.legumlex.client.feature.auth.Side
import com.legumlex.client.feature.auth.Slip
import com.legumlex.client.feature.auth.Step
import com.legumlex.client.feature.auth.Tight
import com.legumlex.client.feature.auth.CodeBoxes
import com.legumlex.client.feature.auth.DarkField
import com.legumlex.client.feature.auth.Duo
import com.legumlex.client.feature.auth.Entry
import com.legumlex.client.feature.auth.EntryFoot
import com.legumlex.client.feature.auth.EntryMetrics
import com.legumlex.client.feature.auth.EntryStepLine
import com.legumlex.client.feature.auth.FieldShape
import com.legumlex.client.feature.auth.Lines
import com.legumlex.client.feature.auth.Link
import com.legumlex.client.feature.auth.SHORT_SCREEN_DP
import com.legumlex.client.feature.auth.KEYBOARD_ROOM_DP
import com.legumlex.client.feature.auth.heightAboveKeyboard
import com.legumlex.client.feature.auth.entryBody
import com.legumlex.client.feature.auth.localTenDigits
import com.legumlex.client.ui.theme.Display

// REQ-158: the counsel sign up's screens inside the window's room. State and rules: CounselSignUp.

private val SlipShape = RoundedCornerShape(16.dp)

/** The first screen: the landing's headline, what is needed close under it at the mockup's measures, the way in, then the spare room. */
@Composable
internal fun CounselIntroPage(
    vm: CounselSignUp, metrics: EntryMetrics, still: Boolean, closed: Boolean, lead: Boolean, waiting: Boolean, extra: String?,
    onGoogle: () -> Unit, onSignIn: () -> Unit, onClientAccount: () -> Unit,
) {
    // Only a short or narrow screen draws the list closer.
    val screen = LocalConfiguration.current
    val tight = screen.screenHeightDp < 760 || screen.screenWidthDp <= 340
    Column(Modifier.fillMaxSize().padding(top = 70.dp, bottom = 26.dp).verticalScroll(rememberScrollState())) {
        Spacer(Modifier.height(27.dp))
        EntryHeadline(Side.Counsel, metrics, still)
        Spacer(Modifier.height(if (tight) 24.dp else 60.dp))
        Box(Modifier.padding(horizontal = metrics.gutter)) { CounselIntro(vm, closed, lead, waiting, tight, onGoogle, onSignIn, onClientAccount) }
        if (extra != null) Said(extra, Entry.Error, Modifier.padding(horizontal = metrics.gutter, vertical = 12.dp))
    }
}

@Composable
private fun CounselIntro(vm: CounselSignUp, closed: Boolean, lead: Boolean, waiting: Boolean, tight: Boolean, onGoogle: () -> Unit, onSignIn: () -> Unit, onClientAccount: () -> Unit) {
    val t = vm.triage
    val way = introWay(t?.outcome.orEmpty())
    val busy = vm.busy || waiting
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        if (closed) Said("Opening an account is not available just now. Please write to the firm, and it will help you.", Entry.Mute)
        else if (t == null) Column(Modifier.padding(bottom = if (tight) 6.dp else 16.dp), verticalArrangement = Arrangement.spacedBy(if (tight) 14.dp else 20.dp)) {
            listOf("Your enrolment number" to "We look for you on the roll", "Your mobile" to "A code to confirm it",
                "Bar Council certificate" to "Later, to verify your account").forEachIndexed { i, (a, b) ->
                Row(Modifier.semantics(mergeDescendants = true) {}, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    Text("0${i + 1}", Modifier.width(22.dp), color = Entry.Gold, fontFamily = Display, fontWeight = FontWeight.Bold, fontSize = 14.sp, lineHeight = 22.4.sp, style = Tight)
                    Column {
                        Text(a, color = Entry.Paper, fontFamily = Inter, fontSize = 16.sp, lineHeight = 24.sp, style = Tight)
                        Text(b, Modifier.padding(top = 1.dp), color = Entry.Dim, fontFamily = Inter, fontSize = 12.5.sp, lineHeight = 18.75.sp, style = Tight)
                    }
                }
            }
        }
        // The server's words for an outcome that cannot start, and the firm's note on a returned one.
        if (t != null && t.message.isNotBlank()) Said(t.message, Entry.Paper)
        if (way == IntroWay.Resubmit && t!!.note.isNotBlank()) Said(t.note, Entry.Gold)
        when {
            way == IntroWay.Resubmit -> BigButton(if (busy) "Please wait" else "Fix And Resubmit", !busy, google = false, onClick = vm::resubmit)
            way == IntroWay.ClientFirst -> BigButton("Open Your Client Account", !busy, google = false) { vm.keepSignIn(); onClientAccount() }
            else -> BigButton(
                if (busy) "Please wait" else if (closed) "Correct a returned registration" else if (lead) "Continue" else "Continue with Google",
                !busy, google = !lead, onClick = onGoogle,
            )
        }
        if (closed && !lead) Text("For a registration we sent back to you: use the same Google account.", style = entryBody)
        if (vm.error.isNotBlank()) Said(vm.error, Entry.Error)
        if (way == IntroWay.SignIn) Link("Sign in", modifier = Modifier.fillMaxWidth(), onClick = onSignIn)
    }
}

/**
 * The screens after the first: the step line in the headline's place, the step (it scrolls in the middle), and the foot
 * pinned to the room's bottom, so it rides above the keyboard.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun CounselRoom(vm: CounselSignUp, onBack: () -> Unit, onSignIn: () -> Unit, onClientAccount: () -> Unit) {
    val m = EntryMetrics.of(LocalConfiguration.current.screenWidthDp, LocalDensity.current.fontScale)
    val keyboard = WindowInsets.isImeVisible
    // Landscape, or a small phone's keyboard: no room for the step line.
    val short = LocalConfiguration.current.screenHeightDp < SHORT_SCREEN_DP || (keyboard && heightAboveKeyboard() < KEYBOARD_ROOM_DP)
    Column(Modifier.fillMaxSize().padding(horizontal = m.gutter).padding(top = if (keyboard && short) 8.dp else if (short) 76.dp else 87.dp, bottom = if (keyboard) 10.dp else 30.dp)) {
        // Landscape has no room for the step line: the step's title says where you are.
        if (!short) {
            EntryStepLine(COUNSEL_STEPS, vm.screen.step, onStep = { i -> counselNode(i)?.let(vm::go) })
            Spacer(Modifier.height(29.dp))
        }
        when (vm.screen) {
            CounselScreen.Intro -> Unit
            CounselScreen.Enrol -> EnrolScreen(vm, onBack)
            CounselScreen.Practice -> PracticeScreen(vm, onBack)
            CounselScreen.Mobile -> MobileScreen(vm, onBack)
            CounselScreen.Code -> CodeScreen(vm, onBack)
            CounselScreen.Confirm -> ConfirmScreen(vm, onBack, onSignIn, onClientAccount)
            CounselScreen.Welcome -> DoneScreen("Your workspace is open.", "Add your Bar Council certificate now, or later, to verify your account.",
                "Verify now", vm::verifyNow, "Later", vm::home)
            CounselScreen.Verify -> VerifyScreen(vm, onBack)
            CounselScreen.Sent -> DoneScreen("Your certificate is with our reviewers.", "Your account is verified once it is checked.", "Go to my workspace", vm::home)
            CounselScreen.Client -> DoneScreen("You already have an account here.",
                "You are signed in with it. To add a Counsel workspace to this account, open Profile and choose Add Counsel Workspace.", "Continue", vm::home)
        }
    }
}

@Composable
private fun ColumnScope.EnrolScreen(vm: CounselSignUp, onBack: () -> Unit) {
    val r = vm.review
    val f = vm.f
    val locked = r?.numberLocked == true
    var series by remember { mutableStateOf(false) }
    val code = f["enrol_code"].orEmpty()
    fun typed(key: String, v: String, clean: String) {
        // A whole number pasted into any box fills every box.
        val p = v.takeIf { it.length > 4 && '/' in it }?.let(::enrolPaste)
        if (p != null) enrolFill(f, "${p.prefix}/${p.number}${if (p.suffix.isNotEmpty()) "-" + p.suffix else ""}/${p.year}", f["state_bar_council"].orEmpty())
        else f[key] = clean
        vm.numberChanged()
    }
    val hit = vm.hit
    // The first empty box as the step opened takes the cursor.
    val first = remember { if (code.isEmpty()) 0 else if (f["enrol_number"].isNullOrEmpty()) 1 else if (f["enrol_year"].isNullOrEmpty()) 2 else -1 }
    Step("Your enrolment", "As it stands on your Bar Council card.",
        if (r == null) "Try Again" else if (locked) "Continue" else if (hit != null) "Yes, this is me" else "Find me", true, vm.busy, onBack, vm::enrolNext, vm.error, vm.note,
        links = {
            if (hit != null) Link("Not me", !vm.busy, onClick = vm::notMe)
            Link("Use another Google account", !vm.busy, onClick = vm::otherAccount)
        }) {
        val sent = vm.standing?.onb?.reviewNote.orEmpty()
        if (sent.isNotBlank()) Said("The firm asked for a correction: $sent", Entry.Gold)
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Labelled("State code", code, { typed("enrol_code", it, codeOf(it)) }, "PH", Modifier.weight(1f), capitals = true, readOnly = locked, focus = first == 0)
            Labelled("Roll no.", f["enrol_number"].orEmpty(), { typed("enrol_number", it, it.filter(Char::isDigit).take(8)) }, "1234", Modifier.weight(1f),
                KeyboardType.Number, readOnly = locked, focus = first == 1)
            Labelled("Year", f["enrol_year"].orEmpty(), { typed("enrol_year", it, it.filter(Char::isDigit).take(4)) }, "2019", Modifier.weight(1f),
                KeyboardType.Number, readOnly = locked, ime = ImeAction.Done, focus = first == 2)
        }
        if (series || f["enrol_suffix"].orEmpty().isNotEmpty()) Labelled("Series", f["enrol_suffix"].orEmpty(), { typed("enrol_suffix", it, seriesOf(it)) }, "A",
            Modifier.fillMaxWidth(), capitals = true, readOnly = locked)
        else if (!locked) Link("Add series") { series = true }
        if (code.isNotEmpty() && !isPhCode(code)) Labelled("State Bar Council", f["state_bar_council"].orEmpty(),
            { f["state_bar_council"] = it.take(80) }, "Bar Council of Delhi", Modifier.fillMaxWidth())
        if (hit != null) {
            Row(
                Modifier.fillMaxWidth().clip(SlipShape).background(Entry.Room).border(1.dp, Entry.Line, SlipShape).padding(16.dp)
                    .semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Image(Duo.person(Entry.Paper, Entry.Room, Entry.Ink, Entry.Gold), null, Modifier.size(34.dp))
                Column {
                    Text(hit.name, color = Entry.Paper, fontFamily = Inter, fontWeight = FontWeight.Medium, fontSize = 15.sp)
                    Text(listOf(hit.station, hit.district).filter { it.isNotBlank() }.joinToString(", ") + " · Is this you?", color = Entry.Dim, fontFamily = Inter, fontSize = 13.sp)
                }
            }
        }
    }
}

@Composable
private fun ColumnScope.PracticeScreen(vm: CounselSignUp, onBack: () -> Unit) {
    val r = vm.review
    val f = vm.f
    val station = f["station"].orEmpty()
    val sub = if (vm.choice == "yes" && station.isNotBlank()) "From the Bar Council list: $station." else vm.said.ifBlank { "So we follow the right courts for you." }
    val focus = remember { f["full_name"].isNullOrEmpty() }
    Step("Where you practise", sub, if (r == null) "Try Again" else "Continue", true, vm.busy, onBack, vm::savePractice, vm.error, vm.note) {
        Labelled("Full name", f["full_name"].orEmpty(), { f["full_name"] = it.take(120) }, "Full name", Modifier.fillMaxWidth(), readOnly = r?.nameLocked == true, focus = focus)
        Pick("State", f["state"].orEmpty(), r?.states.orEmpty(), "Choose a state", Modifier.fillMaxWidth()) { f["state"] = it; f["district"] = "" }
        val districts = r?.districts?.get(f["state"].orEmpty()).orEmpty()
        if (districts.isNotEmpty()) Pick("District", districtFor(r, f["state"].orEmpty(), f["district"].orEmpty()), districts, "Choose a district", Modifier.fillMaxWidth()) { f["district"] = it }
        Labelled("PAN, if you like", f["pan_number"].orEmpty(), { f["pan_number"] = it.uppercase().take(10) }, "ABCDE1234F", Modifier.fillMaxWidth(),
            capitals = true, readOnly = r?.panLocked == true, ime = ImeAction.Done)
    }
}

@Composable
private fun ColumnScope.MobileScreen(vm: CounselSignUp, onBack: () -> Unit) {
    val verified = vm.verified
    val focus = remember { vm.f["phonenumber"].isNullOrEmpty() }
    when {
        !vm.codes -> Step("Your mobile", "", "Continue", false, vm.busy, onBack, {}, vm.error, vm.note) {
            Said("Mobile numbers cannot be confirmed just now, so your registration cannot be completed yet. Everything you have given is saved; please try again a little later.", Entry.Mute)
        }
        verified != null -> Step("Your mobile", "Confirmed.", "Continue", true, vm.busy, onBack, { vm.go(CounselScreen.Confirm) }, vm.error, vm.note,
            links = { Link("Change number", onClick = vm::changeNumber) }) {
            Said("${shownPhone(verified)} is confirmed.", Entry.Paper)
        }
        else -> Step("Your mobile", "We send a code to confirm it. You can sign in with it too.", "Send me a code", true, vm.busy, onBack, vm::sendCode, vm.error, vm.note) {
            DarkField(
                vm.f["phonenumber"].orEmpty(), { vm.f["phonenumber"] = localTenDigits(it); vm.error = "" }, "Mobile number", !vm.busy,
                lead = {
                    Image(Duo.mobile(Entry.Mute, Entry.Room, Entry.Ink, Entry.Gold), null, Modifier.size(25.dp))
                    Text("+91", color = Entry.Mute, fontFamily = Inter, fontSize = 16.sp)
                },
                type = KeyboardType.Phone, ime = ImeAction.Send, onIme = vm::sendCode, focus = focus,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ColumnScope.CodeScreen(vm: CounselSignUp, onBack: () -> Unit) {
    Step("Enter the code", if (vm.sentTo.isNotBlank()) "Six digits, sent to ${vm.sentTo}." else "Six digits.", "Confirm", true, vm.busy, onBack, vm::confirmCode, vm.error, vm.note,
        links = {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(20.dp, Alignment.CenterHorizontally)) {
                if (vm.smsIn == 0) Link("Send by SMS instead", !vm.busy, onClick = vm::sms)
                Link(
                    if (vm.resendIn > 0) "Send a new code in %d:%02d".format(vm.resendIn / 60, vm.resendIn % 60) else "Send a new code",
                    vm.resendIn == 0 && !vm.busy, onClick = vm::newCode,
                )
            }
        }) {
        CodeBoxes(vm.code, !vm.busy, vm.sentTo) { vm.code = it; vm.error = "" }
    }
}

@Composable
private fun ColumnScope.ConfirmScreen(vm: CounselSignUp, onBack: () -> Unit, onSignIn: () -> Unit, onClientAccount: () -> Unit) {
    val f = vm.f
    Step("One last look", vm.opens.ifBlank { "Your workspace opens as soon as you send this." }, if (vm.standing?.onb?.reopened == true) "Send Again" else "Open my workspace",
        vm.terms, vm.busy, onBack, vm::submit, vm.error, vm.note) {
        Slip(listOf(
            "Name" to f["full_name"].orEmpty(), "Enrolment" to enrolKeyOf(f),
            "Practises in" to listOf(districtFor(vm.review, f["state"].orEmpty(), f["district"].orEmpty()), f["state"].orEmpty()).filter { it.isNotBlank() }.joinToString(", "),
            "Mobile" to shownPhone(vm.verified.orEmpty()),
        ))
        Row(
            Modifier.fillMaxWidth().heightIn(min = 48.dp).toggleable(vm.terms, role = Role.Checkbox) { vm.terms = it },
            horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically,
        ) {
            val box = RoundedCornerShape(7.dp)
            Box(Modifier.size(22.dp).clip(box).background(if (vm.terms) Entry.Gold else Color.Transparent).border(1.dp, if (vm.terms) Entry.Gold else Color(0xFF4A4841), box), Alignment.Center) {
                if (vm.terms) Image(Lines.check(Entry.Ink), null, Modifier.size(15.dp))
            }
            Text("I confirm that the details and the documents are mine and are true.", Modifier.weight(1f), style = entryBody)
        }
        when (vm.way) {
            RefusalWay.SignIn -> Link("Sign In To Your Account", !vm.busy, onClick = onSignIn)
            RefusalWay.ClientFirst -> Link("Open Your Client Account", !vm.busy) { vm.keepSignIn(); onClientAccount() }
            RefusalWay.None -> Unit
        }
    }
}

@Composable
private fun ColumnScope.VerifyScreen(vm: CounselSignUp, onBack: () -> Unit) {
    val v = vm.cert
    val doc = vm.doc
    val good = doc?.uploaded == true && doc.problem == null
    val pan = vm.f["pan_number"].orEmpty()
    val ready = v != null && (good || (v.certificate && !v.pan && pan.isNotBlank()))
    val focus = remember(v != null) { v != null && !v.pan && pan.isEmpty() }
    Step(v?.title ?: "Verify your account", v?.message ?: "Your Bar Council certificate and your PAN.",
        if (v?.state == STATE_IN_REVIEW) "Send the new certificate" else "Send for review", ready, vm.busy, onBack, vm::send, vm.error, vm.note,
        links = if (v?.certificate == true && doc == null) {
            { Link("Take it back", !vm.busy, onClick = vm::removeCert) }
        } else null) {
        if (v == null) return@Step
        DocCard(
            "Bar Council certificate",
            DocState(
                line = when {
                    vm.progress != null -> "Reading"
                    good -> if (doc?.read == true) "Read" else "Saved"
                    doc?.problem != null -> doc.problem
                    v.certificate -> "On file. Add one to replace it."
                    else -> "Scan, photo or PDF"
                },
                done = good, bad = doc?.problem != null, progress = vm.progress,
            ),
            enabled = !vm.busy, onPicked = vm::upload, onRemove = vm::removeCert,
        )
        if (good && doc!!.fields.isNotEmpty()) Slip(doc.fields)
        if (v.pan) { if (v.panShown.isNotEmpty()) Said("PAN on file: ${v.panShown}", Entry.Mute) }
        else Labelled("Your PAN, needed to verify", pan, { vm.f["pan_number"] = it.uppercase().take(10); vm.error = "" }, "ABCDE1234F", Modifier.fillMaxWidth(),
            capitals = true, ime = ImeAction.Done, focus = focus)
    }
}
