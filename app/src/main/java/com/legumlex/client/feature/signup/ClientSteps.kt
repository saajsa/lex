package com.legumlex.client.feature.signup

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.legumlex.client.ahc.theme.Inter
import com.legumlex.client.feature.auth.BigButton
import com.legumlex.client.feature.auth.CodeBoxes
import com.legumlex.client.feature.auth.CodeLinks
import com.legumlex.client.feature.auth.DarkField
import com.legumlex.client.feature.auth.DocCard
import com.legumlex.client.feature.auth.DocState
import com.legumlex.client.feature.auth.DoneScreen
import com.legumlex.client.feature.auth.Duo
import com.legumlex.client.feature.auth.Entry
import com.legumlex.client.feature.auth.EntryHeadline
import com.legumlex.client.feature.auth.EntryMetrics
import com.legumlex.client.feature.auth.EntryStepLine
import com.legumlex.client.feature.auth.FieldShape
import com.legumlex.client.feature.auth.KEYBOARD_ROOM_DP
import com.legumlex.client.feature.auth.Labelled
import com.legumlex.client.feature.auth.Link
import com.legumlex.client.feature.auth.Pick
import com.legumlex.client.feature.auth.SHORT_SCREEN_DP
import com.legumlex.client.feature.auth.Said
import com.legumlex.client.feature.auth.Side
import com.legumlex.client.feature.auth.Slip
import com.legumlex.client.feature.auth.Step
import com.legumlex.client.feature.auth.Tick
import com.legumlex.client.feature.auth.Tight
import com.legumlex.client.feature.auth.entryBody
import com.legumlex.client.feature.auth.heightAboveKeyboard
import com.legumlex.client.feature.auth.localTenDigits
import com.legumlex.client.feature.counsel.shownPhone
import com.legumlex.client.ui.theme.Display

// REQ-158: the client sign up's screens inside the window's room. State and rules: ClientSignUp.

/** The first screen: the landing's headline, what is needed close under it (the counsel screen's measures), Google, then the spare room. */
@Composable
internal fun ClientIntroPage(vm: ClientSignUp, metrics: EntryMetrics, still: Boolean, lead: Boolean, waiting: Boolean, extra: String?, onGoogle: () -> Unit) {
    val screen = LocalConfiguration.current
    val tight = screen.screenHeightDp < 760 || screen.screenWidthDp <= 340
    val busy = vm.busy || waiting
    Column(Modifier.fillMaxSize().padding(top = 70.dp, bottom = 26.dp).verticalScroll(rememberScrollState())) {
        Spacer(Modifier.height(27.dp))
        EntryHeadline(Side.Client, metrics, still)
        Spacer(Modifier.height(if (tight) 24.dp else 60.dp))
        Column(Modifier.fillMaxWidth().padding(horizontal = metrics.gutter), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            if (vm.closed) Said(CLOSED_WORDS, Entry.Mute)
            else Column(Modifier.padding(bottom = if (tight) 6.dp else 16.dp), verticalArrangement = Arrangement.spacedBy(if (tight) 14.dp else 20.dp)) {
                listOf("Who is registering" to "Yourself, or a business", "Your documents" to "Read as they upload", "Your mobile" to "A code to confirm it")
                    .forEachIndexed { i, (a, b) ->
                        Row(Modifier.semantics(mergeDescendants = true) {}, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                            Text("0${i + 1}", Modifier.width(22.dp), color = Entry.Gold, fontFamily = Display, fontWeight = FontWeight.Bold, fontSize = 14.sp, lineHeight = 22.4.sp, style = Tight)
                            Column {
                                Text(a, color = Entry.Paper, fontFamily = Inter, fontSize = 16.sp, lineHeight = 24.sp, style = Tight)
                                Text(b, Modifier.padding(top = 1.dp), color = Entry.Dim, fontFamily = Inter, fontSize = 12.5.sp, lineHeight = 18.75.sp, style = Tight)
                            }
                        }
                    }
            }
            BigButton(
                if (busy) "Please wait" else if (vm.closed) "Correct a returned registration" else if (lead) "Continue" else "Continue with Google",
                !busy, google = !lead, onClick = onGoogle,
            )
            if (vm.closed && !lead) Text("For a registration we sent back to you: use the same Google account.", style = entryBody)
            if (vm.error.isNotBlank()) Said(vm.error, Entry.Error)
            if (extra != null) Said(extra, Entry.Error)
        }
    }
}

/** The screens after the first: the step line in the headline's place, the step, and the foot pinned to the room's bottom. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ClientRoom(vm: ClientSignUp, onBack: () -> Unit) {
    val m = EntryMetrics.of(LocalConfiguration.current.screenWidthDp, LocalDensity.current.fontScale)
    val keyboard = WindowInsets.isImeVisible
    val short = LocalConfiguration.current.screenHeightDp < SHORT_SCREEN_DP || (keyboard && heightAboveKeyboard() < KEYBOARD_ROOM_DP)
    Column(Modifier.fillMaxSize().padding(horizontal = m.gutter).padding(top = if (keyboard && short) 8.dp else if (short) 76.dp else 87.dp, bottom = if (keyboard) 10.dp else if (short) 30.dp else 44.dp)) {
        if (!short) {
            EntryStepLine(CLIENT_STEPS, vm.screen.step, onStep = { i -> clientNode(i, vm.reopened)?.let(vm::go) })
            Spacer(Modifier.height(29.dp))
        }
        when (vm.screen) {
            ClientScreen.Intro -> Unit
            ClientScreen.Who -> WhoScreen(vm, onBack)
            ClientScreen.Docs -> DocsScreen(vm, onBack)
            ClientScreen.Details -> DetailsScreen(vm, onBack)
            ClientScreen.Address -> AddressScreen(vm, onBack)
            ClientScreen.Mobile -> MobileScreen(vm, onBack)
            ClientScreen.Code -> CodeScreen(vm, onBack)
            ClientScreen.Confirm -> ConfirmScreen(vm, onBack)
            ClientScreen.Sent -> DoneScreen(if (vm.again) "Your registration was sent to the firm again." else "Your registration is with the firm.",
                sentLine(vm.signedEmail), "Continue to the app", vm::home)
            ClientScreen.Waiting -> DoneScreen("Your registration is with the firm.", WAITING_WORDS, "Continue to the app", vm::home)
            ClientScreen.Existing -> DoneScreen("You already have an account here.", "You are signed in with it.", "Continue", vm::home)
        }
    }
}

private val CardShape = RoundedCornerShape(16.dp)

@Composable
private fun KindCard(title: String, line: String, icon: ImageVector, on: Boolean, modifier: Modifier, narrow: Boolean, onClick: () -> Unit) = Column(
    modifier.heightIn(min = 132.dp).clip(CardShape).background(Entry.Room).border(1.dp, if (on) Entry.Gold else Entry.Line, CardShape)
        .clickable(role = Role.RadioButton, onClick = onClick).semantics(mergeDescendants = true) { selected = on }.padding(horizontal = if (narrow) 7.dp else 12.dp, vertical = 14.dp),
) {
    Image(icon, null, Modifier.size(32.dp))
    // From the icon down, so the three titles share one line whatever their lines under them take.
    Spacer(Modifier.height(21.dp))
    Text(title, color = Entry.Paper, fontFamily = Inter, fontWeight = FontWeight.Medium, fontSize = if (narrow) 12.sp else 14.5.sp, lineHeight = 20.sp, style = Tight, maxLines = 1)
    Text(line, color = Entry.Dim, fontFamily = Inter, fontSize = 11.sp, lineHeight = 15.5.sp, style = Tight)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ColumnScope.WhoScreen(vm: ClientSignUp, onBack: () -> Unit) {
    val kinds = kindsOf(vm.standing)
    val business = kinds.filter { isBusiness(it.first) }
    val t = vm.kind
    Step("Who is registering?", "You can change this later in the registration.", if (vm.standing == null) "Try Again" else "Continue", true, vm.busy, onBack,
        { if (vm.standing == null) vm.retry() else vm.continueKind() }, vm.error, vm.note,
        links = { Link("Use another Google account", !vm.busy, onClick = vm::otherAccount) }) {
        Row(Modifier.height(IntrinsicSize.Min).heightIn(min = 132.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val cell = Modifier.weight(1f).fillMaxHeight()
            // A narrow phone or large text: "Individual" keeps to its line.
            val narrow = LocalConfiguration.current.screenWidthDp <= 340 || LocalDensity.current.fontScale > 1.15f
            KindCard("Individual", "You live in India", Duo.person(Entry.Paper, Entry.Room, Entry.Ink, Entry.Gold), t == "individual", cell, narrow) { vm.pick("individual") }
            KindCard("NRI", "You live outside India", Duo.globe(Entry.Paper, Entry.Room, Entry.Gold), t == "nri", cell, narrow) { vm.pick("nri") }
            KindCard("Business", "A company, firm or trust", Duo.tower(Entry.Paper, Entry.Gold), isBusiness(t), cell, narrow) {
                if (!isBusiness(t)) business.firstOrNull()?.let { vm.pick(it.first) }
            }
        }
        if (isBusiness(t)) FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            business.forEach { (k, label) ->
                val on = k == t
                val shape = RoundedCornerShape(10.dp)
                Box(
                    Modifier.heightIn(min = 48.dp).padding(vertical = 4.dp).clip(shape).background(if (on) Entry.Paper else Color.Transparent)
                        .border(1.dp, if (on) Entry.Paper else Entry.Line, shape).clickable(role = Role.RadioButton) { vm.pick(k) }
                        .semantics { selected = on }.padding(horizontal = 11.dp),
                    contentAlignment = Alignment.Center,
                ) { Text(label, color = if (on) Entry.Ink else Entry.Mute, fontFamily = Inter, fontSize = 12.5.sp) }
            }
        }
        val needs = vm.standing?.needs?.get(t).orEmpty()
        if (needs.isNotEmpty()) Text(modifier = Modifier.padding(top = 4.dp), text = buildAnnotatedString {
            withStyle(SpanStyle(color = Entry.Dim)) { append("You will need ") }
            append(needs.joinToString(", "))
        }, color = Entry.Paper, fontFamily = Inter, fontSize = 13.sp, lineHeight = 19.5.sp)
    }
}

@Composable
private fun ColumnScope.DocsScreen(vm: ClientSignUp, onBack: () -> Unit) {
    val s = vm.standing
    val docs = s?.documents.orEmpty()
    val problems = docs.mapNotNull { it.problem }.joinToString(" ")
    Step("Your documents", "A clear photo or a PDF. We read each one as it uploads.", if (s == null) "Try Again" else "Continue",
        s == null || docsReady(s), vm.busy, onBack, { if (s == null) vm.retry() else vm.continueDocs() }, vm.error.ifBlank { problems }, vm.note) {
        val sent = s?.reviewNote.orEmpty()
        if (sent.isNotBlank()) Said("The firm wrote: $sent", Entry.Gold)
        docs.forEach { d ->
            val busyHere = vm.reading == d.type
            DocCard(
                d.label + if (d.required) "" else " · Optional",
                DocState(if (busyHere) "Reading" else docLine(d), done = !busyHere && docDone(d), bad = !busyHere && d.problem != null,
                    progress = if (busyHere) vm.progress else null),
                enabled = !vm.busy, onPicked = { vm.upload(d.type, it) }, onRemove = { vm.remove(d.type) }, tight = docs.size > 2,
            )
        }
    }
}

/** A reading the documents fix: shown, never typed over. */
@Composable
private fun Fixed(label: String, value: String, from: String, modifier: Modifier = Modifier, /** A full-width row carries the lock; a half row has no room. */ lock: Boolean = false) =
    Column(modifier.semantics(mergeDescendants = true) {}) {
        Text(label, color = Entry.Dim, fontFamily = Inter, fontSize = 12.sp, lineHeight = 16.sp, style = Tight)
        Row(
            Modifier.padding(top = 6.dp).fillMaxWidth().heightIn(min = 48.dp).background(Color(0xFF1A1918), FieldShape).border(1.dp, Entry.Line, FieldShape)
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(value, Modifier.weight(1f), color = Entry.Paper, fontFamily = Inter, fontSize = 13.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (lock) Image(Duo.lock(Entry.Dim, Entry.Dim), null, Modifier.size(15.dp))
        }
        Text(from, Modifier.padding(top = 4.dp), color = Entry.Gold, fontFamily = Inter, fontSize = 12.sp, lineHeight = 16.sp, style = Tight)
    }

@Composable
private fun Two(left: @Composable (Modifier) -> Unit, right: (@Composable (Modifier) -> Unit)?) =
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        left(Modifier.weight(1f))
        if (right != null) right(Modifier.weight(1f)) else Spacer(Modifier.weight(1f))
    }

@Composable
private fun Box1(vm: ClientSignUp, key: String, label: String, modifier: Modifier = Modifier.fillMaxWidth(), max: Int = 100,
                 type: KeyboardType = KeyboardType.Text, ime: ImeAction = ImeAction.Next, hint: String = "") =
    Labelled(label, vm.f[key].orEmpty(), { vm.f[key] = it.take(max); vm.error = "" }, hint, modifier, type, ime = ime)

@Composable
private fun ColumnScope.DetailsScreen(vm: ClientSignUp, onBack: () -> Unit) {
    val r = vm.review
    val t = r?.entityType ?: vm.kind
    Step("Check your details", "What your documents say is shown as read.", if (r == null) "Try Again" else "Continue", true, vm.busy, onBack, vm::continueDetails,
        vm.error, vm.note) {
        if (r == null) return@Step
        val v = r.values
        fun fixed(k: String) = lockKey(k) in r.locked
        fun read(k: String, label: String): @Composable (Modifier) -> Unit = { m -> Fixed(label, v[k].orEmpty(), lockedNote(r, k), m) }
        fun box(k: String, label: String, max: Int = 60): @Composable (Modifier) -> Unit = { m -> Box1(vm, k, label, m, max) }
        fun name(k: String, own: String, contact: String) = if (isPerson(t) && fixed(k)) read(k, own) else box(k, if (isPerson(t)) own else contact)
        val company: (@Composable (Modifier) -> Unit)? = if (!isBusiness(t)) null else if (fixed("company")) read("company", "Registered name") else box("company", "Registered name", 191)
        val gstin = if (t == "proprietorship" && "gstin" in r.locked) read("gstin", "GSTIN") else null
        if (company != null) { if (gstin != null) Two(company, gstin) else if (fixed("company")) Fixed("Registered name", v["company"].orEmpty(), lockedNote(r, "company"), Modifier.fillMaxWidth(), lock = true) else company(Modifier.fillMaxWidth()) }
        Two(name("firstname", "First name", "Contact first name"), name("lastname", "Last name", "Contact last name"))
        val id: (@Composable (Modifier) -> Unit)? = when {
            t == "individual" || t == "proprietorship" -> v["aadhaar"]?.takeIf { it.isNotBlank() }?.let { n -> { m -> Fixed("Aadhaar", n, "Last four digits only", m) } }
            t == "nri" -> read("passport", "Passport")
            "gstin" in r.locked -> read("gstin", "GSTIN")
            else -> null
        }
        Two(read("pan", "PAN"), id)
        if (t == "nri") { if (fixed("nationality")) Fixed("Nationality", v["nationality"].orEmpty(), lockedNote(r, "nationality"), Modifier.fillMaxWidth(), lock = true) else Box1(vm, "nationality", "Nationality", max = 60, hint = "Indian") }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Something wrong? ", color = Entry.Dim, fontFamily = Inter, fontSize = 13.sp)
            Link("Upload a clearer copy", !vm.busy) { vm.go(ClientScreen.Docs) }
        }
    }
}

@Composable
private fun ColumnScope.AddressScreen(vm: ClientSignUp, onBack: () -> Unit) {
    val r = vm.review
    val t = r?.entityType ?: vm.kind
    val nri = t == "nri"
    Step(if (isBusiness(t)) "Registered address" else "Your address", if (nri) "Where you live now, abroad." else "Filled from your documents. Correct anything that has changed.",
        if (r == null) "Try Again" else "Continue", true, vm.busy, onBack, vm::continueAddress, vm.error, vm.note) {
        Box1(vm, "address", "Address", max = 500)
        Two({ m -> Box1(vm, "city", "City", m) }, { m ->
            if (nri) Box1(vm, "zip", "Postal code", m, 20, ime = ImeAction.Next)
            else Labelled("PIN code", vm.f["zip"].orEmpty(), { vm.f["zip"] = it.filter(Char::isDigit).take(6); vm.error = "" }, "", m, KeyboardType.Number, ime = ImeAction.Next)
        })
        if (nri) {
            Box1(vm, "state", "State or province")
            val countries = r?.countries.orEmpty()
            Pick("Country you live in", countries.firstOrNull { it.first.toString() == vm.f["country"] }?.second.orEmpty(), countries.map { it.second },
                "Choose your country", Modifier.fillMaxWidth()) { name -> vm.f["country"] = countries.first { it.second == name }.first.toString(); vm.error = "" }
        } else Box1(vm, "state", "State", ime = ImeAction.Done)
    }
}

@Composable
private fun ColumnScope.MobileScreen(vm: ClientSignUp, onBack: () -> Unit) {
    val verified = vm.verified
    val nri = vm.kind == "nri"
    val focus = remember { vm.f["phonenumber"].isNullOrEmpty() }
    when {
        vm.review?.codes == false -> Step("Your mobile", "", "Continue", false, vm.busy, onBack, {}, vm.error, vm.note) { Said(CODES_OFF, Entry.Mute) }
        verified != null -> Step("Your mobile", "Confirmed.", "Continue", true, vm.busy, onBack, { vm.go(ClientScreen.Confirm) }, vm.error, vm.note,
            links = { Link("Change number", onClick = vm::changeNumber) }) {
            Said("${shownPhone(verified)} is confirmed.", Entry.Paper)
        }
        else -> Step("Your mobile", if (nri) "With its country code, like +44. We send a code to confirm it." else "We send a code to confirm it. You can sign in with it too.",
            "Send me a code", true, vm.busy, onBack, vm::sendCode, vm.error, vm.note) {
            DarkField(
                vm.f["phonenumber"].orEmpty(),
                { vm.f["phonenumber"] = if (nri) it.filter { c -> c.isDigit() || c == '+' || c == ' ' }.take(20) else localTenDigits(it); vm.error = "" },
                if (nri) "+44 7700 900123" else "Mobile number", !vm.busy,
                lead = {
                    Image(Duo.mobile(Entry.Mute, Entry.Room, Entry.Ink, Entry.Gold), null, Modifier.size(25.dp))
                    if (!nri) Text("+91", color = Entry.Mute, fontFamily = Inter, fontSize = 16.sp)
                },
                type = KeyboardType.Phone, ime = ImeAction.Send, onIme = vm::sendCode, focus = focus, name = "Mobile number",
            )
        }
    }
}

@Composable
private fun ColumnScope.CodeScreen(vm: ClientSignUp, onBack: () -> Unit) {
    Step("Enter the code", if (vm.sentTo.isNotBlank()) "Six digits, sent to ${vm.sentTo}." else "Six digits.", "Confirm", true, vm.busy, onBack, vm::confirmCode,
        vm.error, vm.note, links = { CodeLinks(vm.smsIn, vm.resendIn, vm.busy, vm::sms, vm::newCode) }) {
        CodeBoxes(vm.code, !vm.busy, vm.sentTo) { vm.code = it; vm.error = "" }
    }
}

@Composable
private fun ColumnScope.ConfirmScreen(vm: ClientSignUp, onBack: () -> Unit) {
    val r = vm.review
    val t = r?.entityType ?: vm.kind
    val f = vm.f
    Step("One last look", if (vm.reopened) "Then we send it to the firm again." else "Then we send your registration to the firm.",
        if (r == null) "Try Again" else if (vm.reopened) "Send Again" else "Send my registration", r == null || vm.terms, vm.busy, onBack, vm::submit, vm.error, vm.note) {
        if (r == null) return@Step
        Slip(listOf(
            "Name" to if (isBusiness(t)) f["company"].orEmpty() else listOf(f["firstname"], f["lastname"]).joinToString(" ") { it.orEmpty() },
            "Account" to (kindsOf(vm.standing).firstOrNull { it.first == t }?.second ?: t),
            "Documents" to "${docsRead(vm.standing)} read",
            "Mobile" to if (vm.keepMobile) "On record" else shownPhone(vm.verified.orEmpty()),
        ))
        Tick(r.consent, vm.terms) { vm.terms = it }
    }
}
