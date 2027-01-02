package com.legumlex.client.ui.navigation

import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.navArgument
import androidx.navigation.navDeepLink
import com.legumlex.client.data.api.ApiClient
import com.legumlex.client.data.auth.AuthRepository
import com.legumlex.client.data.auth.TokenStore
import kotlinx.coroutines.launch
import com.legumlex.client.feature.auth.EntryHandOver
import com.legumlex.client.feature.auth.EntryScreen
import com.legumlex.client.feature.auth.SplashScreen
import com.legumlex.client.feature.calendar.CalendarScreen
import com.legumlex.client.feature.cases.CaseDetailScreen
import com.legumlex.client.feature.cases.CaseDocViewerScreen
import com.legumlex.client.feature.cases.CasesScreen
import com.legumlex.client.feature.consultations.ConsultationDetailScreen
import com.legumlex.client.feature.consultations.detail.AhcDocumentViewerScreen
import com.legumlex.client.feature.consultations.detail.DocFileViewerScreen
import com.legumlex.client.feature.digital_office.VideoLobbyScreen
import com.legumlex.client.feature.consultations.ConsultationsScreen
import com.legumlex.client.feature.desk.DeskScreen
import com.legumlex.client.feature.consultations.detail.ConversationThreadScreen
import com.legumlex.client.feature.digital_office.DoIntakeScreen
import com.legumlex.client.feature.digital_office.DoLandingScreen
import com.legumlex.client.feature.documents.VaultScreen
import com.legumlex.client.feature.finance.InvoiceDetailScreen
import com.legumlex.client.feature.finance.InvoicesScreen
import com.legumlex.client.feature.healthchecks.funnel.AhcFunnelScreen
import com.legumlex.client.feature.healthchecks.funnel.OnboardingAhcHandoffScreen
import com.legumlex.client.feature.hearings.HearingLinkScreen
import com.legumlex.client.feature.home.HomeScreen
import com.legumlex.client.feature.more.MoreScreen
import com.legumlex.client.feature.projects.ProjectDetailScreen
import com.legumlex.client.feature.projects.ProjectActivityScreen
import com.legumlex.client.feature.projects.ProjectDiscussionsScreen
import com.legumlex.client.feature.projects.ProjectFilesScreen
import com.legumlex.client.feature.projects.ProjectMilestonesScreen
import com.legumlex.client.feature.projects.ProjectsScreen
import com.legumlex.client.feature.workspace.side
import com.legumlex.client.feature.projects.TaskDetailScreen

/** Keep the side (REQ-183) and open its Home. */
private suspend fun openSide(nav: NavHostController, tokens: TokenStore, mode: com.legumlex.client.feature.workspace.Mode) {
    tokens.keepSide(mode.side)
    com.legumlex.client.feature.workspace.WorkspaceSession.set(mode)
    if (mode == com.legumlex.client.feature.workspace.Mode.Portal) com.legumlex.client.feature.board.BoardHub.hide()
    else com.legumlex.client.feature.board.BoardHub.clear()
    com.legumlex.client.feature.workspace.WorkspaceSession.entered()
    nav.navigate(Route.Home.path) { popUpTo(0) { inclusive = true } }
}

/** Home, or for a sign-in at the Counsel door with no workspace the page that says so (REQ-184). */
private fun homePath() = if (com.legumlex.client.feature.workspace.WorkspaceSession.noneYet) Route.NoWorkspace.path else Route.Home.path

@Composable
fun LegumNavGraph(navController: NavHostController) {
    val openContext = LocalContext.current
    val openScope = rememberCoroutineScope()
    // The app opens as a client (after registering, or signing in at the counsel door), on the kept side.
    fun openClient(nc: NavHostController, thenAddCounsel: Boolean = false) {
        openScope.launch {
            com.legumlex.client.feature.workspace.WorkspaceSession.open(ApiClient.get(openContext), TokenStore(openContext.applicationContext))
            nc.navigate(homePath()) { popUpTo(0) { inclusive = true } }
            // Add Counsel opens on top of the app's opening, so closing it returns there.
            if (thenAddCounsel) nc.navigate(Route.AddCounsel.path)
        }
    }
    // A lead's Register As Counsel: the entry window's counsel sign up, over their app.
    fun openCounselSignUp(nc: NavHostController) {
        com.legumlex.client.feature.auth.EntryHandOver.wantCounsel()
        nc.navigate(Route.Login.path)
    }
    // A lead's Onboard Now or Fix And Resubmit: the entry window's client sign up, over their app.
    fun openClientSignUp(nc: NavHostController) {
        com.legumlex.client.feature.auth.EntryHandOver.wantClient()
        nc.navigate(Route.Login.path)
    }
    // Where a waiting item opens (the action queue, now in Notifications).
    val navCtx = androidx.compose.ui.platform.LocalContext.current
    val actionRoutes = com.legumlex.client.feature.home.ActionRoutes(
        invoice      = { id -> navController.navigate(Route.InvoiceDetail.build(id)) },
        contract     = { _  -> navController.navigate(Route.Vault.path) },
        consultation = { id -> navController.navigate(Route.ConsultationDetail.build(id)) },
        case         = { id -> navController.navigate(Route.CaseDetail.build(id)) },
        notice       = { id -> navController.navigate(Route.NoticeDetail.build(id)) },
        task         = { id -> navController.navigate(Route.TaskDetail.build(id)) },
        project      = { id -> navController.navigate(Route.ProjectDetail.build(id)) },
        agreement    = { id -> navController.navigate(Route.RegistryAgreement.build(id)) },
        ahcFunnel    = { navController.navigate(Route.AhcFunnel.path) },
    )
    // App-wide screen transitions: a fade-through. The outgoing screen fades out over 180 ms; the incoming one fades in over 280 ms (after a short
    // overlap) and settles from 16dp below; one easing curve, no slide from the edge, the page colour under both. Reduced motion: instant cuts.
    val reducedMotion = com.legumlex.client.feature.board.rememberReducedMotion()
    val rise = with(androidx.compose.ui.platform.LocalDensity.current) { 16.dp.roundToPx() }
    val enter: androidx.compose.animation.AnimatedContentTransitionScope<androidx.navigation.NavBackStackEntry>.() -> androidx.compose.animation.EnterTransition = {
        if (reducedMotion) androidx.compose.animation.EnterTransition.None
        else fadeIn(tween(280, 90, androidx.compose.animation.core.FastOutSlowInEasing)) + androidx.compose.animation.slideInVertically(tween(280, 90, androidx.compose.animation.core.FastOutSlowInEasing)) { rise } +
            androidx.compose.animation.scaleIn(tween(280, 90, androidx.compose.animation.core.FastOutSlowInEasing), initialScale = 0.98f)
    }
    val leave: androidx.compose.animation.AnimatedContentTransitionScope<androidx.navigation.NavBackStackEntry>.() -> androidx.compose.animation.ExitTransition = {
        if (reducedMotion) androidx.compose.animation.ExitTransition.None else fadeOut(tween(180, 0, androidx.compose.animation.core.FastOutSlowInEasing))
    }
    NavHost(
        navController    = navController,
        startDestination = Route.Splash.path,
        modifier = androidx.compose.ui.Modifier.background(com.legumlex.client.ui.theme.Lex.colors.background),
        enterTransition = enter,
        exitTransition = leave,
        popEnterTransition = enter,
        popExitTransition = leave,
    ) {
        // --- Auth flow ---
        // Leaving for the entry window there is no transition: the window takes the mark on from where the splash left it.
        composable(Route.Splash.path, exitTransition = { if (targetState.destination.route == Route.Login.path) androidx.compose.animation.ExitTransition.None else leave() }) {
            // A stored sign-in opens the app where it was; the server's first
            // refusal of it (AppShell, SessionEvents) returns to sign-in.
            val context = LocalContext.current
            val tokens  = remember(context) { TokenStore(context.applicationContext) }
            val scope   = rememberCoroutineScope()
            SplashScreen(
                onTimeout = {
                    scope.launch {
                        val t0 = System.currentTimeMillis()
                        val signedIn = !tokens.read().isNullOrBlank()
                        tokens.loadRole()
                        // A lead asks the firm where they stand: approved since
                        // the last launch, the app opens as the client's.
                        var lead = signedIn && com.legumlex.client.data.auth.SessionRole.isLead
                        if (lead) {
                            val auth = AuthRepository(ApiClient.get(context), tokens, context.cacheDir)
                            // REQ-112: never cancelled (lead/me hands the client token over once; a cancelled call would lose it). The HTTP timeout bounds the wait.
                            if (auth.leadStanding() == "client") lead = false
                        }
                        // The kept side opens (REQ-183); a sign-in from before it that holds both opens Counsel (REQ-184).
                        if (signedIn && !lead) com.legumlex.client.feature.workspace.WorkspaceSession.open(ApiClient.get(context), tokens)
                        // A401 met while opening: the sign-in is over, go to sign-in (the shell skips Splash).
                        val over = signedIn && com.legumlex.client.data.auth.SessionEvents.endedSince(t0)
                        // REQ-177: no client or counsel sign-in, but a junior's or clerk's.
                        val associate = !signedIn && !com.legumlex.client.data.team.AssociateStore(context).read().isNullOrBlank()
                        val to = when { associate -> { com.legumlex.client.feature.associate.AssocLanding.fromStart(); Route.Associate.build() }; over || !signedIn -> Route.Login.path; lead -> Route.LeadHome.path; else -> homePath() }
                        if (to == Route.Login.path) { EntryHandOver.fromSplash(); com.legumlex.client.feature.auth.entryDarkBars.value = true }
                        navController.navigate(to) {
                            popUpTo(Route.Splash.path) { inclusive = true }
                        }
                    }
                }
            )
        }
        composable(Route.Login.path, enterTransition = { if (initialState.destination.route == Route.Splash.path) androidx.compose.animation.EnterTransition.None else enter() }) {
            val loginContext = LocalContext.current
            val loginScope = rememberCoroutineScope()
            EntryScreen(
                onSignedIn = { join ->
                    loginScope.launch {
                        val lead = com.legumlex.client.data.auth.SessionRole.isLead
                        if (!lead) com.legumlex.client.feature.workspace.WorkspaceSession.open(ApiClient.get(loginContext), TokenStore(loginContext.applicationContext))
                        val home = if (lead) Route.LeadHome.path else homePath()
                        navController.navigate(home) { popUpTo(0) { inclusive = true } }
                        // A lead's sign-in stays theirs; the link is for somebody with an account or none.
                        if (join != null && !lead) navController.navigate(Route.Associate.build(join))
                    }
                },
                onAsk = { navController.navigate(Route.NewConsultation.build()) },
                onCounselDone = { d -> openClient(navController, thenAddCounsel = d == com.legumlex.client.feature.counsel.CounselDone.AddCounsel) },
                onClientDone = {
                    if (com.legumlex.client.data.auth.SessionRole.isLead) navController.navigate(Route.LeadHome.path) { popUpTo(0) { inclusive = true } }
                    else openClient(navController)
                },
                onLeave = { navController.popBackStack() },
                onPutAway = { navController.navigate(Route.Login.path) { popUpTo(0) { inclusive = true } } },
                onDeskSample = { if (com.legumlex.client.BuildConfig.DEBUG) navController.navigate(Route.DeskSample.path) },
                onTeam = { link, fresh -> navController.navigate(Route.Associate.build(link)) { if (fresh) popUpTo(0) { inclusive = true } } },
            )
        }
        composable(Route.Associate.path, arguments = listOf(navArgument(Route.Associate.ARG_LINK) { type = NavType.StringType; nullable = true })) { e ->
            val teamContext = LocalContext.current
            com.legumlex.client.feature.associate.AssociateShell(
                link = e.arguments?.getString(Route.Associate.ARG_LINK),
                exit = { if (!navController.popBackStack()) navController.navigate(Route.Login.path) { popUpTo(0) { inclusive = true } } },
                toSignIn = { navController.navigate(Route.Login.path) { popUpTo(0) { inclusive = true } } },
                openOwn = { openScope.launch { openSide(navController, TokenStore(teamContext.applicationContext), com.legumlex.client.feature.workspace.Mode.Counsel) } },
                // The counsel sign up, over the associate's page: Close or Back comes back to it.
                register = { openCounselSignUp(navController) },
            )
        }
        composable(Route.NoWorkspace.path) {
            com.legumlex.client.feature.auth.NoWorkspaceScreen(
                openOwn = { navController.navigate(Route.AddCounsel.path) },
                join = { key -> navController.navigate(Route.Associate.build(key)) },
                office = { com.legumlex.client.feature.associate.AssocLanding.set(it); navController.navigate(Route.Associate.build()) },
                workspaces = { navController.navigate(Route.Associate.build()) },
                entered = { navController.navigate(homePath()) { popUpTo(0) { inclusive = true } } },
                signedOut = { navController.navigate(Route.Login.path) { popUpTo(0) { inclusive = true } } },
            )
        }
        composable(Route.DeskSample.path) {
            if (com.legumlex.client.BuildConfig.DEBUG) com.legumlex.client.feature.desk.DeskSampleScreen(onClose = { navController.popBackStack() })
        }
        composable(Route.AddCounsel.path) {
            val addContext = LocalContext.current
            com.legumlex.client.feature.workspace.AddCounselScreen(
                onClose = { navController.popBackStack() },
                // They asked for the workspace: it opens.
                onAdded = { msg ->
                    val session = com.legumlex.client.feature.workspace.WorkspaceSession
                    session.say(msg)
                    val can = session.workspaces.value?.counsel?.enterable == true
                    // From "No workspace yet." the Client Area is never opened: back to it, and it opens the workspace once it may be.
                    if (!can && session.noneYet) navController.popBackStack()
                    else openScope.launch {
                        openSide(navController, TokenStore(addContext.applicationContext),
                            if (can) com.legumlex.client.feature.workspace.Mode.Counsel else com.legumlex.client.feature.workspace.Mode.Portal)
                    }
                },
            )
        }
        // --- A lead's app (owner, 2026-10-20) ---
        composable(Route.LeadHome.path) {
            com.legumlex.client.feature.lead.LeadHomeScreen(
                onAsk            = { navController.navigate(Route.NewConsultation.build()) },
                onAgreementCheck = { navController.navigate(Route.LeadAhc.path) },
                onEnquiries      = { navController.navigateTab(Route.LeadEnquiries.path) },
                onOpenAccount    = { openClientSignUp(navController) },
                // Approved: lead/me has already handed over the client's token
                // and retired the lead's, so the client app opens at once.
                onBecameClient   = { navController.navigate(Route.Home.path) { popUpTo(0) { inclusive = true } } },
                onRegisterCounsel = { openCounselSignUp(navController) },
            )
        }
        composable(Route.LeadEnquiries.path) {
            com.legumlex.client.feature.lead.LeadEnquiriesScreen(
                onOpen = { hash -> navController.navigate(Route.LeadThread.build(hash)) },
                onAsk  = { navController.navigate(Route.NewConsultation.build()) },
            )
        }
        composable(
            Route.LeadThread.path,
            arguments = listOf(navArgument(Route.LeadThread.ARG) { type = NavType.StringType }),
        ) { entry ->
            com.legumlex.client.feature.lead.LeadThreadScreen(entry.arguments?.getString(Route.LeadThread.ARG).orEmpty())
        }
        composable(Route.LeadAhc.path) {
            com.legumlex.client.feature.lead.LeadAhcScreen(
                onClose     = { navController.popBackStack() },
                onEnquiries = { navController.navigateTab(Route.LeadEnquiries.path) },
            )
        }
        composable(Route.LeadMore.path) {
            val context = LocalContext.current
            val auth    = remember(context) { AuthRepository(ApiClient.get(context), TokenStore(context.applicationContext), context.cacheDir) }
            val scope   = rememberCoroutineScope()
            com.legumlex.client.feature.lead.LeadMoreScreen(onSignOut = {
                scope.launch {
                    auth.signOut()
                    navController.navigate(Route.Login.path) { popUpTo(0) { inclusive = true }; launchSingleTop = true }
                }
            })
        }

        // --- Main shell (bottom-nav tabs) ---
        composable(Route.Home.path) {
            // The Counsel workspace (REQ-008) when the server says so: its Today is this tab's page.
            // Until the server has answered for a contact who may have the board, a wait, so the
            // firm's Home never flashes for counsel.
            val access by com.legumlex.client.feature.board.BoardHub.access.collectAsState()
            val wsMode by com.legumlex.client.feature.workspace.WorkspaceSession.mode.collectAsState()
            if (com.legumlex.client.feature.board.counselChromeFor(access, wsMode)) {
                com.legumlex.client.feature.board.CounselHomeScreen(
                    onOpenCalendar = { navController.navigateTab(Route.CounselCalendar.path) },
                    onOpenCases = { navController.navigate(Route.BoardCases.path) },
                    onOpenCredits = { navController.navigateTab(Route.BoardCredits.path) },
                    onOpenCase = { id -> navController.navigate(Route.BoardCase.build(id)) },
                )
            } else if (access is com.legumlex.client.feature.board.BoardAccess.Unknown) {
                // Still asking: a spinner; once the server could not be reached (the attempt failed, or 10 s passed): Home's own error block with Try Again.
                val unreachable by com.legumlex.client.feature.board.BoardHub.unreachable.collectAsState()
                val boardCtx = LocalContext.current
                val boardScope = rememberCoroutineScope()
                if (com.legumlex.client.feature.board.boardWait(access, unreachable) == com.legumlex.client.feature.board.BoardWait.Unreachable) {
                    com.legumlex.client.feature.home.HomeError(
                        message = "The server could not be reached. Please check your connection and try again.", denied = false,
                        onRetry = { boardScope.launch { com.legumlex.client.feature.board.BoardHub.retry(boardCtx) } },
                    )
                } else androidx.compose.foundation.layout.Box(
                    androidx.compose.ui.Modifier.fillMaxSize(), contentAlignment = androidx.compose.ui.Alignment.Center,
                ) { androidx.compose.material3.CircularProgressIndicator(strokeWidth = 2.dp, color = com.legumlex.client.ui.theme.Lex.colors.mutedForeground) }
            } else HomeScreen(
                onOpenLitigation   = { navController.navigate(Route.Matters.path) },
                onOpenProjects     = { navController.navigate(Route.Projects.path) },
                onOpenRegistry     = { navController.navigate(Route.Registry.path) },
                onOpenConsultations = { navController.navigateTab(Route.Consultations.path) },
                onOpenCalendar     = { navController.navigate(Route.Calendar.path) },
                onOpenInvoice      = { id -> navController.navigate(Route.InvoiceDetail.build(id)) },
                onOpenContract     = { _  -> navController.navigate(Route.Vault.path) },
                onOpenConsultation = { id -> navController.navigate(Route.ConsultationDetail.build(id)) },
                onOpenVideoLobby   = { id -> navController.navigate(Route.VideoLobby.build(id)) },
                onOpenCase         = { id -> navController.navigate(Route.CaseDetail.build(id)) },
                onOpenNotice       = { id -> navController.navigate(Route.NoticeDetail.build(id)) },
                onOpenAgreement    = { id -> navController.navigate(Route.RegistryAgreement.build(id)) },
                onOpenTask         = { id -> navController.navigate(Route.TaskDetail.build(id)) },
                onOpenProject      = { id -> navController.navigate(Route.ProjectDetail.build(id)) },
                onAskNew           = { navController.navigate(Route.NewConsultation.build()) },
                onWalkInDigitalOffice = { navController.navigate(Route.DoIntake.build()) },
                onOpenDigitalOffice = { navController.navigate(Route.DigitalOffice.path) { launchSingleTop = true } },
                onOpenChamberLanding  = { id -> navController.navigate(Route.DoLanding.build(id)) },
                onStartDoSessionWith  = { advocateId ->
                    navController.navigate(Route.DoIntake.build(advocateId))
                },
                onStartAgreementHealthCheckup = { navController.navigate(Route.AhcFunnel.path) },
                onStartLegalNotice = { navController.navigate(Route.Notices.path) },
            )
        }
        composable(Route.Matters.path) {
            CasesScreen(
                onOpenCase = { id -> navController.navigate(Route.CaseDetail.build(id)) },
                onOpenNotices = { navController.navigate(Route.Notices.path) },
            )
        }
        composable(Route.Notices.path) {
            com.legumlex.client.feature.notices.NoticesScreen(
                onBack = { navController.popBackStack() },
                onOpen = { id -> navController.navigate(Route.NoticeDetail.build(id)) },
            )
        }
        composable(
            route = Route.NoticeDetail.path,
            arguments = listOf(navArgument(Route.NoticeDetail.ARG) { type = NavType.StringType }),
        ) { entry ->
            val nid = entry.arguments?.getString(Route.NoticeDetail.ARG).orEmpty()
            com.legumlex.client.feature.notices.NoticeDetailScreen(
                noticeId = nid,
                onBack = { navController.popBackStack() },
                onMessageAdvocate = { cid -> navController.navigate(Route.ConsultationDetail.build(cid)) },
                onOpen = { id -> navController.navigate(Route.NoticeDetail.build(id)) },
                onOpenDocument = { ownerNoticeId, fileId, name ->
                    navController.navigate(Route.NoticeDocViewer.build(ownerNoticeId, fileId, name))
                },
                onOpenCase = { id -> navController.navigate(Route.CaseDetail.build(id)) },
            )
        }
        composable(
            route = Route.NoticeDocViewer.path,
            arguments = listOf(
                navArgument(Route.NoticeDocViewer.ARG_NOTICE) { type = NavType.StringType },
                navArgument(Route.NoticeDocViewer.ARG_FILE) { type = NavType.StringType },
                navArgument(Route.NoticeDocViewer.ARG_NAME) { type = NavType.StringType; defaultValue = "" },
            ),
        ) { entry ->
            com.legumlex.client.feature.notices.NoticeDocViewerScreen(
                noticeId = entry.arguments?.getString(Route.NoticeDocViewer.ARG_NOTICE).orEmpty(),
                fileId = entry.arguments?.getString(Route.NoticeDocViewer.ARG_FILE).orEmpty(),
                fileName = entry.arguments?.getString(Route.NoticeDocViewer.ARG_NAME),
                onBack = { navController.popBackStack() },
            )
        }
        composable(Route.Notifications.path) {
            com.legumlex.client.feature.notifications.NotificationsScreen(
                onBack = { navController.popBackStack() },
                onOpen = { n ->
                    // A queue item opens where the queue opened it.
                    n.action?.let { com.legumlex.client.feature.home.openActionItem(navCtx, it, actionRoutes); return@NotificationsScreen }
                    // A firm announcement is read where it stands (tapping marks it read).
                    if (n.link.isBlank() && n.type == com.legumlex.client.feature.notifications.NotifType.GENERAL) return@NotificationsScreen
                    // A matter waiting on the client opens itself.
                    n.link.removePrefix("consultation/").takeIf { n.link.startsWith("consultation/") }?.let {
                        navController.navigate(Route.ConsultationDetail.build(it)); return@NotificationsScreen
                    }
                    // The feed holds only firm announcements and items waiting on
                    // the client; an item whose consultation isn't shared yet
                    // opens the consultations list.
                    if (n.type == com.legumlex.client.feature.notifications.NotifType.ATTENTION) {
                        navController.navigateTab(Route.Consultations.path)
                    }
                },
            )
        }
        composable(Route.Consultations.path) {
            ConsultationsScreen(
                onOpenConsultation = { id ->
                    navController.navigate(Route.ConsultationDetail.build(id))
                },
                onNewConsultation = {
                    navController.navigate(Route.NewConsultation.build())
                },
            )
        }

        composable(
            route = Route.NewConsultation.path,
            arguments = listOf(
                navArgument(Route.NewConsultation.ARG) {
                    type = NavType.StringType; nullable = true; defaultValue = null
                },
            ),
        ) { deskEntry ->
            // Consult: the Legum Lex desk, as a client signed in to the portal
            // meets it (feature/desk). It replaced the three-step request form;
            // every way in to a new consultation arrives here.
            // A lead's desk ends in their enquiries, not a client's consultations.
            // Read when used: a guest signs in partway, as a lead or a client.
            val lead = { com.legumlex.client.data.auth.SessionRole.isLead }
            val deskCtx = LocalContext.current
            val tokens = remember(deskCtx) { TokenStore(deskCtx.applicationContext) }
            val scope = rememberCoroutineScope()
            // Leaving the desk: a guest who signed in in it goes to their Home
            // (the sign-in screen beneath is no longer theirs); otherwise back.
            val leave: (() -> Unit) -> Unit = { then ->
                scope.launch {
                    val signedIn = !tokens.read().isNullOrBlank()
                    if (signedIn && navController.previousBackStackEntry?.destination?.route == Route.Login.path) {
                        navController.navigate(if (lead()) Route.LeadHome.path else Route.Home.path) { popUpTo(0) { inclusive = true } }
                    } else navController.popBackStack()
                    then()
                }
            }
            DeskScreen(
                onClose = { leave {} },
                onOpenMatters = {
                    leave { navController.navigateTab(if (lead()) Route.LeadEnquiries.path else Route.Consultations.path) }
                },
                onOpenConsultation = { id ->
                    leave {
                        if (lead()) navController.navigateTab(Route.LeadEnquiries.path)
                        else navController.navigate(Route.ConsultationDetail.build(id.toString()))
                    }
                },
                // "Have an agreement read": the app's Agreement Check (a lead's
                // is the website's, under the lead's token).
                onAgreement = { navController.navigate(if (lead()) Route.LeadAhc.path else Route.AhcFunnel.path) },
                onAgreements = { navController.navigate(Route.Registry.path) },
                // Opening an account is the entry window's (REQ-158): the desk only takes the person there.
                onOpenForm = { openClientSignUp(navController) },
                onOpenCounselForm = { openCounselSignUp(navController) },
            )
        }
        composable(Route.DigitalOffice.path) {
            com.legumlex.client.feature.digital_office.DigitalOfficeScreen(
                onWalkIn           = { id -> navController.navigate(Route.DoIntake.build(id)) },
                onOpenLanding      = { id -> navController.navigate(Route.DoLanding.build(id)) },
                onOpenConsultation = { id -> navController.navigate(Route.ConsultationDetail.build(id)) },
                onAskAdvocate      = { navController.navigate(Route.NewConsultation.build()) },
            )
        }
        composable(Route.Registry.path) {
            com.legumlex.client.feature.workspace.WorkspaceGate("registry", { navController.navigate(Route.Home.path) { popUpTo(0) { inclusive = true } } }) {
                com.legumlex.client.feature.registry.RegistryScreen(
                    onOpenAgreement = { id -> navController.navigate(Route.RegistryAgreement.build(id)) },
                )
            }
        }
        composable(
            route     = Route.RegistryAgreement.path,
            arguments = listOf(navArgument(Route.RegistryAgreement.ARG) { type = NavType.StringType }),
        ) {
            com.legumlex.client.feature.workspace.WorkspaceGate("registry", { navController.navigate(Route.Home.path) { popUpTo(0) { inclusive = true } } }) { com.legumlex.client.feature.registry.RegistryAgreementScreen() }
        }
        // --- The advocate's Counsel workspace (Today is Home; Credits; the case and the sheet) ---
        composable(
            Route.BoardAlerts.path + "?tab={tab}",
            arguments = listOf(navArgument("tab") { type = NavType.StringType; defaultValue = "alerts" }),
            deepLinks = listOf(navDeepLink { uriPattern = com.legumlex.client.feature.board.COUNSEL_ALERTS_LINK }),
        ) { entry ->
            com.legumlex.client.feature.board.BoardAlertsScreen(startOnEye = com.legumlex.client.feature.board.isEyeTab(entry.arguments?.getString("tab")), onOpen = { t ->
                when (t) {
                    com.legumlex.client.feature.board.AlertTarget.Today -> navController.navigateTab(Route.CounselCalendar.path)
                    is com.legumlex.client.feature.board.AlertTarget.Case -> navController.navigate(Route.BoardCase.build(t.id, t.order))
                    com.legumlex.client.feature.board.AlertTarget.Credits -> navController.navigateTab(Route.BoardCredits.path)
                    com.legumlex.client.feature.board.AlertTarget.Profile -> navController.navigate(Route.Profile.path) { launchSingleTop = true }
                }
            })
        }
        // A counsel alert's tap (REQ-038 038.1): legumlex://counsel/today or legumlex://counsel/case/{id}.
        composable(Route.CounselCalendar.path, deepLinks = listOf(navDeepLink { uriPattern = "legumlex://counsel/today" })) {
            com.legumlex.client.feature.board.CounselCalendarScreen(
                onCredits = { navController.navigateTab(Route.BoardCredits.path) },
                onOpenCase = { id -> navController.navigate(Route.BoardCase.build(id)) },
                onAlerts = { navController.navigate(Route.BoardAlerts.path + "?tab=eye") { launchSingleTop = true } },
            )
        }
        composable(Route.BoardCases.path) {
            com.legumlex.client.feature.board.BoardCasesListScreen(
                onOpenCase = { id -> navController.navigate(Route.BoardCase.build(id)) },
            )
        }
        composable(Route.Upgrade.path) { com.legumlex.client.feature.board.UpgradeScreen() }
        composable(Route.Team.path, deepLinks = listOf(navDeepLink { uriPattern = "legumlex://counsel/team" })) {
            com.legumlex.client.feature.team.counsel.TeamScreen(onOpen = { kind, member -> navController.navigate(if (kind == "resume") Route.TeamApplication.build(member) else Route.TeamPerson.build(kind, member)) })
        }
        composable(Route.TeamPerson.path, arguments = listOf(navArgument("kind") { type = NavType.StringType }, navArgument("member") { type = NavType.IntType })) { entry ->
            com.legumlex.client.feature.team.counsel.TeamPersonScreen(
                kind = entry.arguments?.getString("kind").orEmpty(), member = entry.arguments?.getInt("member") ?: 0,
                onBack = { navController.popBackStack() }, onCv = { p, name -> navController.navigate(Route.TeamCv.build(p, android.net.Uri.encode(name))) },
            )
        }
        composable(Route.TeamApplication.path, arguments = listOf(navArgument("member") { type = NavType.IntType })) { entry ->
            com.legumlex.client.feature.team.counsel.TeamPersonScreen(
                kind = "resume", member = entry.arguments?.getInt("member") ?: 0,
                onBack = { navController.popBackStack() }, onCv = { p, name -> navController.navigate(Route.TeamCv.build(p, android.net.Uri.encode(name))) },
            )
        }
        composable(Route.TeamCv.path, arguments = listOf(navArgument("person") { type = NavType.IntType }, navArgument("name") { defaultValue = "" })) { entry ->
            val person = entry.arguments?.getInt("person") ?: 0
            val context = androidx.compose.ui.platform.LocalContext.current
            com.legumlex.client.feature.team.counsel.CvScreen(person, entry.arguments?.getString("name").orEmpty(),
                { com.legumlex.client.data.api.ApiClient.team(context).teamFile("cv", person) }) { navController.popBackStack() }
        }
        composable(
            Route.BoardCase.path,
            arguments = listOf(
                navArgument(Route.BoardCase.ARG) { type = NavType.IntType },
                navArgument(Route.BoardCase.ARG_ORDER) { type = NavType.IntType; defaultValue = 0 },
            ),
            deepLinks = listOf(navDeepLink { uriPattern = "legumlex://counsel/case/{${Route.BoardCase.ARG}}?order={${Route.BoardCase.ARG_ORDER}}" }),
        ) { entry ->
            val caseId = entry.arguments?.getInt(Route.BoardCase.ARG) ?: 0
            com.legumlex.client.feature.board.BoardCaseScreen(
                caseId    = caseId,
                targetOrder = entry.arguments?.getInt(Route.BoardCase.ARG_ORDER) ?: 0,
                onBack    = { navController.popBackStack() },
                onCredits = { navController.navigate(Route.BoardCredits.path) },
                onOpenOrder = { oid, title -> navController.navigate(Route.BoardOrder.build(caseId, oid, title)) },
                // The next case replaces this one, so Back returns to wherever the counsel came from.
                onNextCase = { id -> navController.navigate(Route.BoardCase.build(id)) { popUpTo(Route.BoardCase.path) { inclusive = true } } },
            )
        }
        composable(
            Route.BoardOrder.path,
            arguments = listOf(
                navArgument(Route.BoardOrder.ARG_CASE) { type = NavType.IntType },
                navArgument(Route.BoardOrder.ARG_ORDER) { type = NavType.IntType },
                navArgument(Route.BoardOrder.ARG_TITLE) { type = NavType.StringType; defaultValue = "" },
            ),
        ) { entry ->
            com.legumlex.client.feature.board.OrderViewerScreen(
                caseId = entry.arguments?.getInt(Route.BoardOrder.ARG_CASE) ?: 0,
                orderId = entry.arguments?.getInt(Route.BoardOrder.ARG_ORDER) ?: 0,
                title = entry.arguments?.getString(Route.BoardOrder.ARG_TITLE).orEmpty().ifBlank { "Order" },
                onBack = { navController.popBackStack() },
            )
        }
        composable(Route.BoardCredits.path, deepLinks = listOf(navDeepLink { uriPattern = "legumlex://counsel/credits" })) { com.legumlex.client.feature.board.BoardCreditsScreen(onPlan = { navController.navigate(Route.BoardPlan.path) }) }
        composable(Route.BoardPlan.path) { com.legumlex.client.feature.board.BoardPlanScreen(onCredits = { navController.popBackStack() }, onOpenCase = { id -> navController.navigate(Route.BoardCase.build(id)) }, onAddState = { navController.navigate(Route.Profile.path) }) }
        composable(
            Route.BoardSheet.path,
            arguments = listOf(
                navArgument(Route.BoardSheet.ARG_DATE) { type = NavType.StringType },
                navArgument(Route.BoardSheet.ARG_JUNIOR) { type = NavType.StringType },
                navArgument(Route.BoardSheet.ARG_LABEL) { type = NavType.StringType; defaultValue = "" },
            ),
        ) { entry ->
            com.legumlex.client.feature.board.BoardSheetScreen(
                date   = entry.arguments?.getString(Route.BoardSheet.ARG_DATE).orEmpty(),
                label  = entry.arguments?.getString(Route.BoardSheet.ARG_LABEL).orEmpty().ifBlank { "Cause List" },
                onBack = { navController.popBackStack() },
                onDaysAhead = { from -> navController.navigate(Route.BoardRange.build(from)) },
            )
        }
        composable(
            Route.BoardRange.path,
            arguments = listOf(navArgument(Route.BoardRange.ARG_FROM) { type = NavType.StringType; defaultValue = "" }),
        ) { entry ->
            com.legumlex.client.feature.board.BoardRangeScreen(
                from = entry.arguments?.getString(Route.BoardRange.ARG_FROM).orEmpty(),
                onOpenCase = { id -> navController.navigate(Route.BoardCase.build(id)) },
                onOpenDay = { d -> navController.navigate(Route.BoardSheet.build(d, Route.BoardSheet.OWN, "Cause List")) },
            )
        }
        composable(Route.Profile.path, deepLinks = listOf(navDeepLink { uriPattern = "legumlex://profile" })) {
            val profileContext = LocalContext.current
            com.legumlex.client.feature.profile.ProfileScreen(
                onAddCounsel = { navController.navigate(Route.AddCounsel.path) },
                onTeams = { navController.navigate(Route.Associate.build()) },
                onUpgrade = { navController.navigate(Route.Upgrade.path) },
                // The Counsel workspace is gone: a person who was in it moves to the Client Portal, with a note.
                onCounselRemoved = { msg ->
                    // On the counsel's side there is no crossing to the Client Area: "No workspace yet." (the client's side as before).
                    openScope.launch {
                        val session = com.legumlex.client.feature.workspace.WorkspaceSession
                        if (session.mode.value != com.legumlex.client.feature.workspace.Mode.Counsel) { session.say(msg); openSide(navController, TokenStore(profileContext.applicationContext), com.legumlex.client.feature.workspace.Mode.Portal) }
                        else {
                            session.loseCounsel(TokenStore(profileContext.applicationContext), msg)
                            com.legumlex.client.feature.board.BoardHub.hide()
                            navController.navigate(Route.NoWorkspace.path) { popUpTo(0) { inclusive = true } }
                        }
                    }
                },
            )
        }
        composable(Route.More.path) {
            val context = LocalContext.current
            val auth    = remember(context) {
                AuthRepository(ApiClient.get(context), TokenStore(context.applicationContext), context.cacheDir)
            }
            val scope   = rememberCoroutineScope()
            MoreScreen(
                onOpenVault    = { navController.navigate(Route.Vault.path) },
                onOpenInvoices = { navController.navigate(Route.Invoices.path) },
                onOpenConsultations = { navController.navigate(Route.Consultations.path) },
                onAskAdvocate  = { navController.navigate(Route.NewConsultation.build()) },
                onOpenNotices  = { navController.navigate(Route.Notices.path) },
                onOpenCalendar = { navController.navigate(Route.Calendar.path) },
                onOpenProfile  = { navController.navigate(Route.Profile.path) },
                onOpenLitigation = { navController.navigate(Route.Matters.path) },
                onOpenProjects = { navController.navigate(Route.Projects.path) },
                onOpenRegistry = { navController.navigate(Route.Registry.path) },
                onOpenNotifications = { navController.navigate(Route.Notifications.path) },
                onSignOut      = {
                    scope.launch {
                        auth.signOut()
                        navController.navigate(Route.Login.path) {
                            popUpTo(0) { inclusive = true }
                            launchSingleTop = true
                        }
                    }
                },
            )
        }

        // --- Nested destinations ---
        composable(
            route     = Route.CaseDetail.path,
            arguments = listOf(
                navArgument(Route.CaseDetail.ARG) { type = NavType.StringType },
                navArgument(Route.CaseDetail.ARG_HEARING) { type = NavType.StringType; nullable = true; defaultValue = null },
            ),
        ) { entry ->
            val caseId = entry.arguments?.getString(Route.CaseDetail.ARG).orEmpty()
            CaseDetailScreen(
                caseId             = caseId,
                focusHearingId     = entry.arguments?.getString(Route.CaseDetail.ARG_HEARING),
                onBack             = { navController.popBackStack() },
                onOpenConsultation = { id -> navController.navigate(Route.ConsultationDetail.build(id)) },
                onOpenOrderDocument = { order ->
                    navController.navigate(Route.CaseDocViewer.build("order", order.id, order.documentName))
                },
                onOpenDocument     = { file ->
                    navController.navigate(Route.CaseDocViewer.build("file", file.id, file.name))
                },
                onOpenNotice       = { id -> navController.navigate(Route.NoticeDetail.build(id)) },
            )
        }

        composable(
            route     = Route.HearingDetail.path,
            arguments = listOf(navArgument(Route.HearingDetail.ARG) { type = NavType.StringType }),
            // Deep-link target for hearing-reminder notifications (old ones too). The arg
            // name must match Route.HearingDetail.ARG so the nav library
            // populates the same SavedStateHandle key as in-app navigation.
            // A hearing has no screen (REQ-067 amendment): this reads its case
            // and replaces itself with that case, opened at the hearing.
            deepLinks = listOf(navDeepLink {
                uriPattern = "legumlex://hearing/{${Route.HearingDetail.ARG}}"
            }),
        ) { entry ->
            val hearingId = entry.arguments?.getString(Route.HearingDetail.ARG).orEmpty()
            HearingLinkScreen(hearingId, onBack = { if (!navController.popBackStack()) navController.navigate(Route.Home.path) }) { caseId, hid ->
                navController.navigate(Route.CaseDetail.build(caseId, hid)) {
                    popUpTo(Route.HearingDetail.path) { inclusive = true }
                    // A link handled twice on a cold start would otherwise leave the case on the stack twice.
                    launchSingleTop = true
                }
            }
        }

        composable(
            route     = Route.ConsultationDetail.path,
            arguments = listOf(navArgument(Route.ConsultationDetail.ARG) { type = NavType.StringType }),
            // Deep-link target for push notifications (consultation reply,
            // doc-request added). The URI scheme matches what the FCM
            // service builds in ClientFcmService.buildDeepLinkUri.
            deepLinks = listOf(navDeepLink {
                uriPattern = "legumlex://consultation/{${Route.ConsultationDetail.ARG}}"
            }),
        ) { entry ->
            val id = entry.arguments?.getString(Route.ConsultationDetail.ARG).orEmpty()
            ConsultationDetailScreen(
                consultationId = id,
                onBack         = { navController.popBackStack() },
                onNewConsultation = { navController.navigate(Route.NewConsultation.build()) },
                onOpenCase     = { caseId ->
                    navController.navigate(Route.CaseDetail.build(caseId)) {
                        popUpTo(Route.Matters.path)
                    }
                },
                onOpenThread   = { cid ->
                    navController.navigate(Route.ConsultationThread.build(cid))
                },
                onOpenConsultation = { otherId ->
                    // Linked / escalated / converted-to navigation. Replace
                    // the current detail in the stack instead of pushing on
                    // top, so back from the linked consultation returns the
                    // user to the list — not to a chain of stacked detail
                    // screens they have to back through one at a time.
                    navController.navigate(Route.ConsultationDetail.build(otherId)) {
                        popUpTo(Route.ConsultationDetail.path) { inclusive = true }
                    }
                },
                onOpenAhcDocument = { cid ->
                    navController.navigate(Route.AhcDocumentViewer.build(cid))
                },
                onOpenDocFile = { rid, name ->
                    navController.navigate(Route.DocFileViewer.build(rid, name))
                },
                onOpenVideoLobby = { cid ->
                    // Skip-to-lobby: replace the detail so Back returns to the list,
                    // not to a detail screen the client was bounced through.
                    navController.navigate(Route.VideoLobby.build(cid)) {
                        popUpTo(Route.ConsultationDetail.path) { inclusive = true }
                    }
                },
            )
        }

        composable(
            route     = Route.VideoLobby.path,
            arguments = listOf(navArgument(Route.VideoLobby.ARG) { type = NavType.StringType }),
        ) { entry ->
            val cid = entry.arguments?.getString(Route.VideoLobby.ARG).orEmpty()
            VideoLobbyScreen(
                consultationId = cid,
                onBack         = { navController.popBackStack() },
                onOpenConsultation = {
                    navController.navigate(Route.ConsultationDetail.build(cid)) {
                        popUpTo(Route.VideoLobby.path) { inclusive = true }
                    }
                },
                onOpenChamber  = { navController.navigate(Route.DigitalOffice.path) },
            )
        }

        composable(
            route     = Route.CaseDocViewer.path,
            arguments = listOf(
                navArgument(Route.CaseDocViewer.ARG_KIND) { type = NavType.StringType },
                navArgument(Route.CaseDocViewer.ARG_ID) { type = NavType.StringType },
                navArgument(Route.CaseDocViewer.ARG_NAME) { type = NavType.StringType; defaultValue = "" },
            ),
        ) { entry ->
            val kind = entry.arguments?.getString(Route.CaseDocViewer.ARG_KIND).orEmpty()
            val id   = entry.arguments?.getString(Route.CaseDocViewer.ARG_ID).orEmpty()
            val name = entry.arguments?.getString(Route.CaseDocViewer.ARG_NAME)
                ?.takeIf { it.isNotBlank() }  // Navigation has already decoded it
            CaseDocViewerScreen(kind = kind, id = id, fileName = name, onBack = { navController.popBackStack() })
        }

        composable(
            route     = Route.DocFileViewer.path,
            arguments = listOf(
                navArgument(Route.DocFileViewer.ARG) { type = NavType.StringType },
                navArgument(Route.DocFileViewer.ARG_NAME) {
                    type = NavType.StringType; defaultValue = ""
                },
            ),
        ) { entry ->
            val rid  = entry.arguments?.getString(Route.DocFileViewer.ARG).orEmpty()
            val name = entry.arguments?.getString(Route.DocFileViewer.ARG_NAME)
                ?.takeIf { it.isNotBlank() }  // Navigation has already decoded it
            DocFileViewerScreen(
                requestId = rid,
                fileName  = name,
                onBack    = { navController.popBackStack() },
            )
        }

        composable(
            route     = Route.AhcDocumentViewer.path,
            arguments = listOf(navArgument(Route.AhcDocumentViewer.ARG) { type = NavType.StringType }),
        ) { entry ->
            val cid = entry.arguments?.getString(Route.AhcDocumentViewer.ARG).orEmpty()
            val ctx = androidx.compose.ui.platform.LocalContext.current
            AhcDocumentViewerScreen(
                consultationId    = cid,
                onBack            = { navController.popBackStack() },
                // The cached document, handed to the phone: open it, save it, or share it.
                onDownloadToPhone = {
                    val f = java.io.File(ctx.cacheDir, "ahc/ahc_$cid.pdf")
                    if (f.exists()) {
                        val uri = androidx.core.content.FileProvider.getUriForFile(ctx, ctx.packageName + ".fileprovider", f)
                        val send = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                            type = "application/pdf"; putExtra(android.content.Intent.EXTRA_STREAM, uri)
                            addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        }
                        ctx.startActivity(android.content.Intent.createChooser(send, "Save or share the agreement"))
                    } else {
                        android.widget.Toast.makeText(ctx, "The agreement is still loading.", android.widget.Toast.LENGTH_SHORT).show()
                    }
                },
            )
        }

        composable(
            route     = Route.ConsultationThread.path,
            arguments = listOf(navArgument(Route.ConsultationThread.ARG) { type = NavType.StringType }),
        ) { entry ->
            val id = entry.arguments?.getString(Route.ConsultationThread.ARG).orEmpty()
            ConversationThreadScreen(
                consultationId = id,
                onBack         = { navController.popBackStack() },
                onNewQuestion  = { navController.navigate(Route.NewConsultation.build()) },
            )
        }

        composable(
            route     = Route.DoIntake.path,
            arguments = listOf(navArgument(Route.DoIntake.ARG) {
                type = NavType.StringType
                nullable = true
                defaultValue = null
            }),
        ) { entry ->
            val advocateStaffId = entry.arguments?.getString(Route.DoIntake.ARG)?.toIntOrNull()
            DoIntakeScreen(
                advocateStaffId = advocateStaffId,
                onBack          = { navController.popBackStack() },
                onSubmitted     = { consultationId ->
                    navController.popBackStack()
                    navController.navigate(Route.ConsultationDetail.build(consultationId))
                },
            )
        }

        composable(
            route     = Route.DoLanding.path,
            arguments = listOf(navArgument(Route.DoLanding.ARG) {
                type = NavType.StringType
                nullable = true
                defaultValue = null
            }),
        ) { entry ->
            val advocateStaffId = entry.arguments?.getString(Route.DoLanding.ARG)?.toIntOrNull()
            DoLandingScreen(
                advocateStaffId = advocateStaffId,
                onBack          = { navController.popBackStack() },
                onWalkIn        = { id -> navController.navigate(Route.DoIntake.build(id)) },
            )
        }

        composable(Route.Calendar.path) {
            CalendarScreen(
                onBack        = { navController.popBackStack() },
                onOpenHearing = { h ->
                    // Without its case on the row, the hearing link reads it first.
                    navController.navigate(if (h.caseId.isNotBlank()) Route.CaseDetail.build(h.caseId, h.id) else Route.HearingDetail.build(h.id))
                },
            )
        }

        composable(Route.Vault.path) {
            VaultScreen(onBack = { navController.popBackStack() })
        }

        // --- Projects & Tasks ---
        composable(Route.Projects.path) {
            com.legumlex.client.feature.workspace.WorkspaceGate("projects", { navController.navigate(Route.Home.path) { popUpTo(0) { inclusive = true } } }) {
                ProjectsScreen(
                    onOpenProject = { id -> navController.navigate(Route.ProjectDetail.build(id)) },
                )
            }
        }
        composable(
            route     = Route.ProjectDetail.path,
            arguments = listOf(navArgument(Route.ProjectDetail.ARG) { type = NavType.StringType }),
            // Deep-link target for project-stage pushes (ClientFcmService).
            deepLinks = listOf(navDeepLink {
                uriPattern = "legumlex://project/{${Route.ProjectDetail.ARG}}"
            }),
        ) { entry ->
            val id = entry.arguments?.getString(Route.ProjectDetail.ARG).orEmpty()
            com.legumlex.client.feature.workspace.WorkspaceGate("projects", { navController.navigate(Route.Home.path) { popUpTo(0) { inclusive = true } } }) {
                ProjectDetailScreen(
                    projectId  = id,
                    onBack     = { navController.popBackStack() },
                    onOpenTask = { taskId, canComment -> navController.navigate(Route.TaskDetail.build(taskId, canComment)) },
                    onOpenMilestones = { pid -> navController.navigate(Route.ProjectMilestones.build(pid)) },
                    onOpenFiles = { pid -> navController.navigate(Route.ProjectFiles.build(pid)) },
                    onOpenDiscussions = { pid -> navController.navigate(Route.ProjectDiscussions.build(pid)) },
                    onOpenActivity = { pid -> navController.navigate(Route.ProjectActivity.build(pid)) },
                    onOpenThread = { did -> navController.navigate(Route.ProjectDiscussionThread.build(id, did)) },
                )
            }
        }
        composable(
            route     = Route.ProjectMilestones.path,
            arguments = listOf(navArgument(Route.ProjectMilestones.ARG) { type = NavType.StringType }),
        ) { entry ->
            val id = entry.arguments?.getString(Route.ProjectMilestones.ARG).orEmpty()
            ProjectMilestonesScreen(projectId = id, onBack = { navController.popBackStack() })
        }
        composable(
            route     = Route.ProjectFiles.path,
            arguments = listOf(navArgument(Route.ProjectFiles.ARG) { type = NavType.StringType }),
        ) { entry ->
            val id = entry.arguments?.getString(Route.ProjectFiles.ARG).orEmpty()
            ProjectFilesScreen(projectId = id, onBack = { navController.popBackStack() })
        }
        composable(
            route     = Route.ProjectDiscussions.path,
            arguments = listOf(navArgument(Route.ProjectDiscussions.ARG) { type = NavType.StringType }),
        ) { entry ->
            val id = entry.arguments?.getString(Route.ProjectDiscussions.ARG).orEmpty()
            ProjectDiscussionsScreen(
                projectId = id,
                onBack = { navController.popBackStack() },
                onOpenThread = { did -> navController.navigate(Route.ProjectDiscussionThread.build(id, did)) },
            )
        }
        composable(
            route     = Route.ProjectDiscussionThread.path,
            arguments = listOf(
                navArgument(Route.ProjectDiscussionThread.ARG) { type = NavType.StringType },
                navArgument(Route.ProjectDiscussionThread.ARG_DISC) { type = NavType.StringType },
            ),
        ) { entry ->
            val pid = entry.arguments?.getString(Route.ProjectDiscussionThread.ARG).orEmpty()
            val did = entry.arguments?.getString(Route.ProjectDiscussionThread.ARG_DISC).orEmpty()
            ProjectDiscussionsScreen(projectId = pid, discussionId = did, onBack = { navController.popBackStack() })
        }
        composable(
            route     = Route.ProjectActivity.path,
            arguments = listOf(navArgument(Route.ProjectActivity.ARG) { type = NavType.StringType }),
        ) { entry ->
            val id = entry.arguments?.getString(Route.ProjectActivity.ARG).orEmpty()
            ProjectActivityScreen(projectId = id, onBack = { navController.popBackStack() })
        }
        composable(
            route     = Route.TaskDetail.path,
            arguments = listOf(
                navArgument(Route.TaskDetail.ARG) { type = NavType.StringType },
                navArgument(Route.TaskDetail.ARG_CAN_COMMENT) { type = NavType.BoolType; defaultValue = true },
            ),
        ) { entry ->
            val id = entry.arguments?.getString(Route.TaskDetail.ARG).orEmpty()
            val canComment = entry.arguments?.getBoolean(Route.TaskDetail.ARG_CAN_COMMENT) ?: true
            TaskDetailScreen(
                taskId = id,
                canComment = canComment,
                onBack = { navController.popBackStack() },
            )
        }

        composable(Route.Invoices.path) {
            InvoicesScreen(
                onBack         = { navController.popBackStack() },
                onOpenInvoice  = { id -> navController.navigate(Route.InvoiceDetail.build(id)) },
            )
        }

        composable(Route.AhcFunnel.path) {
            AhcFunnelScreen(
                onExit         = { navController.popBackStack() },
                onResultReady  = { consultationId ->
                    if (consultationId != null) {
                        navController.navigate(Route.ConsultationDetail.build(consultationId)) {
                            popUpTo(Route.Home.path)
                        }
                    } else {
                        navController.popBackStack()
                    }
                },
            )
        }

        composable(Route.OnboardingAhc.path) {
            OnboardingAhcHandoffScreen(
                userFirstName  = null,
                userEmail      = null,
                onStartHealthCheck = {
                    navController.navigate(Route.AhcFunnel.path) {
                        popUpTo(Route.OnboardingAhc.path) { inclusive = true }
                    }
                },
                onSkipToHome = {
                    navController.navigate(Route.Home.path) {
                        popUpTo(0) { inclusive = true }
                    }
                },
            )
        }

        composable(
            route     = Route.InvoiceDetail.path,
            arguments = listOf(navArgument(Route.InvoiceDetail.ARG) { type = NavType.StringType }),
            deepLinks = listOf(navDeepLink {
                uriPattern = "legumlex://invoice/{${Route.InvoiceDetail.ARG}}"
            }),
        ) { entry ->
            val id = entry.arguments?.getString(Route.InvoiceDetail.ARG).orEmpty()
            InvoiceDetailScreen(
                invoiceId = id,
                onBack    = { navController.popBackStack() },
            )
        }
    }
}

/**
 * Go to a bottom-bar tab as the bar itself does, so its state is kept. Home is
 * the root of the signed-in graph (Splash is popped on the way in), so tabs pop
 * back to it; popping to the start destination would be a silent no-op.
 */
internal fun NavHostController.navigateTab(path: String) {
    // Home is the root every tab pops back to (a lead's Home, for a lead's
    // tabs). Going home clears the stack to it outright: saving and restoring
    // Home's own state brought back whatever was open above it (a
    // consultation opened from the Action Queue stayed).
    val home = if (path == Route.LeadHome.path || path.startsWith(Route.LeadHome.path + "/")) Route.LeadHome.path else Route.Home.path
    if (path == home) {
        if (!popBackStack(home, inclusive = false)) navigate(home) { launchSingleTop = true }
        return
    }
    // A tab always opens at its own root. Restoring a tab's saved stack sent a
    // tap back to the very screen already open (More → a hearing → More did
    // nothing), so the tab looked dead.
    navigate(path) {
        popUpTo(home)
        launchSingleTop = true
    }
}
