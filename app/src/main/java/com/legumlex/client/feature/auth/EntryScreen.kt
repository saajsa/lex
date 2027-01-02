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
import com.legumlex.client.data.auth.Door
import com.legumlex.client.data.auth.SessionRole
import com.legumlex.client.feature.counsel.CounselIntroPage
import com.legumlex.client.feature.counsel.CounselRoom
import com.legumlex.client.feature.counsel.CounselScreen
import com.legumlex.client.feature.counsel.CounselSignUp
import com.legumlex.client.feature.signup.ClientDone
import com.legumlex.client.feature.signup.ClientIntroPage
import com.legumlex.client.feature.signup.ClientRoom
import com.legumlex.client.feature.signup.ClientScreen
import com.legumlex.client.feature.signup.ClientSignUp
import com.legumlex.client.ui.brand.bandsMonogram
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** True while the splash's hand-over still fills the screen with the dark: the system bars' icons stay light (read by MainActivity). */
val entryDarkBars = mutableStateOf(false)

/** REQ-158: the one entry window: the landing page, Sign In and both sign ups, in one place. */
@Composable
fun EntryScreen(
    /** Signed in as a client, counsel or lead; [join] a join link to go on to. */
    onSignedIn: (join: String?) -> Unit,
    /** "Ask us a question": the guest desk. */
    onAsk: () -> Unit,
    /** The counsel sign up is over, signed in: home, or Add Counsel Workspace for an existing client. */
    onCounselDone: (com.legumlex.client.feature.counsel.CounselDone) -> Unit,
    /** The client sign up is over: the lead's app, or the client's once the account is open. */
    onClientDone: () -> Unit,
    /** Back to the lead's own app (the window was opened from it). */
    onLeave: () -> Unit,
    onPutAway: () -> Unit,
    /** Debug builds only: the desk's sample conversation. */
    onDeskSample: () -> Unit = {},
    /** REQ-177: the team's pages: a junior or clerk signed in, or a join link opened ([fresh]: nothing of this window stays behind). */
    onTeam: (link: String?, fresh: Boolean) -> Unit,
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
    // A lead's Register As Counsel: straight to the counsel sign up, and Close returns to their app.
    // The same for Onboard Now and Fix And Resubmit, to the client sign up.
    val toCounsel = rememberSaveable { EntryHandOver.takeCounsel() }
    val toClient = rememberSaveable { EntryHandOver.takeClient() }
    val fromLead = toCounsel || toClient
    val join = rememberSaveable { EntryHandOver.takeJoin().orEmpty() }.ifEmpty { null }
    var side by rememberSaveable { mutableStateOf(if (toCounsel || join != null) Side.Counsel else if (toClient) Side.Client else openingSide(flag)) }
    val counsel: CounselSignUp = viewModel()
    val client: ClientSignUp = viewModel()
    var demo by rememberSaveable { mutableStateOf(BuildConfig.TARGET == "demo") }
    val ways = signInWays(side, demo)
    // A session the server ended, and another screen's Sign In link, open on Sign In.
    var step by rememberSaveable { mutableStateOf(if (toCounsel) EntryStep.Counsel else if (toClient) EntryStep.SignUp else if (EntryHandOver.takeSignIn() || error != null) openSignIn(ways) else EntryStep.Landing) }
    // A Google sign-in behind the two choices, not yet taken: leaving them puts it away.
    var offered by rememberSaveable { mutableStateOf(false) }
    fun putAway() { if (offered) { offered = false; vm.forgetSignIn() } }
    SideEffect { vm.door = side.tag }
    var closed by remember { mutableStateOf(false) }
    // REQ-177 D1: google_config's `team`; off or missing, the window is as it was before the team.
    var teamOn by rememberSaveable { mutableStateOf(false) }
    var google by remember { mutableStateOf(false) }
    var at by rememberSaveable(side) { mutableStateOf(0) }

    LaunchedEffect(Unit) {
        val config = runCatching { ApiClient.get(context).googleConfig() }.getOrNull()
        closed = config?.get("sign_up") == false
        client.closed = closed
        teamOn = teamOpen(config)
        if (demoSignIn(config, BuildConfig.TARGET)) { demo = true; step = entryStepFor(step, signInWays(side, true)) }
    }
    LaunchedEffect(state) {
        val r = (state as? LoginState.Success)?.result ?: return@LaunchedEffect
        // A lead who chose their own area from a sign up goes on with it, as a lead's Google does there.
        if (r.chosen && r.lead && step == EntryStep.SignUp) { vm.used(); client.adopt(); client.carryOn() }
        else if (r.chosen && r.lead && step == EntryStep.Counsel) { vm.used(); counsel.adopt(); counsel.carryOn() }
        else when (afterSignIn(r.door, r.status, side, teamOn, r.chosen)) {
            AfterSignIn.App -> onSignedIn(join)
            AfterSignIn.Associate -> {
                if (join == null) officeToLand(r.door as Door.Associate, vm.office.takeIf { r.chosen })?.let(com.legumlex.client.feature.associate.AssocLanding::set)
                onTeam(join, true)
            }
            AfterSignIn.Offer -> { vm.used(); google = false; offered = true; step = EntryStep.Offer }
        }
    }
    LaunchedEffect(counsel.elsewhere) { counsel.elsewhere?.let { counsel.elsewhere = null; vm.arrived(it) } }
    LaunchedEffect(client.elsewhere) { client.elsewhere?.let { client.elsewhere = null; vm.arrived(it) } }

    /** A join link from this window. A lead's sign-in goes first: the link is for a junior or clerk. */
    fun openLink(key: String) {
        val lead = SessionRole.isLead
        scope.launch {
            if (lead) com.legumlex.client.data.auth.AuthRepository(ApiClient.get(context), com.legumlex.client.data.auth.TokenStore(context.applicationContext), context.cacheDir).forget()
            onTeam(key, lead)
        }
    }

    fun go(to: EntryStep) {
        if (busy) return
        if (to != EntryStep.Join && to != EntryStep.Offer) putAway()
        focus.clearFocus()
        vm.clearError()
        vm.changeNumber()
        vm.forgetTyped()
        step = to
    }

    // Between Close and the sign-in page: a second Close or Back would pop what is about to be cleared.
    var puttingAway by remember { mutableStateOf(false) }

    /** Close, or Back past the sign up's first screen. */
    fun leaveCounsel(to: EntryStep = EntryStep.Landing) {
        if (puttingAway) return
        focus.clearFocus()
        val putAway = counsel.leave()
        // An open workspace leaves through `done`; a lead's own app is where they came from.
        if (counsel.opened) return
        // A sign-in made here is gone first, and what was under this window may have been another's: the sign-in page, alone.
        if (!fromLead) step = to else if (putAway == null) onLeave() else { puttingAway = true; scope.launch { putAway.join(); onPutAway() } }
    }
    fun counselBackOne() { focus.clearFocus(); if (!counsel.back()) leaveCounsel() }
    LaunchedEffect(counsel.done) { counsel.done?.let(onCounselDone) }

    /** The same for the client sign up. */
    fun leaveClient(to: EntryStep = EntryStep.Landing) {
        focus.clearFocus()
        client.leave(fromLead)
        if (client.done != null) return
        if (fromLead) onLeave() else step = to
    }
    fun clientBackOne() { focus.clearFocus(); if (!client.back()) leaveClient() }
    LaunchedEffect(client.done) {
        when (client.done) {
            ClientDone.Home -> onClientDone()
            // A counsel registration begun elsewhere: the other side, at its own step.
            ClientDone.Counsel -> { client.taken(); side = Side.Counsel; flag.set(side); counsel.reset(); step = EntryStep.Counsel; counsel.carryOn() }
            null -> Unit
        }
    }
    // A lead who came from their app goes straight to where the registration stands.
    LaunchedEffect(Unit) { if (toClient && client.screen == ClientScreen.Intro) client.carryOn() }
    fun toJoin() { if (join != null) openLink(join) else go(EntryStep.Join) }
    fun openOwn() {
        counsel.reset(); vm.clearError(); step = EntryStep.Counsel
        if (offered) { offered = false; counsel.adopt() }
        if (SessionRole.isLead) counsel.carryOn()
    }
    fun openClient() { side = Side.Client; flag.set(side); client.reset(); step = EntryStep.SignUp; if (SessionRole.isLead) client.carryOn() }
    fun signUpBack() = if (step == EntryStep.Counsel) counselBackOne() else clientBackOne()
    val signingUp = step == EntryStep.Counsel || step == EntryStep.SignUp
    fun googleSignIn(onToken: (String) -> Unit = vm::onIdTokenReceived) {
        if (busy || google) return
        vm.clearError()
        google = true
        scope.launch {
            val id = runCatching { ApiClient.get(context).googleConfig()["client_id"] as? String }.getOrNull()
                ?.takeIf { it.isNotBlank() } ?: BuildConfig.GOOGLE_WEB_CLIENT_ID
            requestGoogleIdToken(
                context = context, activity = activity, serverClientId = id,
                onToken = { if (step == EntryStep.Counsel || step == EntryStep.SignUp) google = false; onToken(it) },
                onError = { google = false; vm.onCredentialError(it) },
                onCancel = { google = false; vm.onCancelled() },
            )
        }
    }
    LaunchedEffect(state) { if (state is LoginState.Error) google = false }
    LaunchedEffect(vm.startAgain) { if (vm.startAgain) { vm.startAgain = false; step = openSignIn(ways) } }
    // Backed out of the choice, Google can be asked again.
    LaunchedEffect(vm.choice) { if (vm.choice != null) google = false }

    BackHandler(enabled = step != EntryStep.Landing) {
        if (signingUp) signUpBack()
        else if (step == EntryStep.Mobile && mobile.ref != null) vm.changeNumber()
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
                if (s != side && !busy && !counsel.busy && !client.busy) {
                    putAway()
                    side = s; flag.set(s)
                    if (step == EntryStep.Counsel) { leaveCounsel(); return@EntryShell }
                    if (step == EntryStep.SignUp) { leaveClient(); return@EntryShell }
                    val next = entryStepFor(step, signInWays(s, demo))
                    if (step != EntryStep.Landing) go(next)
                }
            },
            header = { m ->
                if (signing) {
                    EntryHeaderButton("Close", Lines.close(Entry.Paper), filled = false, enabled = !puttingAway) { if (step == EntryStep.Counsel) leaveCounsel() else if (step == EntryStep.SignUp) leaveClient() else go(EntryStep.Landing) }
                } else {
                    EntryHeaderButton("Sign In", if (m.switchIcons) Lines.door(Entry.Paper) else null, filled = false, width = m.pillWidth) { go(openSignIn(ways)) }
                    if (!demo) EntryHeaderButton("Sign Up", if (m.switchIcons) Lines.plus(Entry.Ink) else null, filled = true, width = m.pillWidth) {
                        if (side == Side.Counsel) { counsel.reset(); go(EntryStep.Counsel) } else { client.reset(); go(EntryStep.SignUp); if (SessionRole.isLead) client.carryOn() }
                    }
                }
            },
            strip = {
                if (!signing) EntryProgress(side, at, onAt = { at = it }, still = still, running = handed)
                else if (step == EntryStep.Counsel && !counsel.opened && !fromLead) StripLink("Registered? ", "Sign in") { leaveCounsel(openSignIn(ways)) }
                else if (step == EntryStep.Counsel && counsel.screen == CounselScreen.Verify) StripLink("Not now? ", "Later", counsel::home)
                else if (step == EntryStep.SignUp && !client.over && !fromLead) StripLink("Registered? ", "Sign in") { leaveClient(openSignIn(ways)) }
            },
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
            if (step == EntryStep.Counsel && counsel.screen == CounselScreen.Intro) CounselIntroPage(
                counsel, metrics, still, closed, lead = SessionRole.isLead, waiting = google, extra = error,
                onGoogle = { if (SessionRole.isLead) counsel.carryOn() else googleSignIn(counsel::onGoogle) },
                onSignIn = { leaveCounsel(openSignIn(ways)) },
                onClientAccount = ::openClient, onJoin = { leaveCounsel(EntryStep.Join) }.takeIf { teamOn },
            )
            else if (step == EntryStep.Counsel) CounselRoom(counsel, onBack = ::counselBackOne, onSignIn = { leaveCounsel(openSignIn(ways)) }, onClientAccount = ::openClient)
            if (step == EntryStep.SignUp && client.screen == ClientScreen.Intro) ClientIntroPage(
                client, metrics, still, lead = SessionRole.isLead, waiting = google, extra = error,
                onGoogle = { if (SessionRole.isLead) client.carryOn() else googleSignIn(client::onGoogle) },
            )
            else if (step == EntryStep.SignUp) ClientRoom(client, onBack = ::clientBackOne)
            if (signing && !signingUp && (step == EntryStep.Offer || step == EntryStep.Join)) {
                if (step == EntryStep.Join) EntryJoin(::openLink, { go(openSignIn(ways)) }, Modifier.fillMaxSize().padding(top = 70.dp))
            }
            else if (signing && !signingUp) {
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
                ) {
                    if (teamOn && side == Side.Counsel && step == EntryStep.Mobile && mobile.ref == null && vm.unknownNumber) OfferLinks(::openOwn, ::toJoin)
                }
                if (!keyboard && !demo) Row(
                    Modifier.align(Alignment.BottomCenter).padding(bottom = 30.dp).heightIn(min = 48.dp).clickable(enabled = !busy, onClick = onAsk),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("No account? ", color = Entry.Mute, fontFamily = Inter, fontSize = 13.sp)
                    Text("Ask us a question", color = Entry.Paper, fontFamily = Inter, fontSize = 13.sp, textDecoration = TextDecoration.Underline)
                }
            }
            if (!signingUp) if (BuildConfig.DEBUG) DebugSignIns(vm, busy, onDeskSample, Modifier.align(Alignment.BottomStart).padding(start = 12.dp, bottom = 6.dp).graphicsLayer { alpha = rise.value })
        }

        if (signing && !signingUp && step == EntryStep.Offer)
            OfferPage(::openOwn, ::toJoin.takeIf { teamOn }, signedIn = false) { go(openSignIn(ways)) }

        vm.choice?.let { c -> DoorChoiceScreen(c.choices, vm.door, vm.byEmail, busy, error, vm::choose, vm::dropChoice) }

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
    // The dev host's sample associates (web-67's ids), who have no password.
    val shown = if (BuildConfig.DEBUG) entries + ("New Test Lead" to { devLead = true }) else entries
    // First, so nobody scrolls for them.
    val associates: List<Pair<String, (() -> Unit)?>> = if (!BuildConfig.DEBUG) emptyList() else listOf(
        "Associates" to null,
        "Arjun Gill (Junior)" to { vm.onDevAssociate(6676) },
        "Ramesh Kumar (Clerk)" to { vm.onDevAssociate(6678) },
    )
    Box(modifier) {
        val shape = RoundedCornerShape(8.dp)
        Text("Debug", color = Entry.Dim, fontSize = 11.sp, modifier = Modifier.clip(shape).border(1.dp, Entry.Line, shape).clickable(enabled = !busy) { open = true }.padding(horizontal = 10.dp, vertical = 5.dp))
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            (associates + shown).forEach { (label, pick) ->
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
