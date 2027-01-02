package com.legumlex.client.ui.navigation

import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.outlined.Group
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Forum
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.Handshake
import androidx.compose.material.icons.filled.Handshake
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.outlined.ArrowUpward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material.icons.outlined.CurrencyRupee
import androidx.compose.material.icons.outlined.ListAlt
import androidx.compose.material.icons.outlined.PersonOutline
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.CurrencyRupee
import androidx.compose.material.icons.rounded.ListAlt
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.material.icons.outlined.MoreHoriz
import androidx.compose.material.icons.outlined.MarkEmailUnread
import androidx.compose.material.icons.rounded.MarkEmailUnread
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.ui.graphics.vector.ImageVector
import com.legumlex.client.R

sealed class Route(val path: String) {
    // Auth flow (no bottom nav)
    data object Splash   : Route("splash")
    /** REQ-158: the entry window (landing, Sign In, the doors to Sign Up). */
    data object Login    : Route("login")
    data object Register : Route("register")
    /** REQ-177: a junior's or clerk's app (its own pages, head and bar); [link] is a join link's key. */
    data object Associate : Route("associate?link={link}") {
        const val ARG_LINK = "link"
        fun build(link: String? = null) = if (link == null) "associate" else "associate?link=" + android.net.Uri.encode(link)
    }
    /** REQ-184: signed in at the Counsel door with no workspace. */
    data object NoWorkspace : Route("counsel/none")
    /** Debug builds only, from Sign In's Debug chip: the desk's sample conversation. */
    data object DeskSample : Route("debug/desk-sample")
    /** Add Counsel Workspace from Profile (REQ-010, 10b). */
    data object AddCounsel      : Route("counsel/add")

    // Main shell (bottom nav)
    data object Home          : Route("home")
    data object Matters       : Route("matters")
    data object Consultations : Route("consultations")
    data object More          : Route("more")
    data object Registry      : Route("registry")
    data object DigitalOffice : Route("office")

    // Account
    data object Profile       : Route("profile")

    // The advocate's Daily Board (REQ-008): reached from Home and More, only
    // for an account the server gives the board.
    data object BoardCase     : Route("board/cases/{caseId}?order={order}") {
        const val ARG = "caseId"
        /** REQ-178: the order to show and mark; 0 for none. */
        const val ARG_ORDER = "order"
        fun build(id: Int, order: Int = 0) = "board/cases/$id" + (if (order > 0) "?order=$order" else "")
    }
    data object BoardCredits  : Route("board/credits")
    /** REQ-118: the Counsel plan, reached from Credits (See Plans). */
    data object BoardPlan     : Route("board/plan")
    /** REQ-038 038.3: a kept order (orderId), or the case's combined PDF (orderId 0), in the viewer. */
    data object BoardOrder : Route("counsel/order/{caseId}/{orderId}?title={title}") {
        const val ARG_CASE = "caseId"
        const val ARG_ORDER = "orderId"
        const val ARG_TITLE = "title"
        fun build(caseId: Int, orderId: Int, title: String) = "counsel/order/$caseId/$orderId?title=" + android.net.Uri.encode(title)
    }
    /** REQ-038 038.1: the counsel's alerts (the header bell). */
    data object BoardAlerts   : Route("counsel/alerts")
    /** The Counsel workspace's Upgrade (Coming Soon): an invitation to associate with the firm. */
    /** The Counsel workspace's Calendar (it was Today), and the diary's list of cases (the Home's Diary tile). */
    data object CounselCalendar : Route("counsel/calendar")
    data object BoardCases : Route("counsel/cases")
    data object Upgrade : Route("counsel/upgrade")
    /** REQ-177: the counsel's Team, one person of it, and a CV. */
    data object Team : Route("counsel/team")
    data object TeamPerson : Route("counsel/team-person/{kind}/{member}") { fun build(kind: String, member: Int) = "counsel/team-person/$kind/$member" }
    /** REQ-184: a CV, in the order viewer. [name] comes encoded. */
    data object TeamCv : Route("counsel/team-cv/{person}?name={name}") { fun build(person: Int, name: String) = "counsel/team-cv/$person?name=$name" }
    /** REQ-184: a new application as a resume, with a head of its own. */
    data object TeamApplication : Route("counsel/team-application/{member}") { fun build(member: Int) = "counsel/team-application/$member" }
    /** REQ-038 038.4: the cause list for 7 or 14 days from a date (the web's Days Ahead). */
    data object BoardRange : Route("counsel/range?from={from}") {
        const val ARG_FROM = "from"
        fun build(from: String) = "counsel/range?from=$from"
    }
    data object BoardSheet    : Route("board/sheet/{date}/{junior}?label={label}") {
        const val ARG_DATE = "date"
        const val ARG_JUNIOR = "junior"
        const val ARG_LABEL = "label"
        /** "own" as the junior is the counsel's own-format cause list. */
        const val OWN = "own"
        fun build(date: String, junior: String, label: String) = "board/sheet/$date/$junior?label=" + android.net.Uri.encode(label)
    }

    // A lead's app (owner, 2026-10-20): signed in with Google, no open client account.
    data object LeadHome      : Route("lead")
    data object LeadEnquiries : Route("lead/enquiries")
    data object LeadMore      : Route("lead/more")
    data object LeadAhc       : Route("lead/agreement-check")
    data object LeadThread    : Route("lead/enquiry/{hash}") {
        const val ARG = "hash"
        fun build(hash: String) = "lead/enquiry/$hash"
    }

    // Nested destinations.
    /** A case; with [ARG_HEARING], opened on its Hearings tab at that hearing, expanded (REQ-067 amendment). */
    data object CaseDetail : Route("matters/{caseId}?hearing={hearing}") {
        const val ARG = "caseId"
        const val ARG_HEARING = "hearing"
        fun build(caseId: String, hearingId: String? = null) =
            "matters/$caseId" + (hearingId?.takeIf { it.isNotBlank() }?.let { "?hearing=$it" } ?: "")
    }
    /** A link to a hearing (push, legumlex://hearing/{id}): read for its case, then that case at the hearing. No screen of its own. */
    data object HearingDetail : Route("hearings/d/{hearingId}") {
        const val ARG = "hearingId"
        fun build(hearingId: String) = "hearings/d/$hearingId"
    }
    data object ConsultationDetail : Route("consultations/d/{consultationId}") {
        const val ARG = "consultationId"
        fun build(id: String) = "consultations/d/$id"
    }
    data object NewConsultation : Route("consultations/new?preset={preset}") {
        const val ARG = "preset"
        // Preset apiValue from ConsultationKind (e.g. "legal_notice"); null = no preset.
        fun build(preset: String? = null) = if (preset.isNullOrBlank()) "consultations/new" else "consultations/new?preset=$preset"
    }
    data object ConsultationThread : Route("consultations/d/{consultationId}/thread") {
        const val ARG = "consultationId"
        fun build(id: String) = "consultations/d/$id/thread"
    }
    data object Calendar       : Route("calendar")
    data object Vault          : Route("vault")
    data object Invoices       : Route("invoices")
    data object Notifications  : Route("notifications")
    data object Notices        : Route("notices")
    data object NoticeDetail   : Route("notices/d/{noticeId}") {
        const val ARG = "noticeId"
        fun build(id: String) = "notices/d/$id"
    }
    data object NoticeDocViewer : Route("notices/{noticeId}/doc/{fileId}?name={name}") {
        const val ARG_NOTICE = "noticeId"
        const val ARG_FILE = "fileId"
        const val ARG_NAME = "name"
        fun build(noticeId: String, fileId: String, name: String?): String {
            val n = android.net.Uri.encode(name.orEmpty())
            return "notices/$noticeId/doc/$fileId?name=$n"
        }
    }
    data object AhcFunnel      : Route("healthchecks/funnel")
    data object OnboardingAhc  : Route("onboarding/ahc")
    data object InvoiceDetail  : Route("invoices/d/{invoiceId}") {
        const val ARG = "invoiceId"
        fun build(id: String) = "invoices/d/$id"
    }
    data object Projects       : Route("projects")
    data object RegistryAgreement : Route("registry/{agreementId}") {
        const val ARG = "agreementId"
        fun build(id: String) = "registry/$id"
    }
    data object ProjectDetail  : Route("projects/{projectId}") {
        const val ARG = "projectId"
        fun build(id: String) = "projects/$id"
    }
    data object ProjectMilestones : Route("projects/{projectId}/milestones") {
        const val ARG = "projectId"
        fun build(id: String) = "projects/$id/milestones"
    }
    data object ProjectFiles : Route("projects/{projectId}/files") {
        const val ARG = "projectId"
        fun build(id: String) = "projects/$id/files"
    }
    data object ProjectDiscussions : Route("projects/{projectId}/discussions") {
        const val ARG = "projectId"
        fun build(id: String) = "projects/$id/discussions"
    }
    data object ProjectDiscussionThread : Route("projects/{projectId}/discussions/{discussionId}") {
        const val ARG = "projectId"
        const val ARG_DISC = "discussionId"
        fun build(projectId: String, discussionId: String) = "projects/$projectId/discussions/$discussionId"
    }
    data object ProjectActivity : Route("projects/{projectId}/activity") {
        const val ARG = "projectId"
        fun build(id: String) = "projects/$id/activity"
    }
    data object TaskDetail     : Route("tasks/{taskId}?canComment={canComment}") {
        const val ARG = "taskId"
        const val ARG_CAN_COMMENT = "canComment"
        fun build(id: String, canComment: Boolean = true) = "tasks/$id?canComment=$canComment"
    }

    /**
     * Inline PDF viewer for the AHC source agreement document. Reached from
     * the DetailAHC top-bar "view document" action. Renders pages via the
     * built-in PdfRenderer — no PDF dependency added.
     */
    data object AhcDocumentViewer : Route("consultations/{consultationId}/ahc-document") {
        const val ARG = "consultationId"
        fun build(consultationId: String) = "consultations/$consultationId/ahc-document"
    }

    /**
     * Inline viewer for a document a client uploaded against a doc-request row.
     * Streams the file from the doc-request file endpoint and renders it in-app
     * (PDF via PdfRenderer, images decoded directly) — no external app handoff.
     */
    data object DocFileViewer : Route("consultations/doc-file/{rid}?name={name}") {
        const val ARG = "rid"
        const val ARG_NAME = "name"
        fun build(rid: String, name: String? = null): String =
            "consultations/doc-file/$rid?name=" +
                android.net.Uri.encode(name ?: "")
    }

    /**
     * Inline viewer for a case document. kind = "order" (id = order id, streams
     * the order copy) or "file" (id = file id, streams a shared case file).
     */
    data object CaseDocViewer : Route("matters/doc/{kind}/{id}?name={name}") {
        const val ARG_KIND = "kind"
        const val ARG_ID = "id"
        const val ARG_NAME = "name"
        fun build(kind: String, id: String, name: String? = null): String =
            "matters/doc/$kind/$id?name=" +
                android.net.Uri.encode(name ?: "")
    }

    /**
     * Immersive pre-call lobby for a Digital Office video session. A focused
     * full-screen takeover (dark ink surface, no app chrome) that holds the
     * client between "paid & approved" and the Google Meet handoff. Reached
     * from the digital_office consultation detail.
     */
    data object VideoLobby : Route("consultations/{consultationId}/video-lobby") {
        const val ARG = "consultationId"
        fun build(consultationId: String) = "consultations/$consultationId/video-lobby"
    }

    /**
     * Digital Office walk-in intake — single screen that handles
     * start-session + submit-intake atomically. Optional advocateStaffId
     * pre-selects a specific advocate from the chamber roster; null falls
     * back to "first available counsel" (same semantics as the Hero card).
     */
    data object DoIntake : Route("digital_office/intake?advocate={advocateStaffId}") {
        const val ARG = "advocateStaffId"
        fun build(advocateStaffId: Int? = null): String =
            advocateStaffId?.let { "digital_office/intake?advocate=$it" }
                ?: "digital_office/intake?advocate="
    }

    /**
     * Digital Office landing — the calm "advocate profile" page reached
     * from the home chamber card portrait/header tap. CTA hands off to
     * DoIntake with the same advocateStaffId pre-selected.
     */
    data object DoLanding : Route("digital_office/landing?advocate={advocateStaffId}") {
        const val ARG = "advocateStaffId"
        fun build(advocateStaffId: Int? = null): String =
            advocateStaffId?.let { "digital_office/landing?advocate=$it" }
                ?: "digital_office/landing?advocate="
    }
}

// ── App-wide chrome (header + footer) visibility ─────────────────────────────
//
// Chrome is owned by the top-level Scaffold in MainActivity; these rules decide,
// per current route, whether to show the centered-logo header, a back arrow, and
// the bottom-nav footer. Routes with optional query args ("a/b?x={x}") are
// matched on their base path, so the placeholder query never breaks a lookup.
//
// Three tiers:
//   • immersive — full-screen viewers/takeovers with their own toolbars: NO app
//                 header (avoids a double bar) and NO footer.
//   • wizard    — focused multi-step forms: they sit inside the app shell and
//                 SHOW the app header, but the footer stays hidden so a stray
//                 bottom-nav tap can't abandon an in-progress form.
//   • everything else (tabs, lists, detail screens, landing pages) — header
//                 AND footer, the standard app shell.

/** Auth-flow routes — never show the nav footer. */
private val authBases = setOf(
    Route.Splash.path, Route.Login.path, Route.Register.path, Route.NoWorkspace.path,
)

/**
 * Immersive full-screen takeovers — PDF/image document viewers, the video-call
 * lobby, and the onboarding handoff. They carry their own functional toolbars
 * (page count, download, step back), so BOTH the app header and the footer are
 * hidden here.
 */
private val immersiveBases = setOf(
    Route.AhcDocumentViewer.path,                      // consultations/{id}/ahc-document
    Route.DocFileViewer.path.substringBefore("?"),     // consultations/doc-file/{rid}
    Route.NoticeDocViewer.path.substringBefore("?"),   // inline doc viewer (own dark chrome)
    Route.CaseDocViewer.path.substringBefore("?"),     // matters/doc/{kind}/{id} (own toolbar)
    Route.BoardSheet.path.substringBefore("?"),         // board/sheet/{date}/{junior} (own dark toolbar, Share)
    Route.BoardOrder.path.substringBefore("?"),         // counsel/order/{caseId}/{orderId} (own dark toolbar)
    Route.TeamCv.path.substringBefore("?"),             // counsel/team-cv/{person} (the same viewer)
    Route.VideoLobby.path,                              // consultations/{id}/video-lobby
    Route.OnboardingAhc.path,                          // onboarding handoff
    // Branded full-bleed advocate profile: dark slate hero with its own
    // back/share controls and a Walk-in CTA bar — the light app header would
    // clash with the hero, so it keeps its own chrome.
    Route.DoLanding.path.substringBefore("?"),          // digital_office/landing
    // Consult: the Legum Lex desk keeps its own dark head, as the site's drawer does.
    Route.NewConsultation.path.substringBefore("?"),   // consultations/new
)

/**
 * Focused multi-step forms. They now live inside the app shell and SHOW the
 * app-wide header for brand consistency, but the footer stays hidden so a nav
 * tap can't derail a half-finished form.
 */
private val wizardBases = setOf(
    Route.AhcFunnel.path,                               // healthchecks/funnel
    Route.Vault.path,                                   // multi-step document wizard
    Route.DoIntake.path.substringBefore("?"),          // digital_office/intake
    Route.LeadAhc.path,                                 // a lead's Agreement Check
    Route.AddCounsel.path,                              // Add Counsel Workspace (REQ-010)
)

/**
 * Wizards drawn in the app's WizardFrame (owner, 2026-10-24): the frame has its
 * own close button, title and named steps, so the app header steps aside.
 */
private val framedWizardBases = setOf(
    Route.AhcFunnel.path,
    Route.DoIntake.path.substringBefore("?"),
    Route.LeadAhc.path,
    Route.AddCounsel.path,
)

/** Immersive takeovers + splash/sign-in/notifications get NO centered-logo header. */
private val headerHiddenBases = setOf(
    Route.Splash.path,
    Route.Login.path,           // nothing to notify of before sign-in
    Route.Register.path,
    Route.Notifications.path,   // draws its own header (back · title · mark all read)
    Route.NoWorkspace.path,     // REQ-184: nothing of any side above it
    Route.TeamApplication.path, // REQ-184: its own head
) + immersiveBases + framedWizardBases + "associate"

/** Auth + immersive + wizards hide the footer. Everything else — tabs, lists,
 *  detail screens, the Notices hub/detail, the Digital Office landing — shows it. */
private val footerHiddenBases = authBases + immersiveBases + wizardBases + "associate" + Route.TeamPerson.path + Route.TeamApplication.path

private fun routeBase(route: String?): String? = route?.substringBefore("?")

/** Centered-logo header shows everywhere except the immersive splash and sign-in. */
fun showAppHeader(route: String?): Boolean {
    val b = routeBase(route) ?: return false
    return b !in headerHiddenBases
}

/**
 * Header-hidden screens that keep clear of the status bar themselves (their own
 * Scaffold or bar takes the inset); the shell must not add it again (REQ-065).
 */
private val selfInsetBases = setOf(
    Route.AhcDocumentViewer.path,
    Route.DocFileViewer.path.substringBefore("?"),
    Route.NoticeDocViewer.path.substringBefore("?"),
    Route.CaseDocViewer.path.substringBefore("?"),
    Route.VideoLobby.path,
    Route.DoLanding.path.substringBefore("?"),
)

/** Where the header is hidden, the shell keeps the page clear of the status bar, except on screens that do it themselves. */
fun shellPadsStatusBar(route: String?): Boolean = !showAppHeader(route) && routeBase(route) !in selfInsetBases && route != Route.NoWorkspace.path && routeBase(route) != "associate" && routeBase(route) != Route.TeamApplication.path

/** The self-insetting screens draw their own dark head under the status bar, so its icons are light (REQ-065). */
fun drawsOwnDarkStatusBar(route: String?): Boolean = !showAppHeader(route) && routeBase(route) in selfInsetBases

/** Back arrow shows on any non-tab screen that has somewhere to return to. */
fun showHeaderBack(route: String?, canPop: Boolean): Boolean {
    val b = routeBase(route) ?: return false
    return canPop && (bottomTabs + leadTabs + counselTabs + teamTab).none { it.route.path == b }
}

/** Footer nav shows on tabs + content screens, never on auth/funnels/modals. */
fun showAppFooter(route: String?): Boolean {
    val b = routeBase(route) ?: return false
    return b !in footerHiddenBases
}

data class BottomTab(
    val route: Route,
    val labelRes: Int,
    val iconInactive: ImageVector,
    val iconActive: ImageVector,
)

// Four tabs. The workspaces (Litigation, Projects, Registry) are entered from
// Home's tiles and from More, not repeated here; the Digital Office has a tab
// of its own because it is the firm's own room, not a list.
val bottomTabs = listOf(
    BottomTab(Route.Home,          R.string.nav_home,          Icons.Outlined.GridView,  Icons.Rounded.GridView),
    BottomTab(Route.Consultations, R.string.nav_consultations, Icons.Outlined.Forum,     Icons.Rounded.Forum),
    // Notices took Calendar's place (owner, 2026-10-20); the calendar is
    // reached from Home's Next Event and from More.
    BottomTab(Route.Notices,       R.string.nav_notices,       Icons.Outlined.MarkEmailUnread, Icons.Rounded.MarkEmailUnread),
    BottomTab(Route.More,          R.string.nav_more,          Icons.Outlined.MoreHoriz, Icons.Rounded.MoreHoriz),
)

// The Counsel workspace's bar (REQ-008): Today (with the cases), the gold Cause List in
// the centre (a button, not a tab), Credits and Upgrade.
val counselTabs = listOf(
    BottomTab(Route.Home,           R.string.nav_home,     Icons.Outlined.Home, Icons.Filled.Home),
    BottomTab(Route.CounselCalendar, R.string.nav_calendar, Icons.Outlined.CalendarToday, Icons.Filled.CalendarToday),
    BottomTab(Route.BoardCredits,   R.string.nav_credits, Icons.Outlined.AccountBalanceWallet, Icons.Filled.AccountBalanceWallet),
    BottomTab(Route.Upgrade,        R.string.nav_upgrade, Icons.Outlined.Handshake, Icons.Filled.Handshake),
)

/** REQ-177: while the team is on, Team stands where Upgrade did. */
val teamTab = BottomTab(Route.Team, R.string.nav_team, Icons.Outlined.Group, Icons.Filled.Group)

// A lead's bar: Home, their enquiries, Consult in the centre, More.
val leadTabs = listOf(
    BottomTab(Route.LeadHome,      R.string.nav_home,      Icons.Outlined.GridView,  Icons.Rounded.GridView),
    BottomTab(Route.LeadEnquiries, R.string.nav_enquiries, Icons.Outlined.Forum,     Icons.Rounded.Forum),
    BottomTab(Route.LeadMore,      R.string.nav_more,      Icons.Outlined.MoreHoriz, Icons.Rounded.MoreHoriz),
)

/** The Counsel screens that scroll behind the raised Print button's zone (each keeps bottom room of its own). */
fun counselRunsBehindBar(route: String?): Boolean {
    val b = routeBase(route) ?: return false
    return listOf(Route.Home, Route.CounselCalendar, Route.BoardCredits, Route.BoardPlan, Route.Upgrade, Route.Team, Route.BoardCases, Route.BoardCase, Route.BoardRange, Route.BoardAlerts)
        .any { it.path.substringBefore("?") == b }
}
