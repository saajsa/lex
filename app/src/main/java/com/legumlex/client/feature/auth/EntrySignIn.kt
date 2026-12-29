package com.legumlex.client.feature.auth

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.legumlex.client.R
import com.legumlex.client.ahc.theme.Inter
import com.legumlex.client.feature.board.Cormorant
import com.legumlex.client.ui.theme.Display
import kotlinx.coroutines.delay

// REQ-158: Sign In inside the window: the logos, then the boxes, with the badge back to the logos. The rules are the server's.

internal val FieldShape = RoundedCornerShape(12.dp)
internal val entryBody = TextStyle(fontFamily = Inter, fontSize = 13.sp, lineHeight = 19.sp, color = Entry.Mute)

/** The block in the room: title, the step's own content, then any error. It scrolls when the screen is too short for it. */
@Composable
internal fun EntrySignIn(
    step: EntryStep,
    side: Side,
    ways: List<Way>,
    vm: LoginViewModel,
    mobile: MobileState,
    busy: Boolean,
    error: String?,
    /** Credential Manager is open or its token is being checked. */
    google: Boolean,
    onWay: (Way) -> Unit,
    onLogos: () -> Unit,
    still: Boolean,
    modifier: Modifier = Modifier,
) {
    BoxWithConstraints(modifier) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).heightIn(min = maxHeight).padding(horizontal = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
        ) {
            Text(
                if (step == EntryStep.SignUp) "Sign up" else "Sign in", Modifier.semantics { heading() },
                fontFamily = Cormorant, fontWeight = FontWeight.Medium, fontSize = 38.sp, lineHeight = 40.sp, color = Entry.Paper,
            )
            Spacer(Modifier.height(32.dp))
            AnimatedContent(
                targetState = if (google && busy) "google" else if (step == EntryStep.Mobile && mobile.ref != null) "code" else step.name,
                transitionSpec = {
                    (fadeIn(tween(if (still) 0 else 450, if (still) 0 else 160)) + slideInVertically(tween(if (still) 0 else 600, if (still) 0 else 160, Entry.Ease)) { if (still) 0 else 66 })
                        .togetherWith(fadeOut(tween(if (still) 0 else 220)))
                },
                label = "seat",
            ) { view ->
                Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    when (view) {
                        "google" -> Waiting()
                        EntryStep.Ways.name -> Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(
                            // Three tiles do not fit 24dp apart on a 320dp phone.
                            if (androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp <= 340) 12.dp else 24.dp, Alignment.CenterHorizontally)) {
                            ways.forEach { w -> WayTile(w) { onWay(w) } }
                        }
                        // Steps B and C put the client's registration here.
                        EntryStep.SignUp.name -> {
                            Text("Start with your Google account.", style = entryBody, textAlign = TextAlign.Center)
                            BigButton("Continue with Google", !busy) { onWay(Way.Google) }
                        }
                        EntryStep.Mobile.name -> NumberStep(vm, mobile, busy)
                        "code" -> CodeStep(vm, mobile, busy)
                        EntryStep.Email.name -> EmailStep(vm, busy)
                    }
                    if ((view == EntryStep.Mobile.name || view == "code" || view == EntryStep.Email.name) && ways.size > 1) {
                        // The web's badge: the other logos, never the email one.
                        Badge(ways.filter { it != Way.Email && !(view != EntryStep.Email.name && it == Way.Mobile) }, onLogos)
                    }
                }
            }
            if (error != null) {
                Spacer(Modifier.height(16.dp))
                Text(error, Modifier.semantics { liveRegion = LiveRegionMode.Polite }, style = entryBody.copy(color = Entry.Error), textAlign = TextAlign.Center)
            }
        }
    }
}

private fun wayIcon(w: Way): ImageVector? = when (w) {
    Way.Google -> null
    Way.Mobile -> Duo.mobile(Entry.Ink, Entry.Paper, Entry.Ink, Entry.Gold)
    Way.Email -> Duo.emailLock(Entry.Ink, Entry.Paper, Entry.Ink, Entry.Gold)
}

@Composable
private fun WayMark(w: Way, size: androidx.compose.ui.unit.Dp, google: androidx.compose.ui.unit.Dp) {
    val v = wayIcon(w)
    if (v == null) Image(painterResource(R.drawable.ic_google_g), null, Modifier.size(google)) else Image(v, null, Modifier.size(size))
}

@Composable
private fun WayTile(w: Way, onClick: () -> Unit) = Box(
    Modifier.size(76.dp).clip(RoundedCornerShape(22.dp)).background(Entry.Paper)
        .clickable(role = Role.Button, onClick = onClick).semantics { contentDescription = w.label },
    contentAlignment = Alignment.Center,
) { WayMark(w, 38.dp, 31.dp) }

/** "Choose another way": the swap arrows and the other logos. */
@Composable
private fun Badge(others: List<Way>, onClick: () -> Unit) = Row(
    Modifier.padding(top = 8.dp).heightIn(min = 48.dp).clip(FieldShape).border(1.dp, Entry.Line, FieldShape)
        .clickable(role = Role.Button, onClick = onClick).semantics { contentDescription = "Choose another way" }.padding(start = 14.dp, end = 8.dp),
    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
) {
    Image(Lines.swap(Entry.Mute), null, Modifier.padding(end = 4.dp).size(16.dp))
    others.forEach { w ->
        Box(Modifier.size(26.dp).background(Entry.Paper, RoundedCornerShape(7.dp)), contentAlignment = Alignment.Center) { WayMark(w, 19.dp, 15.dp) }
    }
}

@Composable
private fun Waiting() {
    val still = com.legumlex.client.feature.board.rememberReducedMotion()
    val t by rememberInfiniteTransition(label = "wait").animateFloat(0f, 1f, infiniteRepeatable(tween(1700), RepeatMode.Restart), label = "ring")
    Box(Modifier.padding(12.dp).semantics { contentDescription = "Signing in"; liveRegion = LiveRegionMode.Polite }, contentAlignment = Alignment.Center) {
        androidx.compose.foundation.Canvas(Modifier.size(114.dp)) {
            if (still) return@Canvas
            val s = size.width * (.92f + .3f * t)
            drawRoundRect(Entry.Gold, androidx.compose.ui.geometry.Offset((size.width - s) / 2, (size.height - s) / 2), androidx.compose.ui.geometry.Size(s, s),
                androidx.compose.ui.geometry.CornerRadius(36.dp.toPx()), alpha = .9f * (1 - t), style = Stroke(1.5.dp.toPx()))
        }
        Box(Modifier.size(96.dp).background(Entry.Paper, RoundedCornerShape(28.dp)), contentAlignment = Alignment.Center) {
            Image(painterResource(R.drawable.ic_google_g), null, Modifier.size(50.dp))
        }
    }
}

@Composable
internal fun BigButton(text: String, enabled: Boolean, google: Boolean = true, onClick: () -> Unit) = Row(
    Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(FieldShape).background(Entry.Paper).clickable(enabled = enabled, role = Role.Button, onClick = onClick),
    horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically,
) {
    if (google) Image(painterResource(R.drawable.ic_google_g), null, Modifier.size(20.dp))
    Text(text, color = Entry.Ink, fontFamily = Inter, fontWeight = FontWeight.Medium, fontSize = 15.sp)
}

/** Whether a step may take the cursor (and raise the keyboard) as it opens: not with TalkBack, nor on a short screen. */
@Composable
internal fun opensKeyboard(): Boolean {
    val access = LocalContext.current.getSystemService(android.content.Context.ACCESSIBILITY_SERVICE) as android.view.accessibility.AccessibilityManager
    return !access.isTouchExplorationEnabled && androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp >= SHORT_SCREEN_DP
}

/** A field on the dark room: gold edge when it has the cursor. */
@Composable
internal fun DarkField(
    value: String, onValue: (String) -> Unit, hint: String, enabled: Boolean, lead: (@Composable () -> Unit)?,
    type: KeyboardType, ime: ImeAction, onIme: () -> Unit, focus: Boolean = false, hidden: Boolean = false,
    /** What TalkBack calls the box; the hint is only drawn. */
    name: String = hint, capitals: Boolean = false, readOnly: Boolean = false, modifier: Modifier = Modifier,
    end: @Composable () -> Unit = {},
) {
    var focused by remember { mutableStateOf(false) }
    val requester = remember { FocusRequester() }
    // As on the web: the first box takes the cursor once it has arrived.
    if (focus && opensKeyboard()) LaunchedEffect(Unit) { delay(420); runCatching { requester.requestFocus() } }
    BasicTextField(
        value, onValue, enabled = enabled, readOnly = readOnly, singleLine = true,
        textStyle = TextStyle(fontFamily = Inter, fontSize = 16.sp, color = Entry.Paper), cursorBrush = SolidColor(Entry.Paper),
        keyboardOptions = KeyboardOptions(keyboardType = type, imeAction = ime, capitalization = if (capitals) KeyboardCapitalization.Characters else KeyboardCapitalization.None),
        keyboardActions = KeyboardActions(onDone = { onIme() }, onSend = { onIme() }, onNext = { defaultKeyboardAction(ImeAction.Next) }),
        visualTransformation = if (hidden) PasswordVisualTransformation() else VisualTransformation.None,
        modifier = modifier.fillMaxWidth().focusRequester(requester).onFocusChanged { focused = it.isFocused }.semantics { contentDescription = name },
        decorationBox = { inner ->
            Row(
                Modifier.heightIn(min = 48.dp).background(Entry.Room, FieldShape).border(1.dp, if (focused) Entry.Gold else Entry.Edge, FieldShape).padding(start = 16.dp, end = 4.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                lead?.invoke()
                Box(Modifier.weight(1f)) {
                    if (value.isEmpty()) Text(hint, Modifier.clearAndSetSemantics {}, color = Entry.Dim, fontFamily = Inter, fontSize = 16.sp, maxLines = 1)
                    inner()
                }
                end()
            }
        },
    )
}

@Composable
private fun Go(label: String, enabled: Boolean, busy: Boolean, onClick: () -> Unit) = Box(
    Modifier.size(48.dp).clickable(enabled = enabled && !busy, role = Role.Button, onClick = onClick).semantics { contentDescription = if (busy) "Please wait" else label },
    contentAlignment = Alignment.Center,
) {
    Box(Modifier.size(40.dp).background(Entry.Paper, RoundedCornerShape(8.dp)), contentAlignment = Alignment.Center) {
        if (busy) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = Entry.Ink)
        else Image(Lines.next(Entry.Ink), null, Modifier.size(19.dp))
    }
}

@Composable
internal fun Link(text: String, enabled: Boolean = true, modifier: Modifier = Modifier, onClick: () -> Unit) = Box(
    modifier.heightIn(min = 48.dp).clickable(enabled = enabled, role = Role.Button, onClick = onClick), contentAlignment = Alignment.Center,
) {
    Text(text, style = entryBody.copy(color = if (enabled) Entry.Paper else Entry.Dim, fontWeight = FontWeight.Medium, textDecoration = TextDecoration.Underline))
}

@Composable
private fun NumberStep(vm: LoginViewModel, mobile: MobileState, busy: Boolean) {
    var abroad by rememberSaveable { mutableStateOf(mobile.number.startsWith("+") && !mobile.number.startsWith("+91")) }
    val shown = if (abroad) mobile.number else localTenDigits(mobile.number)
    val ready = numberReady(abroad, shown)
    DarkField(
        shown, { vm.onNumberChange(if (abroad) it else localTenDigits(it)) }, if (abroad) "+44 7700 900123" else "Mobile number", !busy,
        lead = {
            Image(Duo.mobile(Entry.Mute, Entry.Room, Entry.Ink, Entry.Gold), null, Modifier.size(25.dp))
            if (!abroad) Text("+91", color = Entry.Mute, fontFamily = Inter, fontSize = 16.sp)
        },
        type = KeyboardType.Phone, ime = ImeAction.Send, onIme = { if (ready && !busy) vm.onSendCode() }, focus = true,
        end = { Go("Send Code", ready, busy) { vm.onSendCode() } },
    )
    Text(MOBILE_HINT, style = entryBody)
    Link(if (abroad) "An Indian Number" else "Number Outside India?", !busy) {
        abroad = !abroad; vm.onNumberChange(if (abroad) "+" else "")
    }
}

internal const val MOBILE_HINT = "Code comes on WhatsApp/SMS."

/** Six boxes over one field, so typing, pasting and autofill work. */
@Composable
internal fun CodeBoxes(code: String, enabled: Boolean, focusKey: Any?, onCode: (String) -> Unit) {
    var focused by remember { mutableStateOf(false) }
    val requester = remember { FocusRequester() }
    if (opensKeyboard()) LaunchedEffect(focusKey) { delay(420); runCatching { requester.requestFocus() } }
    BasicTextField(
        code, { onCode(it.filter(Char::isDigit).take(6)) },
        enabled = enabled, singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
        textStyle = TextStyle(color = Color.Transparent), cursorBrush = SolidColor(Color.Transparent),
        modifier = Modifier.fillMaxWidth().focusRequester(requester).onFocusChanged { focused = it.isFocused }.semantics { contentDescription = "Six digit code" },
        decorationBox = {
            // The digits are the field's own text: the boxes say nothing more.
            Row(Modifier.fillMaxWidth().clearAndSetSemantics {}, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                repeat(6) { i ->
                    val at = focused && i == code.length.coerceAtMost(5)
                    Box(
                        Modifier.weight(1f).heightIn(min = 60.dp).background(Entry.Room, FieldShape).border(1.dp, if (at) Entry.Gold else Entry.Edge, FieldShape),
                        contentAlignment = Alignment.Center,
                    ) { Text(code.getOrNull(i)?.toString().orEmpty(), color = Entry.Paper, fontFamily = Display, fontWeight = FontWeight.Bold, fontSize = 24.sp) }
                }
            }
        },
    )
}

/** The code is held in the ViewModel: it survives rotation and is never written to saved state. The sixth digit signs in. */
@Composable
private fun CodeStep(vm: LoginViewModel, mobile: MobileState, busy: Boolean) {
    // A refused code clears the boxes.
    var wasBusy by remember { mutableStateOf(false) }
    LaunchedEffect(busy) { if (wasBusy && !busy) vm.code = ""; wasBusy = busy }
    Text(if (busy) "Signing in" else mobile.sentNote, Modifier.semantics { liveRegion = LiveRegionMode.Polite }, style = entryBody, textAlign = TextAlign.Center)
    mobile.info?.let { Text(it, Modifier.semantics { liveRegion = LiveRegionMode.Polite }, style = entryBody.copy(color = Entry.Gold), textAlign = TextAlign.Center) }
    CodeBoxes(vm.code, !busy, mobile.ref) {
        vm.code = it
        vm.clearError()
        if (it.length == 6 && !busy) vm.onCode(it)
    }
    Link("Change Number", !busy, onClick = vm::changeNumber)
    Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
        if (mobile.canSms) Link("Send by SMS Instead", !busy, onClick = vm::onSendBySms)
        Link(
            if (mobile.resendIn > 0) "Send a New Code in %d:%02d".format(mobile.resendIn / 60, mobile.resendIn % 60) else "Send a New Code",
            mobile.resendIn == 0 && !busy, onClick = vm::onSendCode,
        )
    }
}

@Composable
private fun EmailStep(vm: LoginViewModel, busy: Boolean) {
    var show by rememberSaveable { mutableStateOf(false) }
    val context = LocalContext.current
    val send = { if (!busy) vm.onEmailLogin(vm.email.trim(), vm.password) }
    DarkField(vm.email, { vm.email = it; vm.clearError() }, "Email", !busy, { Image(Duo.mail(Entry.Mute, Entry.Room), null, Modifier.size(25.dp)) },
        KeyboardType.Email, ImeAction.Next, {}, focus = true)
    DarkField(
        vm.password, { vm.password = it; vm.clearError() }, "Password", !busy, { Image(Duo.lock(Entry.Mute, Entry.Gold), null, Modifier.size(25.dp)) },
        KeyboardType.Password, ImeAction.Done, { send() }, hidden = !show,
        end = {
            Box(
                Modifier.size(48.dp).clickable(role = Role.Button) { show = !show }.semantics { contentDescription = if (show) "Hide password" else "Show password" },
                contentAlignment = Alignment.Center,
            ) { Icon(if (show) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility, null, tint = Entry.Mute, modifier = Modifier.size(20.dp)) }
            Go("Sign In", true, busy) { send() }
        },
    )
    Link("Forgot Password?", !busy, Modifier.fillMaxWidth().wrapContentWidth(Alignment.End)) { openSite(context, "authentication/forgot_password") }
}
