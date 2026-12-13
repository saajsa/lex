package com.legumlex.client.feature.home

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

// ── New home types ────────────────────────────────────────────────────────────

enum class ActionSeverity { Critical, Warning, Info }

enum class ActionKind {
    InvoiceUnpaid, InvoiceOverdue,
    ContractUnsigned,
    // Accepted or declined on the estimate's or proposal's own web page.
    EstimateAwaitingDecision, ProposalAwaitingDecision,
    DocRequestPending,
    ConsultationAwaitingReply,
    InboundNoticeResponseDue,
    AppointmentPaymentRequired,
    TaskAwaitingFeedback,
    ProjectMilestoneApproaching,
    // Agreement Health Checkup states — surface alongside everything else.
    AhcDraftInProgress, AhcReviewPending, AhcReportReady,
    // A date an agreement on the Register sets (renewal notice, payment, expiry).
    RegisterObligationDue,
    Unknown,
}

enum class DeepLinkType { Invoice, Contract, Estimate, Proposal, Consultation, Case, Notice, Task, Project, AhcFunnel, Agreement, Unknown }

data class ActionItemDeepLink(val type: DeepLinkType, val id: String)

data class ActionItem(
    val kind: ActionKind,
    val id: String,
    val title: String,
    val subtitle: String,
    val severity: ActionSeverity,
    val dueAt: LocalDate?,
    val deepLink: ActionItemDeepLink,
    /** The item's public web page (a hash link), where signing and accepting happen. */
    val webUrl: String? = null,
)

data class ActionItemsBundle(
    val items: List<ActionItem>,
    val critical: Int,
    val warning: Int,
    val info: Int,
) {
    val total get() = items.size
}

/**
 * Stable identity for an action-queue row, used to dismiss it (swipe-away) and
 * keep it hidden across refreshes within the session. Composite of kind + link
 * so an invoice id and a task id that happen to collide stay distinct.
 */
fun ActionItem.dismissKey(): String = "$kind:${deepLink.type}:$id"

/** Recompute a bundle from a filtered item list (counts follow severities). */
fun List<ActionItem>.toBundle(): ActionItemsBundle = ActionItemsBundle(
    items    = this,
    critical = count { it.severity == ActionSeverity.Critical },
    warning  = count { it.severity == ActionSeverity.Warning },
    info     = count { it.severity == ActionSeverity.Info },
)

sealed interface NextEvent {
    val date: LocalDate
    val time: LocalTime?

    data class Hearing(
        val hearingId: Int,
        val caseId: Int,
        val caseTitle: String,
        val caseNumber: String?,
        override val date: LocalDate,
        override val time: LocalTime?,
        val purpose: String?,
        val courtName: String?,
    ) : NextEvent

    data class Appointment(
        val appointmentId: Int,
        val consultationId: Int?,
        val consultationTag: String?,
        val serviceName: String?,
        override val date: LocalDate,
        override val time: LocalTime?,
        val endTime: LocalTime?,
        val durationMinutes: Int?,
        val meetLink: String?,
        val status: String?,
        val isLive: Boolean,
        val isJoinable: Boolean,
    ) : NextEvent
}

/**
 * The chip for an event today (REQ-072 D3): "In N Min" in its last hour, "Now" only inside
 * its window, "Earlier Today" once the window has passed, "Today" otherwise. The window is
 * the appointment's own end (or duration, else an hour); a hearing has none from the court,
 * so two hours from its listed time. An event with no time never says "Now".
 */
fun todayChipLabel(event: NextEvent, now: LocalDateTime): String {
    val start = event.time ?: return "Today"
    val startDt = event.date.atTime(start)
    val endDt = when (event) {
        is NextEvent.Appointment -> event.endTime?.let { event.date.atTime(it) }?.takeIf { it.isAfter(startDt) }
            ?: startDt.plusMinutes((event.durationMinutes?.takeIf { it > 0 } ?: 60).toLong())
        is NextEvent.Hearing -> startDt.plusHours(2)
    }
    val mins = java.time.Duration.between(now, startDt).toMinutes()
    return when {
        now.isBefore(startDt) -> if (mins in 0..59) "In ${maxOf(mins, 1)} Min" else "Today"
        now.isBefore(endDt)   -> "Now"
        else                  -> "Earlier Today"
    }
}

data class ChamberAdvocate(
    val staffId: Int,
    val name: String,
    val firstName: String,
    val lastName: String,
    val barCouncilId: String?,
    val designation: String?,
    val avatarUrl: String?,
    val lastSeen: LocalDateTime?,
    val isBusy: Boolean,
    val sessionStartedAt: LocalDateTime?,
    /**
     * Active waitroom rows for this advocate (waiting + prompted). Drives
     * the "1 waiting · ~14 min" pill on the home roster card so clients can
     * decide whether to walk in or queue before opening the intake screen.
     */
    val queueCount: Int,
    /**
     * Indicative minutes until the next free slot. Includes the remaining
     * time on the current session plus one full session per person ahead.
     * Zero when the advocate is free and the queue is empty.
     */
    val etaMinutes: Int,
    /** The full-size photo, for the Digital Office's call panel. */
    val avatarLarge: String? = null,
)

data class ChamberState(
    val isOpen: Boolean,
    val onlineCount: Int,
    val sessionFee: Double,
    val currency: String,
    val hours: String,
    val location: String,
    val sessionCapMinutes: Int,
    val advocates: List<ChamberAdvocate>,
    // The office as Mylex's office page has it (dashboard/chamber).
    val officeName: String = "",
    val hasAccess: Boolean = true,
    val onboardingFee: Double = 0.0,
    val clientSessionFee: Double = 0.0,
    val durationMinutes: Int = 30,
    val activeSession: ActiveDoSession? = null,
    /** Everyone at their desk; `advocates` is Home's first three. */
    val roster: List<ChamberAdvocate> = advocates,
    /** The chamber's hours, as the Legum Lex page's sitting clock reads them. */
    val sitting: Sitting = Sitting(),
    /** From the chamber's register: figures only, null until there are enough. */
    val register: ChamberRegister = ChamberRegister(),
)

/** Sitting days (ISO, Monday 1) and hours in minutes after midnight, in [tz]. */
data class Sitting(
    val days: List<Int> = listOf(1, 2, 3, 4, 5, 6),
    val from: Int = 15 * 60 + 30,
    val to: Int = 21 * 60,
    val tz: String = "Asia/Kolkata",
)

data class ChamberRegister(val held: Int? = null, val since: String? = null, val replyMin: Int? = null, val duration: Int = 30)

/** A Digital Office session already in flight — it outranks the roster. */
data class ActiveDoSession(val id: Int, val status: String, val consultationId: Int?)

/** How much the client has in each workspace, and the consultations' figures (dashboard/workspaces). */
data class Workspaces(
    val litigation: Int = 0,
    val projects: Int = 0,
    val registry: Int = 0,
    val offered: Set<String> = emptySet(),   // "litigation" | "projects" | "registry"
    val consultations: Int = 0,
    val awaiting: Int = 0,
    val resolved: Int = 0,
    val reports: Int = 0,
    /** The contact may open consultations (`consultations_offered`); an older server that does not say keeps the figures shown. */
    val consultationsOffered: Boolean = true,
    /** Workspaces switched on for the platform (REQ-100); null from an older server, which switches nothing off. */
    val available: Set<String>? = null,
    /** REQ-103: the wall of each workspace closed to this client (`walls`, keyed projects | registry); empty from an older server. */
    val walls: Map<String, WorkspaceWall> = emptyMap(),
)

/** One workspace wall as the server words it: [lines] first is the lead, the rest the rows; [info] sits behind the (i); [state] none | requested. */
data class WorkspaceWall(
    val title: String, val lines: List<String>, val info: String, val cta: String, val state: String,
    /** REQ-103 A1: the ways to start (Litigation only: enquiry | office | booking), in the server's order and words; empty otherwise. */
    val actions: List<WallStart> = emptyList(),
) {
    val requested: Boolean get() = state == "requested"
}

/** One way to start from a wall: [kind] enquiry | office | booking; [label] is the server's. */
data class WallStart(val key: String, val label: String, val kind: String)

internal val WALL_START_KINDS = setOf("enquiry", "office", "booking")

data class HomeData(
    val firstName: String,
    val unreadCount: Int,
    val workspaces: Workspaces = Workspaces(),
    val actionItems: ActionItemsBundle,
    val nextEvent: NextEvent?,
    val chamber: ChamberState?,
    /** The server refused the Digital Office (403, no consultations permission): its button hides (REQ-072 D1b). */
    val officeDenied: Boolean = false,
)

sealed interface HomeUiState {
    data object Loading : HomeUiState
    data class Ready(val data: HomeData) : HomeUiState
    /** [denied]: the server refused (403), so it is access, not the connection. */
    data class Error(val message: String, val denied: Boolean = false) : HomeUiState
}
