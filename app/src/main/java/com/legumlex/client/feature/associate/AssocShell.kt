package com.legumlex.client.feature.associate

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Badge
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.legumlex.client.data.api.ApiClient
import com.legumlex.client.data.auth.TokenStore
import com.legumlex.client.data.team.AssociateStore
import com.legumlex.client.data.team.BoardTeam
import com.legumlex.client.data.team.TeamSession
import com.legumlex.client.data.team.Workspace
import com.legumlex.client.feature.board.BoardAlertsScreen
import com.legumlex.client.feature.board.BoardCasesListScreen
import com.legumlex.client.feature.board.BoardDates
import com.legumlex.client.feature.board.BoardHub
import com.legumlex.client.feature.board.BoardRepository
import com.legumlex.client.feature.board.BoardSheetScreen
import com.legumlex.client.feature.board.CounselCalendarScreen
import com.legumlex.client.feature.board.LocalViewOnly
import com.legumlex.client.feature.board.OrderViewerScreen
import com.legumlex.client.feature.board.boardMessage
import com.legumlex.client.feature.consultations.apiError
import com.legumlex.client.feature.board.AlertTarget
import com.legumlex.client.ui.navigation.AssociateBar
import com.legumlex.client.ui.navigation.LocalCounselClearance
import kotlinx.coroutines.launch

/**
 * The associate's app (REQ-177): its own pages, head and bar, inside one route of the app. [link] is a join link's key;
 * [toSignIn] leaves for the app's sign-in page, [exit] goes back to where the person came from.
 */
@Composable
fun AssociateShell(link: String?, exit: () -> Unit, toSignIn: () -> Unit, openOwn: () -> Unit, register: () -> Unit) {
    val context = LocalContext.current
    val nav = rememberNavController()
    val scope = rememberCoroutineScope()
    // Null until the stored sign-ins are read; `associate` is whether this phone holds an associate's own sign-in (not a counsel serving elsewhere).
    var start by rememberSaveable { mutableStateOf<String?>(null) }
    var team by remember { mutableStateOf<BoardTeam?>(null) }
    var said by remember { mutableStateOf("") }
    var associate by remember { mutableStateOf(false) }
    // A counsel who assists: the list has its own name.
    var counsel by remember { mutableStateOf(false) }
    // The app's own start (not an alert, not a link) may go straight to an office; taken once.
    var fromStart by remember { mutableStateOf(AssocLanding.takeStart() && link == null) }
    // Set once an office is on the screen here: the effect for a killed process must not take a left or refused office for a start.
    var opened by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        associate = !AssociateStore(context).read().isNullOrBlank()
        counsel = !TokenStore(context).read().isNullOrBlank()
        if (start == null) {
            if (link == null && !associate && !counsel) toSignIn() else start = if (link != null) "join/$link" else "workspaces"
        }
    }
    val first = start ?: return Spinner()

    fun go(route: String) = nav.navigate(route) { launchSingleTop = true }
    fun toWorkspaces(message: String = "") {
        said = message; team = null; AssocSession.leave()
        nav.navigate("workspaces") { popUpTo(0) { inclusive = true } }
    }
    fun signedOut(message: String) {
        scope.launch {
            AssocSession.forget(context)
            // The common entry page; a refused sign-in opens on Sign In with its sentence.
            if (message.isNotBlank()) com.legumlex.client.data.auth.SessionEvents.notice.value = message
            toSignIn()
        }
    }

    // The board's own summary says whose workspace this is and which tabs it has.
    fun summary(then: () -> Unit = {}) = scope.launch {
        val asked = TeamSession.w
        BoardRepository(context).summary()
            // The answer of a workspace already left (A, then B) is not B's.
            .onSuccess { s ->
                if (TeamSession.w != asked) return@onSuccess
                val now = s.team ?: return@onSuccess toWorkspaces()
                // A right taken away: an open order or sheet is closed, and what was kept of this workspace goes.
                if (lostRight(team?.sees, now.sees)) { asked?.let { AssocSession.dropSaved(context.cacheDir, it) }; nav.popBackStack("home", false) }
                BoardHub.set(s); team = now; opened = true; then()
            }
            // Back in the app with no signal, the pages stay; only a refusal, or a workspace not yet opened, goes back to the list.
            .onFailure { if (TeamSession.w == asked && leavesOnFailure(it.apiError().http, opening = team == null)) toWorkspaces(it.boardMessage()) }
    }
    // Only a junior's or clerk's own sign-in has an office to come back to; a counsel has their own workspace.
    fun keep(clientId: Int) { scope.launch { if (TokenStore(context).read().isNullOrBlank()) AssociateStore(context).keepOffice(clientId) } }
    fun enter(w: Workspace) { AssocSession.enter(w.clientId); keep(w.clientId); summary { go("home") } }

    // Coming back to the app: the rights are read again, as the counsel may have changed them.
    androidx.lifecycle.compose.LifecycleResumeEffect(Unit) {
        if (TeamSession.w != null && team != null) summary()
        onPauseOrDispose {}
    }

    val ended by TeamSession.ended.collectAsState()
    val endedAtStart = remember { TeamSession.ended.value }
    LaunchedEffect(ended) { if (ended != endedAtStart) signedOut("Your session has ended. Please sign in again.") }
    LaunchedEffect(Unit) {
        TeamSession.refused.collect { (code, message) ->
            if (code != "no_right") {
                TeamSession.w?.let { AssocSession.dropSaved(context.cacheDir, it) }
                toWorkspaces(message)
            }
            else {
                // An open order or sheet of a right now gone is closed, and its file deleted.
                TeamSession.w?.let { AssocSession.dropSaved(context.cacheDir, it) }
                nav.popBackStack("home", false)
                summary()
            }
        }
    }
    // A process killed with a workspace open comes back without one. A counsel goes to their own workspace, a junior or clerk to the list.
    val here = nav.currentBackStackEntryAsState().value?.destination?.route
    val inWorkspace = here?.substringBefore("/")?.substringBefore("?") in setOf("home", "calendar", "cases", "case", "alerts", "order", "sheet")
    LaunchedEffect(inWorkspace, team) { if (inWorkspace && TeamSession.w == null) { if (AssociateStore(context).read().isNullOrBlank()) exit() else { fromStart = !opened; toWorkspaces() } } }
    DisposableEffect(Unit) { onDispose { AssocSession.leaveIfReading() } }

    // REQ-177 D1: a sign-in that lands in its one open workspace.
    LaunchedEffect(Unit) { AssocLanding.take()?.let { fromStart = false; AssocSession.enter(it); keep(it); summary { go("home") } } }

    val t = team
    val tabs = tabsFor(t?.sees)
    val bar = inWorkspace && here != "order/{case}/{order}?title={title}" && here != "sheet/{date}"
    val profileHead: @Composable (String) -> Unit = { big -> TopHead("My Profile", big, showPhoto = false, onBack = { nav.popBackStack() }) }

    CompositionLocalProvider(LocalViewOnly provides true, LocalCounselClearance provides 16.dp) {
        // Without the bar, the page itself keeps clear of the system navigation.
        // The shell pads nothing here: the Home runs under the status bar in its own colour, every other page keeps clear of it.
        Column(Modifier.fillMaxSize().then(if (here == "home") Modifier else Modifier.statusBarsPadding()).then(if (bar && t != null) Modifier else Modifier.navigationBarsPadding())) {
            Box(Modifier.weight(1f).fillMaxWidth()) {
                NavHost(nav, startDestination = first) {
                    composable("join/{key}", arguments = listOf(navArgument("key") { type = NavType.StringType })) { e ->
                        val leave = { if (!nav.popBackStack()) exit() }
                        val key = e.arguments?.getString("key").orEmpty()
                        AssocJoin(key, exit = leave, signIn = toSignIn,
                            withAccount = { com.legumlex.client.feature.auth.EntryHandOver.wantJoin(key); com.legumlex.client.feature.auth.EntryHandOver.wantSignIn(); toSignIn() },
                            profile = { go("profile") }, workspaces = { toWorkspaces() })
                    }
                    composable("workspaces") {
                        // Read again: an application made here signed the person in.
                        LaunchedEffect(Unit) { associate = TokenStore(context).read().isNullOrBlank() && !AssociateStore(context).read().isNullOrBlank() }
                        // The counsel's own workspace is a card only from their own side: a client is offered no way across.
                        val side by com.legumlex.client.feature.workspace.WorkspaceSession.mode.collectAsState()
                        val own = openOwn.takeIf { counsel && side != com.legumlex.client.feature.workspace.Mode.Portal }
                        AssocWorkspaces(counsel, own, said, enter = { said = ""; enter(it) }, profile = { go("profile") }, askMobile = { go("details?ask=true") },
                            register = register, join = { go("link") },
                            straight = if (!fromStart) null else ({ m ->
                                fromStart = false
                                val to = startOffice(m, AssociateStore(context).lastOffice()).takeIf { TokenStore(context).read().isNullOrBlank() }
                                if (to != null) enter(to)
                                to != null
                            }),
                            signOut = {
                                scope.launch {
                                    if (counsel) com.legumlex.client.data.auth.AuthRepository(ApiClient.get(context), TokenStore(context.applicationContext), context.cacheDir).signOut()
                                    else AssocSession.signOut(context)
                                    signedOut("")
                                }
                                Unit
                            }.takeIf { associate || counsel })
                    }
                    composable("link") {
                        Box(Modifier.fillMaxSize().background(com.legumlex.client.feature.auth.Entry.Ink)) {
                            com.legumlex.client.feature.auth.EntryJoin({ key -> go("join/$key") }, { nav.popBackStack() }, Modifier.fillMaxSize())
                        }
                    }
                    composable("home") {
                        // REQ-184 B: who is signed in and since when, for the Home's top panel.
                        var me by remember { mutableStateOf<com.legumlex.client.data.team.Me?>(null) }
                        t?.let { w -> AssocHome(w, me?.workspaces?.firstOrNull { it.clientId == w.clientId }?.since, me?.person, { toWorkspaces() }, { go("profile") },
                            { go("cases") }, { go("calendar") }, { go("alerts") },
                            // Read with Home's own refresh, so that a connection that comes back fills the panel too.
                            reread = { scope.launch { com.legumlex.client.data.team.teamCall { ApiClient.team(context).me() }.onSuccess { me = com.legumlex.client.data.team.parseMe(it) } } }) } ?: Spinner()
                    }
                    composable("calendar") {
                        Column(Modifier.fillMaxSize().padding(top = 8.dp)) { CounselCalendarScreen(onCredits = {}, onOpenCase = { go("case/$it") }) }
                    }
                    composable("cases") {
                        Column(Modifier.fillMaxSize()) { TopHead("", "Cases", showPhoto = false, onBack = { nav.popBackStack() }); BoardCasesListScreen(onOpenCase = { go("case/$it") }) }
                    }
                    composable("case/{id}", arguments = listOf(navArgument("id") { type = NavType.IntType })) { e ->
                        val id = e.arguments?.getInt("id") ?: 0
                        t?.let { AssocCase(it, id, back = { nav.popBackStack() }, openOrder = { order, title -> go("order/$id/$order?title=" + android.net.Uri.encode(title)) }, openCase = { next -> go("case/$next") }) }
                    }
                    composable("order/{case}/{order}?title={title}", arguments = listOf(
                        navArgument("case") { type = NavType.IntType }, navArgument("order") { type = NavType.IntType }, navArgument("title") { defaultValue = "" },
                    )) { e ->
                        OrderViewerScreen(e.arguments?.getInt("case") ?: 0, e.arguments?.getInt("order") ?: 0, e.arguments?.getString("title").orEmpty().ifBlank { "Order" }) { nav.popBackStack() }
                    }
                    composable("cv/{person}?name={name}", arguments = listOf(navArgument("person") { type = NavType.IntType }, navArgument("name") { defaultValue = "" })) { e ->
                        val person = e.arguments?.getInt("person") ?: 0
                        com.legumlex.client.feature.team.counsel.CvScreen(person, e.arguments?.getString("name").orEmpty(),
                            { ApiClient.team(context).myFile("cv", person) }) { nav.popBackStack() }
                    }
                    composable("alerts") {
                        Column(Modifier.fillMaxSize()) {
                            BoardAlertsScreen(onOpen = { target ->
                                when (target) {
                                    is AlertTarget.Case -> go("case/${target.id}")
                                    else -> go("calendar")
                                }
                            })
                        }
                    }
                    composable("sheet/{date}") { e ->
                        BoardSheetScreen(e.arguments?.getString("date").orEmpty(), "Cause List", onBack = { nav.popBackStack() })
                    }
                    composable("profile") {
                        // A page of the bottom bar needs no way back; opened from the list of workspaces it has one.
                        val back: (() -> Unit)? = if (bar && t != null) null else ({ nav.popBackStack() })
                        AssocProfileScreen({ TopHead("", "My Profile", showPhoto = false, onBack = back) }, details = { go("details?ask=false") },
                            resign = { go("resign/$it") }, anotherRole = { go("join/m$it") }, delete = { go("delete") })
                    }
                    composable("details?ask={ask}", arguments = listOf(navArgument("ask") { type = NavType.BoolType; defaultValue = false })) { e ->
                        AssocDetails({ profileHead("Profile And CV") }, e.arguments?.getBoolean("ask") == true,
                            readCv = { p, name -> go("cv/$p?name=" + android.net.Uri.encode(name)) }) { nav.popBackStack() }
                    }
                    composable("delete") { AssocDelete { profileHead("Delete My Account") } }
                    composable("resign/{member}", arguments = listOf(navArgument("member") { type = NavType.IntType })) { e ->
                        AssocResign(e.arguments?.getInt("member") ?: 0) { nav.popBackStack() }
                    }
                }
            }
            if (bar && t != null) {
                fun item(tab: Tab, icon: androidx.compose.ui.graphics.vector.ImageVector, name: String) =
                    if (tab in tabs) Triple(icon, name, here == name.lowercase()) else null
                AssociateBar(
                    listOfNotNull(item(Tab.Home, Icons.Outlined.Home, "Home"), item(Tab.Calendar, Icons.Outlined.CalendarMonth, "Calendar")),
                    listOfNotNull(item(Tab.Alerts, Icons.Outlined.Notifications, "Alerts"), item(Tab.Profile, Icons.Outlined.Badge, "Profile")),
                    onTab = { name ->
                        val route = name.lowercase()
                        if (route == "profile") go(route) else nav.navigate(route) { popUpTo("home"); launchSingleTop = true }
                    },
                    onPrint = { go("sheet/" + (BoardHub.chosen.value ?: BoardDates.api(BoardDates.today()))) }.takeIf { t.sees.list && t.print },
                )
            }
        }
    }
    // A junior or clerk with one office never stops at the list: asked for notifications on its Home as well.
    com.legumlex.client.push.AskNotificationsOnce(active = associate && !counsel && here == "home")

    // Back from a junior's or clerk's Home leaves the app; the arrows lead to the choice. A counsel goes back to the list they came by.
    BackHandler(here == "home") { if (associate && !counsel) (context as? android.app.Activity)?.finish() else toWorkspaces() }
}
