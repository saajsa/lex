package com.legumlex.client.feature.cases

import com.legumlex.client.ui.theme.LexColors
import com.legumlex.client.ui.theme.Lex
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.Composable
import com.legumlex.client.ui.theme.StatusPalette
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

enum class CaseFilter(val apiValue: String?, val label: String) {
    ALL(null, "All"),
    ACTIVE("active", "Active"),
    CLOSED("closed", "Disposed"),
}

/**
 * A case's status in the cases module's own words (case_status:
 * active / pending / disposed), as the portal's case_pill shows them.
 */
enum class CaseStatus(val label: String, private val tone: (LexColors) -> StatusPalette) {
    ONGOING("Active", { it.blue }),
    SETTLED("Disposed", { it.neutral }),
    PENDING("Pending", { it.warning }),
    CLOSED("Disposed",  { it.neutral }),
    UNKNOWN("Pending", { it.neutral });

    val palette: StatusPalette @Composable @ReadOnlyComposable get() = tone(Lex.colors)

    companion object {
        fun from(raw: String?): CaseStatus = when (raw?.lowercase()?.trim()) {
            // A transferred case is still live (it moved courts), so it reads
            // as Ongoing; a completed case is terminal, so it reads as Closed.
            "active", "ongoing", "transferred"                          -> ONGOING
            "settled", "resolved"                                       -> SETTLED
            "on_hold", "pending"                                        -> PENDING
            "closed", "dismissed", "withdrawn", "disposed", "completed" -> CLOSED
            else                                                        -> UNKNOWN
        }
    }
}

data class CaseSummary(
    val id: String,
    val title: String,
    val number: String,
    val status: CaseStatus,
    val courtName: String?,
    val courtNo: String?,
    val judgeName: String?,
    val filedDate: LocalDate?,
    val hearingCount: Int,
    val nextHearingDate: LocalDate?,
    val nextHearingTime: LocalTime?,
    val nextHearingPurpose: String?,
    val lastActivityAt: LocalDateTime?,
    // Disposition for closed/settled matters — the client's "how did it end?".
    val disposalType: String?,
    val disposalDate: LocalDate?,
)

data class CaseDetail(
    val summary: CaseSummary,
    val filedDate: LocalDate?,
    val court: String?,
    val courtHierarchy: String?,
    val courtNumber: String?,
    val benchType: String?,
    val judge: String?,
    val advocate: String?,
    val advocateDesignation: String?,
    val advocateEmail: String?,
    val advocateAvatarUrl: String?,
    val originConsultationId: String?,
    val disposalReason: String?,
    /** The last day to appeal, as the firm recorded it (information only). */
    val appealDeadline: LocalDate? = null,
    val appealNote: String? = null,
    val parties: Parties,
    val acts: List<CaseAct>,
    val orders: List<CaseOrder>,
    val documents: List<CaseFile>,
    val upcomingHearings: List<HearingRow>,
    val pastHearings: List<HearingRow>,
    /** Counsel on record, lead first (cases_case_counsel). */
    val counsel: List<CounselOnRecord> = emptyList(),
)

/** One counsel on the case, as a fund names its managers (owner, 2026-10-24). */
data class CounselOnRecord(
    val name: String,
    val honorific: String,
    val designation: String,
    val intro: String,
    val photoUrl: String?,
    val lead: Boolean,
)

/** A hearing's client_summary as shown (REQ-069): the server's text with its line breaks, or null when absent, not text or blank. */
fun clientSummaryOf(raw: Any?): String? =
    (raw as? String)?.replace("\r\n", "\n")?.replace('\r', '\n')?.trim()?.takeIf { it.isNotBlank() }

/** The orders a hearing shows as buttons (REQ-067 Amendment 2): only those whose document is on file, since a button opens it. */
fun orderButtons(orders: List<CaseOrder>): List<CaseOrder> = orders.filter { it.hasDocument }

/** A hearing's status in words; a past date still marked Scheduled with no outcome is Listed, as the hearings list says. */
fun hearingStatusText(status: String, outcome: String?, past: Boolean): String =
    if (past && status.equals("Scheduled", true) && outcome.isNullOrBlank()) "Listed"
    else com.legumlex.client.feature.hearings.hearingStatusLabel(status, outcome)

/** How the counsel on record are laid out (REQ-068): full cards, then a list whose rows open a card. */
data class CounselLayout(val cards: List<CounselOnRecord>, val rows: List<CounselOnRecord>)

/** One or two counsel: a card each. Three or more: the lead's card (else the first's), and the rest, in order, as rows. */
fun counselLayout(counsel: List<CounselOnRecord>): CounselLayout {
    if (counsel.size <= 2) return CounselLayout(counsel, emptyList())
    val lead = counsel.firstOrNull { it.lead } ?: counsel.first()
    return CounselLayout(listOf(lead), counsel.filter { it !== lead })
}

/** The consultation Message opens, on the lead's card only and only when the case came from one; else none. */
fun counselMessage(c: CounselOnRecord, originConsultationId: String?): String? =
    originConsultationId?.takeIf { c.lead && it.isNotBlank() }

/** The salutation as words: "Adv" is Advocate, "Sr. Adv" Senior Advocate, anything else as written. */
fun counselSalutation(honorific: String): String = when (honorific.trim().trimEnd('.').lowercase()) {
    "adv" -> "Advocate"
    "sr. adv", "sr adv" -> "Senior Advocate"
    else -> honorific.trim()
}

/** A notice of this case, as the client's notices list words it. */
data class CaseNotice(
    val id: String,
    val reference: String,
    val inbound: Boolean,
    val type: String,
    val counterparty: String,
    val statusLabel: String,
    val date: LocalDate?,
)

data class Parties(
    val petitioners: List<Party>,
    val respondents: List<Party>,
    /** Interveners, proforma parties and anyone else on the record. */
    val others: List<Party> = emptyList(),
)

data class Party(
    val name: String,
    val address: String?,
    val advocateName: String? = null,
    val role: String? = null,
)

data class CaseAct(val name: String, val sections: String?)

data class CaseOrder(
    val id: String,
    val date: LocalDate?,
    val type: String,          // order | interim | final
    val relief: String?,       // short badge, e.g. "Stay granted"
    val summary: String?,      // AI short summary (card)
    val fullText: String?,     // AI verbatim transcription (toggle)
    val coram: String?,        // bench as printed on the order
    val nextDate: LocalDate?,
    val purposeNext: String?,
    val hasDocument: Boolean,  // the order itself is on file and shared with the client
    val documentName: String?,
    val ocrStatus: String,     // pending | done | failed — gates the summary state
    /** The hearing the order's file is filed on (REQ-067); null when on the case, or from a server before REQ-067. */
    val hearingId: String? = null,
    /** The file the order is (REQ-159); null from an older server. */
    val fileId: String? = null,
)

/** What an order is, one rule for the app: the server's `is_order` when sent, else the tag "Order" (REQ-159). */
fun isOrderFile(isOrder: Boolean?, tag: String?): Boolean = isOrder ?: tag.equals("Order", ignoreCase = true)

/**
 * The case's files apart (REQ-159): the papers, and the order files that orders[] does not carry, which would
 * otherwise be nowhere. Matched by file id; by name only when the server sends no file id.
 */
fun splitCaseFiles(files: List<CaseFile>, orders: List<CaseOrder>): Pair<List<CaseFile>, List<CaseFile>> {
    val (orderFiles, papers) = files.partition { it.isOrder }
    return papers to orderFiles.filter { f ->
        orders.none { o -> if (o.fileId != null) o.fileId == f.id else o.hasDocument && o.documentName == f.name }
    }
}

/**
 * The orders that belong to one hearing (REQ-067): by the hearing the order's
 * file is filed on, and only for an order with none, by the date. An order
 * filed on another hearing never matches by date.
 */
fun ordersForHearing(orders: List<CaseOrder>, hearingId: String, date: LocalDate?): List<CaseOrder> = orders.filter { o ->
    if (o.hearingId != null) o.hearingId == hearingId else o.date != null && o.date == date
}

data class CaseFile(
    val id: String,
    val name: String,
    val fileType: String?,
    val date: LocalDate?,
    val tag: String,             // relation-type label (Order, Docket, Legal Notice, …)
    val relation: String,        // "case" (filed against the matter) | "hearing"
    val hearingDate: LocalDate? = null,  // for hearing-relation docs
    val isOrder: Boolean = isOrderFile(null, tag),
)

data class HearingRow(
    val id: String,
    val date: LocalDate?,
    val time: LocalTime?,
    val status: String,
    val purpose: String?,
    val nextDate: LocalDate? = null,
    /** "required" | "optional" | "not_required" | null — whether the client is to attend. */
    val clientAttendance: String? = null,
    /** What the advocate has asked the client to bring or do, as written. */
    val clientInstructions: String? = null,
    /** What was recorded (Heard, Adjourned, Postponed, No Appearance), or null; the status is then Completed. */
    val outcome: String? = null,
    /** Counsel's note shown to the client (REQ-069): only for a concluded hearing whose note is marked Show To Client; else null. */
    val clientSummary: String? = null,
)

/** Hearings that are still to happen: not cancelled, not already heard. */
val HearingRow.isLive: Boolean
    get() = status.trim().lowercase() !in setOf("cancelled", "completed")

data class TimelineEvent(
    val type: String,
    val at: LocalDateTime?,
    val title: String,
    val description: String?,
)
