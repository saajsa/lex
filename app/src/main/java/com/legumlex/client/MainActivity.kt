package com.legumlex.client

import com.legumlex.client.feature.demo.liftsFeedbackFab
import com.legumlex.client.ui.theme.grain
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.background
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.lifecycle.lifecycleScope
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.legumlex.client.ui.navigation.AppHeader
import com.legumlex.client.ui.navigation.Route
import com.legumlex.client.ui.navigation.LegumBottomBar
import com.legumlex.client.ui.navigation.LegumNavGraph
import com.legumlex.client.ui.navigation.navigateTab
import com.legumlex.client.ui.navigation.showAppFooter
import com.legumlex.client.ui.navigation.showAppHeader
import com.legumlex.client.ui.navigation.showHeaderBack
import com.legumlex.client.ui.theme.LegumLexTheme
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.first
import androidx.compose.ui.graphics.graphicsLayer

/**
 * The host Activity. The app takes no payments: fees and invoices are paid on
 * the website, on the invoice's own page.
 */
class MainActivity : ComponentActivity() {

    // singleTask activity — onNewIntent fires for notification taps while
    // the app is alive. We hoist the latest intent into Compose state so the
    // NavController can re-process its deepLink when it arrives.
    private var latestIntent by mutableStateOf<Intent?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        latestIntent = intent
        // Debug builds only: sign in as a lead with a token handed over by adb
        // (am start … --es debug_lead_token <jwt>), to try the lead's app
        // without a second Google account. Release builds ignore it.
        if (BuildConfig.DEBUG) intent?.getStringExtra("debug_lead_token")?.takeIf { it.isNotBlank() }?.let { jwt ->
            kotlinx.coroutines.runBlocking {
                com.legumlex.client.data.auth.TokenStore(applicationContext).save(jwt, null, null, role = "lead", status = "lead")
            }
        }
        com.legumlex.client.ui.theme.ThemePrefs.load(applicationContext)
        setContent {
            val choice by com.legumlex.client.ui.theme.ThemePrefs.choice.collectAsState()
            val system = androidx.compose.foundation.isSystemInDarkTheme()
            LegumLexTheme(dark = when (choice) {
                com.legumlex.client.ui.theme.ThemeChoice.LIGHT -> false
                com.legumlex.client.ui.theme.ThemeChoice.DARK -> true
                com.legumlex.client.ui.theme.ThemeChoice.SYSTEM -> system
            }) {
                AppShell(latestIntent)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        latestIntent = intent
    }

}

private const val TEAM_HANDLED = "team_handled"
private const val HELD_FOR_SIDE = "held_for_side"

@Composable
private fun AppShell(deepLinkIntent: Intent?) {
    val navController = rememberNavController()
    val backStack by navController.currentBackStackEntryAsState()
    // Null only on the very first frame, which is the splash: else the shell pads it and light bands flash above and below.
    val currentRoute = backStack?.destination?.route ?: Route.Splash.path
    val canPop = navController.previousBackStackEntry != null
    // REQ-055: the error reporter names the screen a crash happened on.
    LaunchedEffect(currentRoute) { com.legumlex.client.feature.demo.ErrorReports.screen = currentRoute?.substringBefore("?").orEmpty() }

    // Re-evaluate deep links whenever the activity hands us a new intent
    // (notification taps after launch). The NavController matches the
    // intent's data URI against composables' registered deepLinks.
    var handledKey by remember { mutableStateOf<Int?>(null) }
    var workspaceKey by remember { mutableStateOf<Int?>(null) }
    var switchKey by remember { mutableStateOf<Int?>(null) }
    val readScope = androidx.compose.runtime.rememberCoroutineScope()
    val appContextForPush = androidx.compose.ui.platform.LocalContext.current.applicationContext
    val pushMode by com.legumlex.client.feature.workspace.WorkspaceSession.mode.collectAsState()
    // A lead's token opens none of the client's endpoints (a refusal would
    // sign them out): no bell, no profile, no Digital Office for a lead.
    val lead by com.legumlex.client.data.auth.SessionRole.lead.collectAsState()
    val profile by com.legumlex.client.feature.profile.ProfileHub.profile.collectAsState()
    // Keyed to the signed-in contact: a sign-out and in as someone else (same Activity) reads their accounts afresh.
    val contact = profile?.takeIf { !lead }
    // An `if`, not `?.let`: a composable call behind a condition needs a group of its own (see accountsNow).
    val accountsVm = if (contact != null) androidx.lifecycle.viewmodel.compose.viewModel<com.legumlex.client.feature.profile.AccountsViewModel>(key = "accounts-" + contact.email.orEmpty()) else null
    val sideNow by com.legumlex.client.feature.workspace.WorkspaceSession.mode.collectAsState()
    val allAccounts = com.legumlex.client.feature.profile.accountsNow(accountsVm?.state)
    // REQ-177: a join link, and a push for a junior or clerk (or a counsel who serves elsewhere), open the associate's pages.
    // A lead's join link waits for their word, as it signs them out.
    var leadLink by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf<String?>(null) }
    LaunchedEffect(deepLinkIntent, currentRoute, pushMode) {
        val i = deepLinkIntent ?: return@LaunchedEffect
        // Marked on the intent itself, which a rotation keeps: an old link does not open again.
        if (currentRoute == Route.Splash.path || i.getBooleanExtra(TEAM_HANDLED, false)) return@LaunchedEffect
        val link = com.legumlex.client.feature.associate.joinKey(i.data?.toString())
        if (link == null && i.getStringExtra("route") != "associate") return@LaunchedEffect
        if (com.legumlex.client.feature.associate.teamPushWaits(i.getStringExtra("contact_id"), i.getStringExtra(com.legumlex.client.push.EXTRA_OTHER_ACCOUNT) != null,
                com.legumlex.client.data.auth.TokenStore(appContextForPush).accountKey())) return@LaunchedEffect
        i.putExtra(TEAM_HANDLED, true)
        if (com.legumlex.client.data.auth.SessionRole.isLead) { leadLink = link; return@LaunchedEffect }
        // A fresh set of pages each time, so a link is not lost on one already open.
        navController.navigate(Route.Associate.build(link)) { popUpTo(Route.Associate.path) { inclusive = true } }
    }
    leadLink?.let { link ->
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { leadLink = null },
            title = { androidx.compose.material3.Text("Sign Out To Join?") },
            text = { androidx.compose.material3.Text("A join link is for a junior or clerk. You are signed out here first, and the link then opens.") },
            confirmButton = {
                androidx.compose.material3.TextButton({
                    leadLink = null
                    readScope.launch {
                        com.legumlex.client.data.auth.AuthRepository(com.legumlex.client.data.api.ApiClient.get(appContextForPush),
                            com.legumlex.client.data.auth.TokenStore(appContextForPush), appContextForPush.cacheDir).signOut()
                        navController.navigate(Route.Login.path) { popUpTo(0) { inclusive = true } }
                        navController.navigate(Route.Associate.build(link))
                    }
                }) { androidx.compose.material3.Text("Sign Out", color = com.legumlex.client.ui.theme.Lex.colors.foreground) }
            },
            dismissButton = { androidx.compose.material3.TextButton({ leadLink = null }) { androidx.compose.material3.Text("Not Now", color = com.legumlex.client.ui.theme.Lex.colors.mutedForeground) } },
            containerColor = com.legumlex.client.ui.theme.Lex.colors.card,
        )
    }
    LaunchedEffect(deepLinkIntent, currentRoute, pushMode, allAccounts) {
        if (deepLinkIntent == null) return@LaunchedEffect
        // Handled above: no workspace of this account is switched for it. One for another account goes on to the switcher.
        val team = deepLinkIntent.getStringExtra("route") == "associate" || com.legumlex.client.feature.associate.joinKey(deepLinkIntent.data?.toString()) != null
        if (team && !com.legumlex.client.feature.associate.teamPushWaits(deepLinkIntent.getStringExtra("contact_id"), deepLinkIntent.getStringExtra(com.legumlex.client.push.EXTRA_OTHER_ACCOUNT) != null,
                com.legumlex.client.data.auth.TokenStore(appContextForPush).accountKey())) return@LaunchedEffect
        val k = System.identityHashCode(deepLinkIntent)
        if (k == handledKey) return@LaunchedEffect
        // A push says which workspace it is for: open it there through the same rules as the chooser, never a silent swap.
        // REQ-087 A4: a push for another account of this phone opens the account switcher, never this session.
        // REQ-178: a counsel alert is kept until its own account is the signed-in one (after a switch, or a sign-in), then opened.
        val counselPush = deepLinkIntent.getStringExtra("workspace") == "counsel"
        val to = deepLinkIntent.getStringExtra("contact_id")
        // REQ-184: "another account" holds only until that account is the signed-in one.
        val signedIn = com.legumlex.client.data.auth.TokenStore(appContextForPush).accountKey()
        val other = com.legumlex.client.feature.workspace.stillOtherAccount(deepLinkIntent.getStringExtra(com.legumlex.client.push.EXTRA_OTHER_ACCOUNT) != null, to, signedIn)
        // REQ-184: an alert that may not be opened from here is said once and kept, for the sign-in that may: at "No workspace yet." a
        // Client Area one, elsewhere one for an account this side does not offer.
        val session = com.legumlex.client.feature.workspace.WorkspaceSession
        val blocked = if (session.noneYet) deepLinkIntent.getStringExtra("workspace")?.takeIf { it == "client" }
            else if (other || counselPush) com.legumlex.client.feature.profile.hiddenAccountSide(to, allAccounts, pushMode) else null
        // Which side that account is on is not known until the list is read: waited for, as no switcher could open before it either.
        if (other && allAccounts.isEmpty() && signedIn != "guest") return@LaunchedEffect
        if (blocked != null) {
            // Held with the account it is for: the one it names, else the one signed in now.
            deepLinkIntent.putExtra(HELD_FOR_SIDE, if (to.isNullOrBlank()) signedIn else "client-$to")
            if (switchKey != k) {
                switchKey = k
                android.widget.Toast.makeText(appContextForPush, com.legumlex.client.feature.workspace.otherDoorSentence(blocked), android.widget.Toast.LENGTH_LONG).show()
            }
            return@LaunchedEffect
        }
        // Held through the sign-out and the sign-in window: nothing takes it until a side is open again.
        val held = deepLinkIntent.getStringExtra(HELD_FOR_SIDE)
        if (held != null) {
            if (pushMode == com.legumlex.client.feature.workspace.Mode.Unknown) return@LaunchedEffect
            // Somebody else signed in meanwhile: it is not theirs. One for another account goes on to the switcher below.
            if (!other && !counselPush && held != signedIn) {
                handledKey = k
                return@LaunchedEffect
            }
        }
        if (other || counselPush) {
            val account = com.legumlex.client.data.auth.TokenStore(appContextForPush).accountKey()
            // Without a named contact there is nothing to wait for.
            if (other && (!counselPush || to.isNullOrBlank())) {
                handledKey = k
                com.legumlex.client.push.AccountSwitchRequest.ask()
                return@LaunchedEffect
            }
            if (!com.legumlex.client.feature.workspace.alertForAccount(to, account)) {
                if (switchKey != k && account != "guest") { switchKey = k; com.legumlex.client.push.AccountSwitchRequest.ask() }
                return@LaunchedEffect
            }
        }
        if (k != workspaceKey) {
            workspaceKey = k
            deepLinkIntent.getStringExtra("workspace")?.let { tag ->
                when (val r = com.legumlex.client.feature.workspace.takePush(tag)) {
                    com.legumlex.client.feature.workspace.PushRoute.Drop -> if (session.workspaces.value != null) session.say(com.legumlex.client.feature.workspace.PUSH_GONE_NOTE)
                    // Still a hint at a cold start (Unknown): the opening honours it.
                    is com.legumlex.client.feature.workspace.PushRoute.Open -> if (session.mode.value == r.mode) {
                        if (r.mode == com.legumlex.client.feature.workspace.Mode.Portal) com.legumlex.client.feature.board.BoardHub.hide() else com.legumlex.client.feature.board.BoardHub.clear()
                        if (r.told) session.say(com.legumlex.client.feature.workspace.pushOpenedNote(r.mode))
                    }
                    com.legumlex.client.feature.workspace.PushRoute.Stay -> Unit
                }
            }
        }
        // REQ-087 A5: the link itself waits until Splash has settled the workspace.
        when (com.legumlex.client.feature.workspace.linkHold(currentRoute, com.legumlex.client.feature.workspace.WorkspaceSession.mode.value, keep = counselPush && !to.isNullOrBlank(), account = com.legumlex.client.data.auth.TokenStore(appContextForPush).accountKey())) {
            com.legumlex.client.feature.workspace.LinkHold.Wait -> return@LaunchedEffect
            com.legumlex.client.feature.workspace.LinkHold.Go -> {
                // REQ-178: a counsel tap is followed here only, by a bare intent: the notification's own flags would restart the task.
                val uri = deepLinkIntent.data ?: if (counselPush) android.net.Uri.parse(com.legumlex.client.feature.board.counselDeepLink(
                    deepLinkIntent.getStringExtra("route"), deepLinkIntent.getStringExtra("order_id"))) else null
                // One's own link while another's workspace is read: that workspace is left first, or the own page would ask with ?w=.
                // Only here, once the link is really followed: a push for another account that is declined leaves the pages as they are.
                if (uri != null) com.legumlex.client.feature.associate.AssocSession.leaveIfReading()
                if (uri != null) navController.handleDeepLink(if (counselPush) Intent().setData(uri) else deepLinkIntent)
                // REQ-178: opening the alert reads it; the server's answer sets the bell.
                val row = deepLinkIntent.getStringExtra(com.legumlex.client.feature.board.PUSH_ALERT_ROW)?.toIntOrNull() ?: 0
                if (counselPush && row > 0) {
                    val hub = com.legumlex.client.feature.board.BoardHub
                    readScope.launch { com.legumlex.client.feature.board.BoardRepository(appContextForPush).markAlertsRead(listOf(row)).onSuccess { hub.setAlertsUnread(it) } }
                }
            }
            com.legumlex.client.feature.workspace.LinkHold.Drop -> Unit
        }
        handledKey = k
    }

    // The server ended the sign-in (expired, or revoked): forget it here and
    // return to sign-in, unless already in the sign-in flow.
    val appContext = androidx.compose.ui.platform.LocalContext.current.applicationContext
    LaunchedEffect(Unit) {
        val auth = com.legumlex.client.data.auth.AuthRepository(
            com.legumlex.client.data.api.ApiClient.get(appContext),
            com.legumlex.client.data.auth.TokenStore(appContext),
            appContext.cacheDir,
        )
        com.legumlex.client.data.auth.SessionEvents.ended.collect {
            auth.forget()
            val here = navController.currentDestination?.route
            if (here !in setOf(Route.Splash.path, Route.Login.path, Route.Register.path, Route.AddCounsel.path)) {
                navController.navigate(Route.Login.path) {
                    popUpTo(0) { inclusive = true }
                    launchSingleTop = true
                }
            }
        }
    }

    // App-wide unread badge: read on a signed-in screen at most once a minute
    // as the route changes, and on every return to the app. The Notifications
    // screen keeps the hub current itself as things are read.
    val context = androidx.compose.ui.platform.LocalContext.current
    val unreadCount by com.legumlex.client.feature.notifications.NotificationHub.unread.collectAsState()
    var lastUnreadAt by remember { mutableStateOf(0L) }
    var resumes by remember { mutableStateOf(0) }
    val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    androidx.compose.runtime.DisposableEffect(lifecycleOwner) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, e ->
            if (e == androidx.lifecycle.Lifecycle.Event.ON_RESUME) resumes++
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    LaunchedEffect(resumes) { lastUnreadAt = 0L }
    LaunchedEffect(currentRoute, resumes) {
        val now = System.currentTimeMillis()
        if (!lead && showAppFooter(currentRoute) && now - lastUnreadAt >= 60_000L) {
            lastUnreadAt = now
            com.legumlex.client.feature.notifications.NotificationHub.refresh(context)
        }
    }
    // The signed-in contact, for the header's initials: fetched once a
    // signed-in screen is reached, and again after a fresh sign-in.
    LaunchedEffect(currentRoute, profile) {
        if (!lead && profile == null && showAppFooter(currentRoute)) {
            com.legumlex.client.feature.profile.ProfileHub.refresh(context)
        }
    }

    // The Daily Board: asked of the server once the profile is read (a contact
    // without the board's permission is not asked); until it answers, nothing shows.
    val boardAccess by com.legumlex.client.feature.board.BoardHub.access.collectAsState()
    val boardUnreachable by com.legumlex.client.feature.board.BoardHub.unreachable.collectAsState()
    // Waiting for the answer is bounded: after 10 s with nothing known, the server is said to be unreachable (Home shows its error with Try Again,
    // and the shell its chrome); Try Again, which clears the flag, starts the wait again.
    LaunchedEffect(boardAccess, boardUnreachable, lead) {
        if (!lead && boardAccess is com.legumlex.client.feature.board.BoardAccess.Unknown && !boardUnreachable) {
            kotlinx.coroutines.delay(com.legumlex.client.feature.board.BOARD_WAIT_MS)
            com.legumlex.client.feature.board.BoardHub.markUnreachable()
        }
    }

    // The Counsel workspace (REQ-008): when the server says so, the header, the bar and Home are the counsel's own.
    val wsMode by com.legumlex.client.feature.workspace.WorkspaceSession.mode.collectAsState()
    // Keyed on the workspace too: a change of side on Home is told only by the mode.
    LaunchedEffect(currentRoute, profile, lead, wsMode) {
        if (!lead && boardAccess is com.legumlex.client.feature.board.BoardAccess.Unknown && showAppFooter(currentRoute)) {
            com.legumlex.client.feature.board.BoardHub.refresh(context)
        }
    }
    // A workspace added or removed: said once on arrival, never a silent swap (the chooser shows its own).
    // REQ-184: the Counsel Workspace went while the app was open: nothing of any side stays up.
    val noneYet = com.legumlex.client.feature.workspace.WorkspaceSession.noneYet
    LaunchedEffect(noneYet, currentRoute) {
        if (noneYet && showAppFooter(currentRoute)) navController.navigate(Route.NoWorkspace.path) { popUpTo(0) { inclusive = true } }
    }
    val wsNote by com.legumlex.client.feature.workspace.WorkspaceSession.note.collectAsState()
    LaunchedEffect(wsNote, currentRoute) {
        if (wsNote.isNotBlank() && currentRoute != null && currentRoute != Route.Splash.path) {
            android.widget.Toast.makeText(context, wsNote, android.widget.Toast.LENGTH_LONG).show()
            com.legumlex.client.feature.workspace.WorkspaceSession.noteShown()
        }
    }
    // Back at the front: a workspace added or removed meanwhile is noticed (a note), and the Counsel one gone moves to the Portal.
    LaunchedEffect(resumes) {
        if (!lead && wsMode != com.legumlex.client.feature.workspace.Mode.Unknown && currentRoute != Route.Splash.path && currentRoute != Route.Login.path)
            com.legumlex.client.feature.workspace.syncWorkspaces(context)
    }
    // The opening could not learn the workspaces (no answer in time): ask again once the app is up.
    // Not in the effect's own scope: a tab tapped meanwhile must not cancel it. Try Again (which clears boardUnreachable) asks again.
    var asking by remember { mutableStateOf(false) }
    LaunchedEffect(wsMode, currentRoute, boardUnreachable) {
        if (com.legumlex.client.feature.workspace.lateAskDue(lead, asking, wsMode, showAppFooter(currentRoute))) {
            asking = true
            readScope.launch {
                try {
                    com.legumlex.client.feature.workspace.WorkspaceSession.open(com.legumlex.client.data.api.ApiClient.get(context), com.legumlex.client.data.auth.TokenStore(context.applicationContext))
                } finally { asking = false }
            }
        }
    }
    // Moved out of Counsel by the server (not by choosing): back to the Portal's Home.
    var lastMode by remember { mutableStateOf(wsMode) }
    LaunchedEffect(wsMode) {
        val was = lastMode; lastMode = wsMode
        if (was == com.legumlex.client.feature.workspace.Mode.Counsel && wsMode == com.legumlex.client.feature.workspace.Mode.Portal &&
            currentRoute != null && currentRoute != Route.Home.path) {
            navController.navigate(Route.Home.path) { popUpTo(0) { inclusive = true } }
        }
    }
    // A refusal is asked again when the app comes back to the front (at most once a minute): one odd answer never lasts.
    var lastBoardAsk by remember { mutableStateOf(0L) }
    LaunchedEffect(resumes) {
        val now = System.currentTimeMillis()
        if (!lead && com.legumlex.client.feature.board.reaskOnResume(boardAccess, boardUnreachable) && showAppFooter(currentRoute) && now - lastBoardAsk >= 60_000L) {
            lastBoardAsk = now
            com.legumlex.client.feature.board.BoardHub.refresh(context)
        }
    }
    val counsel = !lead && com.legumlex.client.feature.board.counselChromeFor(boardAccess, wsMode)
    // REQ-087 A6: the Counsel bell's badge is the server's unread count, asked on a route change or a return (at most once a minute).
    val alertsUnread by com.legumlex.client.feature.board.BoardHub.alertsUnread.collectAsState()
    val eyeCount by com.legumlex.client.feature.board.BoardHub.eye.collectAsState()
    var lastAlertsAt by remember { mutableStateOf(0L) }
    LaunchedEffect(currentRoute, resumes, counsel) {
        val now = System.currentTimeMillis()
        if (counsel && showAppFooter(currentRoute) && now - lastAlertsAt >= 60_000L) {
            lastAlertsAt = now
            com.legumlex.client.feature.board.BoardHub.refreshAlerts(context)
        }
    }
    // Waiting only while the server is still being asked: once it could not be reached the portal chrome (and its bottom bar) shows.
    val waiting = !lead && !boardUnreachable && com.legumlex.client.feature.board.workspaceUnknownFor(boardAccess, wsMode)
    var confirmSignOut by remember { mutableStateOf(false) }
    val signOutScope = androidx.compose.runtime.rememberCoroutineScope()
    if (confirmSignOut) com.legumlex.client.feature.board.SignOutDialog(
        onDismiss = { confirmSignOut = false },
        onConfirm = {
            confirmSignOut = false
            signOutScope.launch {
                com.legumlex.client.data.auth.AuthRepository(
                    com.legumlex.client.data.api.ApiClient.get(context), com.legumlex.client.data.auth.TokenStore(context.applicationContext), context.cacheDir,
                ).signOut()
                navController.navigate(Route.Login.path) { popUpTo(0) { inclusive = true }; launchSingleTop = true }
            }
        },
    )

    // A counsel-only account whose workspace is paused: the paused screen and Sign Out, as on the web (not the Client Portal).
    val wsList by com.legumlex.client.feature.workspace.WorkspaceSession.workspaces.collectAsState()
    val serverPaused by com.legumlex.client.feature.board.BoardHub.paused.collectAsState()
    val paused = !lead && (com.legumlex.client.feature.workspace.isWorkspacePaused(wsList, wsMode) || serverPaused) && currentRoute != Route.Splash.path &&
        // An office opened from that page is read under it.
        currentRoute?.substringBefore("?") != "associate" && currentRoute != Route.Login.path

    // REQ-103: the Counsel credit wall is a drawer over the workspace that cannot be closed (Amendment 3; the header, with the chooser and Sign Out, stays above it); a pending, paused or suspended
    // counsel is exempt on the server and never gets `wall`.
    val wallFlag by com.legumlex.client.feature.board.BoardHub.wallFlag.collectAsState()
    val creditView by com.legumlex.client.feature.board.BoardHub.view.collectAsState()
    val depositHold by com.legumlex.client.feature.board.BoardHub.depositHold.collectAsState()
    val walled = counsel && !paused && (creditView.wall || wallFlag)
    // REQ-118: See Plans (on the wall and the credit refusals) opens the Plan screen; the wall steps aside there.
    com.legumlex.client.feature.board.BoardHub.openPlans = { navController.navigate(Route.BoardPlan.path) { launchSingleTop = true } }

    // REQ-089: the first-run tour (once per person and mode) and the hint cards. The notification rationale of REQ-087 waits for the tour.
    val tourPrefs = remember { com.legumlex.client.tour.SharedTourPrefs(context) }
    val tourRegistry = remember { com.legumlex.client.tour.TourRegistry() }
    var tourAccount by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(currentRoute, profile, lead) {
        tourAccount = com.legumlex.client.data.auth.TokenStore(appContext).accountKey().takeIf { it != "guest" }
    }
    // REQ-118: restore on sign-in and app start: owned Play plan purchases the server has not acknowledged are sent to it.
    val planPlay = creditView.plan?.play
    LaunchedEffect(counsel, planPlay?.productId, tourAccount) {
        val a = tourAccount
        if (counsel && planPlay != null && a != null) com.legumlex.client.feature.board.PlanRestore.run(appContext, a, planPlay)
    }
    val tourMode = com.legumlex.client.tour.tourModeOf(lead, counsel)
    var tourSteps by remember { mutableStateOf<List<com.legumlex.client.tour.TourStep>>(emptyList()) }
    var tourIndex by remember { mutableStateOf(0) }
    var tourReplay by remember { mutableStateOf(false) }
    var tourSaved by remember { mutableStateOf(0) }
    val tourOpen = tourSteps.isNotEmpty()
    val tourSettled = !waiting && wsMode != com.legumlex.client.feature.workspace.Mode.Unknown && showAppFooter(currentRoute) && !paused
    val tourIsDue = tourSaved >= 0 && tourAccount?.let { com.legumlex.client.tour.tourDue(tourPrefs, tourMode, it) } == true && tourSettled
    // A change of person, mode or screen state closes an open tour; sign-out never waits on it.
    LaunchedEffect(tourMode, tourAccount, tourSettled) { tourSteps = emptyList() }
    val tourStart = com.legumlex.client.tour.tourShouldStart(tourIsDue, tourSettled, currentRoute, tourMode, tourOpen)
    LaunchedEffect(tourStart, tourMode) {
        if (!tourStart) return@LaunchedEffect
        kotlinx.coroutines.delay(700) // the bar and header have placed themselves
        var steps = com.legumlex.client.tour.presentSteps(tourMode, tourRegistry.bounds.keys.toSet())
        if (steps.isEmpty()) { // one more try; then the tour counts as seen, so the permission prompt is never held back for good
            kotlinx.coroutines.delay(1_500)
            steps = com.legumlex.client.tour.presentSteps(tourMode, tourRegistry.bounds.keys.toSet())
        }
        if (steps.isNotEmpty()) { tourAccount?.let { com.legumlex.client.tour.tourBegan(tourPrefs, tourMode, it, replay = false) }; tourIndex = 0; tourReplay = false; tourSteps = steps }
        else { tourAccount?.let { com.legumlex.client.tour.tourEnded(tourPrefs, tourMode, it, replay = false) }; tourSaved++ }
    }
    val replayAsk by com.legumlex.client.tour.TourReplay.ask.collectAsState()
    var lastReplay by remember { mutableStateOf(replayAsk) }
    LaunchedEffect(replayAsk) {
        if (replayAsk == lastReplay) return@LaunchedEffect
        lastReplay = replayAsk
        val steps = com.legumlex.client.tour.presentSteps(tourMode, tourRegistry.bounds.keys.toSet())
        if (tourSettled && steps.isNotEmpty()) { tourIndex = 0; tourReplay = true; tourSteps = steps }
    }
    fun endTour() {
        tourAccount?.let { com.legumlex.client.tour.tourEnded(tourPrefs, tourMode, it, tourReplay) }
        tourSteps = emptyList(); tourSaved++
    }
    // REQ-087 A1: once, after sign-in, on a settled signed-in screen (Add Counsel returns to one too); after the tour, never with it.
    com.legumlex.client.push.AskNotificationsOnce(
        active = !lead && !waiting && wsMode != com.legumlex.client.feature.workspace.Mode.Unknown && showAppFooter(currentRoute) &&
            tourAccount != null && com.legumlex.client.tour.permissionMayAsk(tourIsDue, tourOpen),
    )

    val backDispatcher = androidx.activity.compose.LocalOnBackPressedDispatcherOwner.current?.onBackPressedDispatcher
    val manyAccounts = com.legumlex.client.feature.profile.offeredAccounts(allAccounts, sideNow).size >= 2
    // The order viewer draws edge to edge (its own bar sits under the status bar), so the shell adds no top padding there.
    // The CV opens in the same viewer (REQ-184).
    val orderViewer = currentRoute?.substringBefore("?").let { it == Route.BoardOrder.path.substringBefore("?") || it == Route.TeamCv.path.substringBefore("?") }
    val darkRoute = currentRoute?.substringBefore("?") == Route.BoardSheet.path.substringBefore("?") || orderViewer
    androidx.compose.runtime.CompositionLocalProvider(com.legumlex.client.tour.LocalTourRegistry provides tourRegistry) {
    Box(Modifier.fillMaxSize()) {
    Scaffold(
        containerColor = if (darkRoute) com.legumlex.client.ui.theme.Zinc950 else com.legumlex.client.ui.theme.Lex.colors.background,
        // REQ-065: this Column is always a top bar to the Scaffold, which then adds no status-bar inset of its own; where the
        // header is hidden (framed wizards, the desk, the sheet) the Column keeps that inset itself, as the shell did before REQ-055;
        // not on the viewers that take it themselves (shellPadsStatusBar), which would then get it twice.
        topBar = { androidx.compose.foundation.layout.Column(if (com.legumlex.client.ui.navigation.shellPadsStatusBar(currentRoute)) Modifier.statusBarsPadding() else Modifier) {
            if (showAppHeader(currentRoute)) {
                val headerBody: @Composable () -> Unit = { AppHeader(
                    showBack = showHeaderBack(currentRoute, canPop),
                    // The system back: a wizard steps back a page before it
                    // leaves, as it does for the back gesture.
                    onBack = { backDispatcher?.onBackPressed() ?: navController.popBackStack() },
                    // The counsel's bell is their alerts (REQ-038 038.1); the client's is the Notifications list.
                    onNotifications = { navController.navigate(if (counsel) Route.BoardAlerts.path else Route.Notifications.path) { launchSingleTop = true } },
                    // REQ-048: the Digital Office moved to the Home's day row; the client's header has Sign Out in its place.
                    onOffice = null,
                    unreadCount = if (counsel) com.legumlex.client.feature.board.bellCount(alertsUnread, eyeCount) else unreadCount,
                    initials = if (lead) null else profile?.initials,
                    avatarUrl = if (lead) null else profile?.avatarUrl,
                    onProfile = { navController.navigate(Route.Profile.path) { launchSingleTop = true } },
                    onSignOut = if (!lead) ({ confirmSignOut = true }) else null,
                    showBell = !lead,
                    subtitle = com.legumlex.client.ui.navigation.headerSubtitle(lead, counsel, waiting),
                    spacedSubtitle = counsel,
                    counsel = counsel,
                    cardName = if (counsel && currentRoute != Route.Home.path) profile?.name?.let { com.legumlex.client.ui.navigation.shortName(it) } else null,
                    // Passed only when there is a second account to switch to, so the header's width rule counts only what shows.
                    accountSwitch = accountsVm?.takeIf { manyAccounts }?.let { vm -> { com.legumlex.client.feature.profile.AccountSwitch(vm) } },
                ) }
                // The Upgrade room is dark until the light is lit: the header goes dark with it (0.9 s), status bar included.
                val upgradeDark by com.legumlex.client.feature.board.UpgradeRoom.dark.collectAsState()
                val headerDark = upgradeDark && currentRoute?.substringBefore("?") == Route.Upgrade.path
                val reduced = com.legumlex.client.feature.board.rememberReducedMotion()
                androidx.compose.animation.Crossfade(headerDark, animationSpec = androidx.compose.animation.core.tween(if (reduced) 0 else 900), label = "header") { d ->
                    if (d) androidx.compose.runtime.CompositionLocalProvider(com.legumlex.client.ui.theme.LocalLexColors provides com.legumlex.client.feature.board.UpgradeRoomColors) { headerBody() } else headerBody()
                }
                // REQ-055: a demo sign-in says so under the header, on every signed-in screen.
                com.legumlex.client.feature.demo.DemoBanner()
                // REQ-085 A7: the web's notice on every counsel page while the firm has suspended paid actions.
                if (counsel) com.legumlex.client.feature.board.AccountNoticeBanner()
                // REQ-101: pending approval, trial left, low or empty credits, each from the server's own state.
                // REQ-177: not on the Team screens, where beside "All places are in use" it would read as an offer to buy one.
                if (counsel && currentRoute?.startsWith(com.legumlex.client.ui.navigation.Route.Team.path) != true) com.legumlex.client.feature.board.CreditBanners()
                // REQ-101: the one paywall sheet, for every refusal that carries the contract.
                com.legumlex.client.feature.counsel.VerifyHost()
                com.legumlex.client.feature.board.PaywallHost(onCredits = { navController.navigateTab(Route.BoardCredits.path) })
            }
        } },
        bottomBar = { if (showAppFooter(currentRoute) && !waiting && !walled) LegumBottomBar(navController, lead, counsel) },
    ) { innerPadding ->
        // The paper grain is the page's alone: the header and bottom bar are
        // solid chrome, so the three read as frame and paper. The splash and
        // sign-in draw edge to edge, under the status bar, and grain their
        // own paper (the splash has none).
        val edge = currentRoute == Route.Splash.path || currentRoute == Route.Login.path || currentRoute == Route.NoWorkspace.path || orderViewer
        // Fixed colours under the bars in either theme: the splash is black
        // (light icons); sign-in is white at the top (dark status icons) and
        // black at the foot (light navigation icons). The theme's own
        // everywhere else. Set by route, here, so one screen leaving cannot
        // undo the next one's.
        val shellView = androidx.compose.ui.platform.LocalView.current
        val upgradeDarkNow = com.legumlex.client.feature.board.UpgradeRoom.dark.collectAsState().value && currentRoute?.substringBefore("?") == Route.Upgrade.path
        val themeDark = com.legumlex.client.ui.theme.Lex.colors.isDark
        val entryDark = com.legumlex.client.feature.auth.entryDarkBars.value
        val homeDark by com.legumlex.client.feature.board.HomeBand.dark.collectAsState()
        LaunchedEffect(currentRoute, themeDark, darkRoute, counsel, upgradeDarkNow, entryDark, homeDark) {
            val window = (shellView.context as? android.app.Activity)?.window ?: return@LaunchedEffect
            val bars = androidx.core.view.WindowCompat.getInsetsController(window, shellView)
            // 3-button navigation draws its own pale scrim under the bar; the Counsel page colour should show instead.
            if (android.os.Build.VERSION.SDK_INT >= 29) window.isNavigationBarContrastEnforced = !counsel
            val splash = currentRoute == Route.Splash.path || (currentRoute == Route.Login.path && entryDark)
            // The entry window is paper in either theme: dark icons on it, once the splash's ground has gone.
            val login  = currentRoute == Route.Login.path
            // Sign In is the theme's own paper (REQ-013): bar icons follow the theme.
            bars.isAppearanceLightStatusBars = if (splash || darkRoute || upgradeDarkNow || com.legumlex.client.ui.navigation.drawsOwnDarkStatusBar(currentRoute)) false else if (login) true else !themeDark
            // The bottom bar is black: light navigation icons wherever it shows.
            bars.isAppearanceLightNavigationBars = if (currentRoute == Route.Login.path) !entryDark else if (currentRoute == Route.NoWorkspace.path) !themeDark else if (edge || darkRoute || upgradeDarkNow) false else if (showAppFooter(currentRoute) && !counsel) false else if (homeDark && currentRoute?.substringBefore("?") == "associate") false else !themeDark
        }
        // The bottom bar's Home circle rises half its height above the bar:
        // pages end above it, so nothing at their foot (a reply box, a button)
        // sits under it.
        // The counsel's main screens run behind the raised button's zone and keep their own room at the foot, so no strip shows above the bar.
        val behind = counsel && com.legumlex.client.ui.navigation.counselRunsBehindBar(currentRoute)
        val lift = if (showAppFooter(currentRoute) && !counsel) androidx.compose.ui.unit.Dp(28f) else androidx.compose.ui.unit.Dp(0f)
        val navBottom = androidx.compose.foundation.layout.WindowInsets.Companion.navigationBars.asPaddingValues().calculateBottomPadding()
        val clearance = com.legumlex.client.ui.navigation.CounselBarZone + navBottom + androidx.compose.ui.unit.Dp(8f)
        // The page's own colour and grain also fill the lift, so it reads as page, never as a lighter strip.
        // A Counsel main screen runs behind the floating bar (it keeps its own room at the foot); every other screen
        // stops above the bar as usual.
        // The associate's pages carry their own bar and its inset: padded here too, a strip showed under the bar.
        val associatePages = currentRoute?.substringBefore("?") == "associate"
        val boxPad = if (associatePages || behind && showAppFooter(currentRoute)) Modifier.padding(top = innerPadding.calculateTopPadding()) else Modifier.padding(innerPadding)
        Box(Modifier.fillMaxSize()) {
            Box(if (edge) Modifier else boxPad.background(com.legumlex.client.ui.theme.Lex.colors.background).grain()) {
                androidx.compose.runtime.CompositionLocalProvider(com.legumlex.client.ui.navigation.LocalCounselClearance provides clearance) {
                    Box(Modifier.padding(bottom = lift)) { LegumNavGraph(navController); if (com.legumlex.client.feature.board.wallShown(walled, depositHold && counsel) && currentRoute != Route.BoardPlan.path) com.legumlex.client.feature.board.CounselWall() }
                }
            }
            // REQ-089: the one-time hint of this screen, above the bar; never while a tour is open or still to come.
            if (!paused && !edge) com.legumlex.client.tour.hintKeyFor(currentRoute, counsel)?.let { h ->
                com.legumlex.client.tour.HintCard(h, tourAccount, tourOpen || tourIsDue, tourPrefs,
                    Modifier.align(androidx.compose.ui.Alignment.BottomCenter).padding(start = 16.dp, end = 16.dp, bottom = (if (behind) clearance else innerPadding.calculateBottomPadding() + lift) + 8.dp).liftsFeedbackFab())
            }
            // REQ-055: the demo's floating Feedback button, above the tab bar (or the counsel bar's zone) and the screen's own bar.
            if (!paused && !edge) com.legumlex.client.feature.demo.FeedbackFab(
                currentRoute, barRoom = if (behind) clearance else innerPadding.calculateBottomPadding() + lift, tourOpen = tourOpen,
            )
            com.legumlex.client.feature.reports.ReportsHost(account = profile)
            // Paused: covers the whole app (header and bar too) until the person signs out.
            if (paused) Box(Modifier.fillMaxSize()) {
                com.legumlex.client.feature.workspace.WorkspacePausedScreen(
                    onOffice = { com.legumlex.client.feature.associate.AssocLanding.set(it); navController.navigate(Route.Associate.build()) },
                    onWorkspaces = { navController.navigate(Route.Associate.build()) },
                    onSignOut = { confirmSignOut = true },
                )
            }
        }
    }
    if (tourOpen) com.legumlex.client.tour.TourHost(
        tourSteps, tourIndex, tourRegistry,
        onBack = { tourIndex = (tourIndex - 1).coerceAtLeast(0) },
        onNext = { if (tourIndex >= tourSteps.lastIndex) endTour() else tourIndex++ },
        onSkip = ::endTour,
    )
    }
    }
}
