package com.legumlex.client.feature.auth

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.legumlex.client.BuildConfig
import com.legumlex.client.ahc.theme.Inter
import com.legumlex.client.data.api.ApiClient
import com.legumlex.client.ui.brand.bandsMonogram
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** True while the splash's hand-over still fills the screen with the dark: the system bars' icons stay light (read by MainActivity). */
val entryDarkBars = mutableStateOf(false)

/**
 * REQ-158: the one entry window: the landing page, Sign In and the doors to Sign Up, in one place.
 * [onSignedIn] gets true when a client pressed Sign Up first, so a lead goes on to the registration.
 */
@Composable
fun EntryScreen(
    onSignedIn: (signUp: Boolean) -> Unit,
    /** "Ask us a question": the guest desk. */
    onAsk: () -> Unit,
    /** Counsel's Sign Up: the registration screen (step B brings it into the window). */
    onRegisterCounsel: () -> Unit,
    /** Debug builds only: the desk's sample conversation. */
    onDeskSample: () -> Unit = {},
) {
    val context = LocalContext.current
    val activity = context.requireActivity()
    val scope = rememberCoroutineScope()
    val focus = LocalFocusManager.current
    val still = com.legumlex.client.feature.board.rememberReducedMotion()
    val vm: LoginViewModel = viewModel()
    val state by vm.state.collectAsState()
    val mobile by vm.mobile.collectAsState()
    val busy = state is LoginState.Loading
    val error = (state as? LoginState.Error)?.message

    val flag = remember { SharedSideFlag(context) }
    var side by rememberSaveable { mutableStateOf(openingSide(flag)) }
    var demo by rememberSaveable { mutableStateOf(BuildConfig.TARGET == "demo") }
    val ways = signInWays(side, demo)
    // A session the server ended, and another screen's Sign In link, open on Sign In.
    var step by rememberSaveable { mutableStateOf(if (EntryHandOver.takeSignIn() || error != null) openSignIn(ways) else EntryStep.Landing) }
    var signUp by rememberSaveable { mutableStateOf(false) }
    var google by remember { mutableStateOf(false) }
    var at by rememberSaveable(side) { mutableStateOf(0) }

    LaunchedEffect(Unit) {
        val config = runCatching { ApiClient.get(context).googleConfig() }.getOrNull()
        if (demoSignIn(config, BuildConfig.TARGET)) { demo = true; step = entryStepFor(step, signInWays(side, true)) }
    }
    LaunchedEffect(state) { if (state is LoginState.Success) onSignedIn(signUp) }

    fun go(to: EntryStep) {
        if (busy) return
        focus.clearFocus()
        vm.clearError()
        vm.changeNumber()
        signUp = to == EntryStep.SignUp
        step = to
    }

    fun googleSignIn() {
        if (busy || google) return
        vm.clearError()
        google = true
        scope.launch {
            val id = runCatching { ApiClient.get(context).googleConfig()["client_id"] as? String }.getOrNull()
                ?.takeIf { it.isNotBlank() } ?: BuildConfig.GOOGLE_WEB_CLIENT_ID
            requestGoogleIdToken(
                context = context, activity = activity, serverClientId = id,
                onToken = vm::onIdTokenReceived,
                onError = { google = false; vm.onCredentialError(it) },
                onCancel = { google = false; vm.onCancelled() },
            )
        }
    }
    LaunchedEffect(state) { if (state is LoginState.Error) google = false }

    BackHandler(enabled = step != EntryStep.Landing) {
        if (step == EntryStep.Mobile && mobile.ref != null) vm.changeNumber()
        else entryBack(step, false, ways)?.let { go(it) }
    }

    // The splash's hand-over: the finished mark glides to its place while the paper comes up round the room. Played once.
    var handed by rememberSaveable { mutableStateOf(!EntryHandOver.takeSplash()) }
    val glide = remember { Animatable(if (handed || still) 1f else 0f) }
    val rise = remember { Animatable(if (handed || still) 1f else 0f) }
    var target by remember { mutableStateOf<Offset?>(null) }
    val density = LocalDensity.current
    // The splash's ground, warming to the room's ink: the ground and the room are one colour until the paper shows.
    val ground = { lerp(Color.Black, Entry.Ink, (glide.value * 3f).coerceAtMost(1f)) }
    LaunchedEffect(Unit) {
        if (glide.value < 1f) {
            entryDarkBars.value = true
            launch { glide.animateTo(1f, tween(800, easing = CubicBezierEasing(.6f, 0f, .15f, 1f))) }
            delay(260)
            // The bars' icons turn dark once, when the paper under them is light enough.
            launch { snapshotFlow { rise.value }.first { it >= .5f }; entryDarkBars.value = false }
            rise.animateTo(1f, tween(600))
        }
        entryDarkBars.value = false
        handed = true
    }
    DisposableEffect(Unit) { onDispose { entryDarkBars.value = false } }

    val signing = step != EntryStep.Landing
    val landing by animateFloatAsState(if (signing) 0f else 1f, tween(if (still) 0 else 350), label = "landing")

    BoxWithConstraints(Modifier.fillMaxSize().background(Entry.Paper)) {
        // The splash's dark ground, fading off the paper round the room.
        if (rise.value < 1f) Box(Modifier.fillMaxSize().drawBehind { drawRect(ground(), alpha = 1f - rise.value) })
        EntryShell(
            side = side,
            onSide = { s ->
                if (s != side && !busy) {
                    side = s; flag.set(s)
                    val next = entryStepFor(step, signInWays(s, demo))
                    if (step != EntryStep.Landing) go(next)
                }
            },
            header = {
                if (signing) {
                    EntryHeaderButton("Close", Lines.close(Entry.Paper), filled = false) { go(EntryStep.Landing) }
                } else {
                    val small = EntryMetrics.of(androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp).small
                    EntryHeaderButton("Sign In", if (small) null else Lines.door(Entry.Paper), filled = false) { go(openSignIn(ways)) }
                    if (!demo) EntryHeaderButton("Sign Up", if (small) null else Lines.plus(Entry.Ink), filled = true) {
                        if (side == Side.Counsel) onRegisterCounsel() else go(EntryStep.SignUp)
                    }
                }
            },
            strip = { if (!signing) EntryProgress(side, at, onAt = { at = it }, still = still, running = handed) },
            onMarkPlaced = { c ->
                target = c.positionInRoot() + with(density) { Offset(MarkCentre.x.toPx(), MarkCentre.y.toPx()) }
            },
            showMark = glide.value >= 1f,
            contentAlpha = { rise.value },
            ground = ground,
        ) { metrics ->
            // The headline waits for the mark to have crossed it.
            if (landing > 0f) Box(Modifier.fillMaxSize().graphicsLayer { alpha = landing * ((glide.value - .9f) * 10f).coerceIn(0f, 1f) }.then(if (signing) Modifier.clearAndSetSemantics {} else Modifier)) {
                Column(Modifier.fillMaxSize().padding(top = 97.dp)) {
                    EntryHeadline(side, metrics, still)
                    Spacer(Modifier.height(15.dp))
                    if (handed) EntryDeck(side, at, onAt = { at = it }, still = still, modifier = Modifier.fillMaxWidth().weight(1f))
                }
            }
            if (signing) {
                val keyboard = WindowInsets.ime.getBottom(LocalDensity.current) > 0
                // The mockup centres down to 16dp from the room's foot; a short screen keeps clear of the "Ask us" line.
                val foot = if (androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp >= 760) 16.dp else 80.dp
                EntrySignIn(
                    step, side, ways, vm, mobile, busy, error, google,
                    onWay = { w ->
                        when (w) {
                            Way.Google -> googleSignIn()
                            Way.Mobile -> go(EntryStep.Mobile)
                            Way.Email -> go(EntryStep.Email)
                        }
                    },
                    onLogos = { go(EntryStep.Ways) }, still = still,
                    modifier = Modifier.fillMaxSize().padding(top = if (keyboard) 64.dp else 70.dp, bottom = if (keyboard) 0.dp else foot),
                )
                if (!keyboard && !demo && step != EntryStep.SignUp) Row(
                    Modifier.align(Alignment.BottomCenter).padding(bottom = 30.dp).heightIn(min = 48.dp).clickable(enabled = !busy, onClick = onAsk),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("No account? ", color = Entry.Mute, fontFamily = Inter, fontSize = 13.sp)
                    Text("Ask us a question", color = Entry.Paper, fontFamily = Inter, fontSize = 13.sp, textDecoration = TextDecoration.Underline)
                }
            }
            if (BuildConfig.DEBUG) DebugSignIns(vm, busy, onDeskSample, Modifier.align(Alignment.BottomStart).padding(start = 12.dp, bottom = 6.dp).graphicsLayer { alpha = rise.value })
        }

        // The splash still on the screen: its dark ground fading off the paper, and its mark on the way to the corner.
        if (glide.value < 1f) {
            val g = glide.value
            val w = constraints.maxWidth / 2f; val h = constraints.maxHeight / 2f
            val to = target ?: Offset(w, h)
            Box(
                Modifier.fillMaxSize().graphicsLayer { translationX = (to.x - w) * g; translationY = (to.y - h) * g }.bandsMonogram(Color.White, { w, h ->
                    // The splash's size (111.8dp for the 60 unit view) down to the header's.
                    val from = 111.8f * density.density / 60f; val to = MARK_DP * density.density / 60f
                    from + (to - from) * g
                }) { 1f }.clearAndSetSemantics {},
            )
        }
    }
}

/** Debug builds only: one small chip with the test sign-ins; nothing in a release build. */
@Composable
private fun DebugSignIns(vm: LoginViewModel, busy: Boolean, onDeskSample: () -> Unit, modifier: Modifier) {
    val personas = remember { parseDevAccounts(BuildConfig.DEV_ACCOUNTS) }
    var open by remember { mutableStateOf(false) }
    var devLead by remember { mutableStateOf(false) }
    val configured = debugSignIns(BuildConfig.DEBUG, BuildConfig.DEV_LOGIN_EMAIL, BuildConfig.DEV_ADV_PASSWORD, BuildConfig.DEV_ADV_EMAIL, BuildConfig.DEV_ADV_EMPTY_EMAIL)
    // Grouped under small headers (a null action) once there are counsel personas too; the Test Contact stays when no persona has its address.
    val entries: List<Pair<String, (() -> Unit)?>> = devAccountGroups(personas).flatMap { (head, list) ->
        listOfNotNull(head?.let { it to null }) + list.map { a -> a.label to { vm.onEmailLogin(a.email, a.password) } }
    } + (configured + DebugSignIn.DeskSample)
        .filterNot { it == DebugSignIn.TestContact && personas.any { a -> a.email.equals(BuildConfig.DEV_LOGIN_EMAIL, ignoreCase = true) } }
        .map { d ->
            d.label to {
                when (d) {
                    DebugSignIn.TestContact -> vm.onEmailLogin(BuildConfig.DEV_LOGIN_EMAIL, BuildConfig.DEV_LOGIN_PASSWORD)
                    DebugSignIn.CounselWithCases -> vm.onEmailLogin(BuildConfig.DEV_ADV_EMAIL, BuildConfig.DEV_ADV_PASSWORD)
                    DebugSignIn.CounselEmpty -> vm.onEmailLogin(BuildConfig.DEV_ADV_EMPTY_EMAIL, BuildConfig.DEV_ADV_PASSWORD)
                    DebugSignIn.DeskSample -> onDeskSample()
                }
            }
        }
    // REQ-116 A2: a new test lead from the dev host (asks for an email and a name).
    val shown = if (BuildConfig.DEBUG) entries + ("New Test Lead" to { devLead = true }) else entries
    Box(modifier) {
        val shape = RoundedCornerShape(8.dp)
        Text("Debug", color = Entry.Dim, fontSize = 11.sp, modifier = Modifier.clip(shape).border(1.dp, Entry.Line, shape).clickable(enabled = !busy) { open = true }.padding(horizontal = 10.dp, vertical = 5.dp))
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            shown.forEach { (label, pick) ->
                if (pick == null) Text(label.uppercase(), fontSize = 11.sp, modifier = Modifier.padding(start = 12.dp, end = 12.dp, top = 10.dp, bottom = 4.dp))
                else DropdownMenuItem(text = { Text(label) }, onClick = { open = false; pick() })
            }
        }
    }
    if (BuildConfig.DEBUG && devLead) {
        var email by remember { mutableStateOf("test+" + (System.currentTimeMillis() / 1000) + "@example.org") }
        var who by remember { mutableStateOf("Test Advocate") }
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { devLead = false },
            title = { Text("Debug · New Test Lead") },
            text = { Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                androidx.compose.material3.OutlinedTextField(email, { email = it }, label = { Text("Email") }, singleLine = true)
                androidx.compose.material3.OutlinedTextField(who, { who = it }, label = { Text("Name") }, singleLine = true)
            } },
            confirmButton = { androidx.compose.material3.TextButton({ devLead = false; vm.onDevLead(email, who) }) { Text("Continue") } },
            dismissButton = { androidx.compose.material3.TextButton({ devLead = false }) { Text("Cancel") } },
        )
    }
}
