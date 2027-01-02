package com.legumlex.client.feature.board

import com.legumlex.client.data.causeTitle
import com.legumlex.client.data.partyName
import com.legumlex.client.feature.consultations.apiError

import com.legumlex.client.data.api.jsonObject

// -----------------------------------------------------------------------------
// The advocate's Daily Board (REQ-008): what customers_api/v1/board/* sends,
// read from its loose maps into plain classes. Nothing is invented here:
// statuses, groupings, check answers and display text all come from the server.
// -----------------------------------------------------------------------------

internal fun Any?.str(): String = (this as? String)?.takeIf { it != "null" }.orEmpty()
internal fun Any?.strOrNull(): String? = (this as? String)?.takeIf { it.isNotBlank() && it != "null" }
internal fun Any?.int(): Int = (this as? Number)?.toInt() ?: (this as? String)?.toIntOrNull() ?: 0
internal fun Any?.intOrNull(): Int? = (this as? Number)?.toInt() ?: (this as? String)?.toIntOrNull()
internal fun Any?.dbl(): Double = (this as? Number)?.toDouble() ?: (this as? String)?.toDoubleOrNull() ?: 0.0

@Suppress("UNCHECKED_CAST")
internal fun Any?.map(): Map<String, Any?> = (this as? Map<String, Any?>) ?: emptyMap()
internal fun Any?.list(): List<Map<String, Any?>> = (this as? List<*>)?.mapNotNull { it.jsonObject() }.orEmpty()

/** The junior who covers a case: "case" when named on it, "court" when through its court. */
data class JuniorRef(val id: Int, val name: String, val by: String? = null)

/** The morning check's answer: listed_today, listed_tomorrow or not_listed. */
data class MorningCheck(val result: String, val forDate: String?, val at: String?) {
    /** The sentence for the answer, as the app words it. */
    val label: String
        get() = when (result) {
            "listed_today" -> "Listed Today"
            "listed_tomorrow" -> "Listed Tomorrow"
            "not_listed" -> "Not Listed"
            else -> "Checked"
        }
}

data class BoardCase(
    val id: Int,
    val cnr: String,
    val caseNo: String,
    val caseType: String,
    val title: String,
    val petitioner: String,
    val respondent: String,
    val court: String,
    val courtKey: String,
    val room: String,
    val stage: String,
    val nextDate: String?,
    val lastDate: String?,
    val note: String,
    val source: String,
    val junior: JuniorRef?,
    val caseJuniorId: Int?,
    val morningCheck: Boolean,
    val check: MorningCheck?,
    /** REQ-096: the server's own words for the check ("Next Check After 14 Dec"); null from an older server or when it has none. */
    val checkText: String? = null,
    val checkPaused: Boolean = false,
    val itemNo: String,
    /** The server's bench text (judge and court room), shown instead of the room when present. */
    val bench: String = "",
    val judge: String = "",
    /** eCourts' own date for a case flagged Needs Your Eye; the date the counsel had is nextDate. */
    val ecourtsDate: String? = null,
    val needsEye: Boolean = false,
    val hasCnr: Boolean = true,
    /** The case's Date History, newest first (only on the single-case read). */
    val history: List<DateHistoryRow> = emptyList(),
    /** The server's "designation at place" (no room) and the judge as the bench rule addresses them ("Ld. Court" when none). */
    val courtDesig: String = "",
    val judgeLine: String = "",
    /** REQ-038 038.5: the counsel's own folder (one) and tags (many). */
    val folder: LabelRef? = null,
    val tags: List<LabelRef> = emptyList(),
    /** REQ-038 038.6: the summary the server builds to share (no link, never the note). */
    val shareText: String = "",
    /** REQ-038 038.2/038.3: the hearings and orders the case answer carries. */
    val record: CaseRecord = CaseRecord(false, emptyList(), emptyList()),
    /** The day eCourts' check last moved the next date (list items; null when it never did). */
    val dateMovedOn: String? = null,
    /** REQ-177: the holder's case page while the team is on; null otherwise. */
    val hiddenFromTeam: Boolean? = null,
    /** When the case was last read from the court (Update From Court, Add By CNR, a full read); null when never. */
    val readAt: String? = null,
    /** eCourts gives a decision date or a disposal (the server's DISPOSED rule). */
    val disposed: Boolean = false,
    /** REQ-144, all additive (null or false from an older server): a High Court list item's date column in words, and names the court does not show. */
    val dateText: String? = null,
    val namesHidden: Boolean = false,
    val unconfirmed: Unconfirmed? = null,
    /** REQ-149: the server's words for a date the court has withdrawn; the date stays, and is shown with them. */
    val dateMark: String? = null,
    val checkFailedText: String? = null,
    /** "Last Checked 26 Dec 2026, 10:23 PM", and whose record that was. */
    val lastChecked: String? = null,
    val checkedSource: String? = null,
    /** The price of Update From Court (the case's `actions.read`), sent while plans are on. */
    val readPrice: Price? = null,
    /** The High Court's block: only on a High Court case's own read. */
    val highCourt: HighCourtCase? = null,
) {
    /** What only the case's own read carries, kept when an action's reply replaces the case. */
    fun keepingRead(from: BoardCase): BoardCase = copy(history = from.history, record = from.record, readPrice = from.readPrice, highCourt = from.highCourt)

    /** The court line: the court, then the bench the server names (else the room). */
    val courtLine: String get() = listOf(courtShown, judgeShown).filter { it.isNotBlank() }.joinToString(" · ")

    /** The court as the server words it ("Civil Judge (Jr. Div.) at Ludhiana"), else the court name. */
    val courtShown: String get() = courtDesig.ifBlank { court }

    /** The judge line (no room), else the bench the server named, else the room. */
    val judgeShown: String get() = judgeLine.ifBlank { bench.ifBlank { room } }

    /** The name a row leads with: the case number, else the CNR. */
    val heading: String get() = caseNo.ifBlank { cnr }
}

/** One recorded date of a case: the date, where it came from (the server's `label`), and when it was recorded. */
data class DateHistoryRow(val date: String, val source: String, val label: String, val at: String?, val superseded: Boolean = false)

/** The counsel's cause-list format, in the server's own words. */
data class BoardFormat(val summary: String, val paper: String, val orientation: String, val matched: Boolean)

internal fun parseFormat(m: Map<String, Any?>): BoardFormat? =
    if (m.isEmpty()) null else BoardFormat(m["summary"].str(), m["paper"].str(), m["orientation"].str(), m["matched"] == true)

data class RoomGroup(val room: String, val items: List<BoardCase>)
data class CourtGroup(val court: String, val count: Int, val rooms: List<RoomGroup>)

data class BoardDay(
    val date: String,
    val items: List<BoardCase>,
    val byCourt: List<CourtGroup>,
    val total: Int,
    val withResult: Int,
    val listed: Int,
    val format: BoardFormat? = null,
)

data class BoardSummary(
    val today: String,
    val cases: Int,
    val listedToday: Int,
    val listedTomorrow: Int,
    val resultsPending: Int,
    val resultsEntered: Int,
    val juniors: Int,
    val unassignedToday: Int,
    val credits: Int,
    /** True when the server makes this account's app the Counsel workspace (board/summary `counsel`). */
    val counsel: Boolean = false,
    /** The web's counsel-page notice (board/summary `account`, E2E 6 Dec), or null. */
    val account: AccountNotice? = null,
    /** REQ-101: the header's credit state, the trial left and the paywall cards, as the server sends them (UNKNOWN when it does not). */
    val creditView: CreditView = CreditView.UNKNOWN,
    /** REQ-177: applications and resignations waiting, while the team is on; null: no Team button. */
    val teamWaiting: Int? = null,
    /** REQ-177: on `?w=` only: whose workspace is being read, and what is shown. */
    val team: com.legumlex.client.data.team.BoardTeam? = null,
)

data class ImportRowError(val row: Int, val message: String)
data class ImportSample(val cnr: String, val caseNo: String, val court: String, val nextDate: String?, val isNew: Boolean)
data class ImportPreview(
    val importId: String,
    val kind: String,
    val found: Int,
    val new: Int,
    val existing: Int,
    val duplicates: Int,
    val errorCount: Int,
    val errors: List<ImportRowError>,
    val sample: List<ImportSample>,
    /** What the check right after confirming will cost, as the server words it (null from an older server). */
    val cost: ImportCost? = null,
    /** REQ-112 A8 (optional): the most new CNRs one import takes, how many the file has beyond it, and rows that were refused. */
    val cap: Int = 0, val overLimit: Int = 0, val refused: Int = 0,
)

/** The check after an import: [line] is the server's own sentence ("Each case is checked on eCourts now, 1 credit a case."); [covers] how many cases the balance pays for. */
data class ImportCost(val perCase: Int, val cases: Int, val total: Int, val balance: Int, val covers: Int, val line: String)

/** A date eCourts and the imported file disagree on, put to the counsel after an import. */
data class Mismatch(val id: Int, val cnr: String, val caseNo: String, val title: String, val ecourtsDate: String?, val yourDate: String?) {
    val heading: String get() = caseNo.ifBlank { cnr }
}

/** What the check right after an import found: how many were checked on eCourts, how many were left (credits did not cover them), and why it stopped. */
data class ImportCheck(val checked: Int = 0, val unchecked: Int = 0, val stopped: String? = null)

data class ImportDone(val added: Int, val updated: Int, val total: Int, val mismatches: List<Mismatch> = emptyList(), val check: ImportCheck = ImportCheck(), val repeated: Boolean = false,
    /** REQ-112 A8 (optional): what was not added and why, as the server words it, the full count, and the per-import cap. */
    val notAdded: List<NotAdded> = emptyList(), val notAddedCount: Int = 0, val cap: Int = 0)

/** One row an import did not add: its CNR or case number, and the server's reason. */
data class NotAdded(val ref: String, val reason: String)

/** A pack as the server words it: [lasts] is its own "how long this lasts" line, [bonusPct] the bonus (0 for none). */
data class CreditPack(
    val key: String, val label: String, val credits: Int, val price: Double,
    val lasts: String = "", val bonusPct: Int = 0, val base: Double = 0.0, val gstAmount: Double = 0.0,
)

/** The next lot of credits to lapse: how many, when, and what kind (trial, purchase, refund). */
data class NextLapse(val credits: Int, val expiresAt: String, val kind: String)
data class LedgerRow(val id: Int, val whenAt: String, val kind: String, val label: String, val delta: Int, val balanceAfter: Int, val expiresAt: String?, val cases: Int = 1)
data class ExpiringLot(val credits: Int, val expiresAt: String)
data class Purchase(val id: Int, val pack: String, val credits: Int, val status: String, val createdAt: String, val paidAt: String?, val payLink: String?)
/** Credits spent (net of refunds): today, this month, ever. */
data class SpentStats(val today: Int, val month: Int, val all: Int)

/** This morning's check: when, how many cases and credits, and how many are on the daily check. */
data class CheckedStats(val at: String?, val cases: Int, val credits: Int, val onCheck: Int)

/** A pay-first order: the hosted pay page to open, and what it is for. */
data class CheckoutOrder(val order: String, val payUrl: String, val amount: Double, val label: String, val credits: Int)

/** Where an order stands: pending, paid, expired or flagged; the credits it adds, and the balance after. */
data class OrderStatus(val order: String, val status: String, val credits: Int, val balance: Int?)

/** One page of the credits history: how many rows there are in all, and this page's. */
data class LedgerPage(val total: Int, val items: List<LedgerRow>)

/** REQ-105: what a case costs (`per_hearing`): [active] when the per-hearing price is on, [credits] a case, [from] the date it starts. */
data class PerHearing(val active: Boolean, val credits: Int, val from: String)

/** REQ-106: the credits card (`card`), a Quick Load chip (`quick_load`), a Recent Spends row (`recent_spends`, credits positive) and the month-end forecast. */
data class WalletCard(val name: String, val enrolment: String, val years: Int? = null)
data class QuickLoad(val credits: Int, val price: Double, val matched: Int, val pack: String? = null)
data class RecentSpend(val label: String, val caseId: Int?, val date: String, val credits: Int)
data class Forecast(val monthEnd: String, val spent: Int, val expected: Int, val shortBy: Int)

data class CreditsData(
    val balance: Int,
    val expiring: List<ExpiringLot>,
    /** The next lot to lapse (the web's "Expiring Next"); null when nothing is about to. */
    val nextLapse: NextLapse? = null,
    val packs: List<CreditPack>,
    val costAdd: Int,
    val costCheck: Int,
    /** An order copy's price (costs.order); a kept order lists cost 0, so Fetch Again From Court takes its price from here (REQ-051 D4). */
    val costOrder: Int = 0,
    val history: List<LedgerRow>,
    val purchases: List<Purchase>,
    val creditMonths: Int,
    val spent: SpentStats = SpentStats(0, 0, 0),
    val checked: CheckedStats = CheckedStats(null, 0, 0, 0),
    /** Announced cost changes, earliest first, from this counsel's own date (REQ-038 038.11); empty when none is pending. */
    val priceChanges: List<PriceChange> = emptyList(),
    /** REQ-052: How Credits Work, the server's four points in its words (key, title, text); empty from an older server, and the section is hidden. */
    val howCreditsWork: List<CreditTerm> = emptyList(),
    /** REQ-101: the same credit state the summary carries, so a purchase refreshes it here. */
    val creditView: CreditView = CreditView.UNKNOWN,
    /** REQ-105: the first load is matched once; the per-hearing price (null from an older server). */
    val firstLoadMatched: Boolean = false,
    val perHearing: PerHearing? = null,
    val card: WalletCard? = null,
    val quickLoad: List<QuickLoad> = emptyList(),
    val recentSpends: List<RecentSpend> = emptyList(),
    val forecast: Forecast? = null,
    /** REQ-144: what adding and searching cost this counsel now, in the server's words; null from an older server. */
    val showAdd: Price? = null, val showSearch: Price? = null,
)

/** One point of How Credits Work: [key] (result, record, success, worth) picks the app's icon; the words are the server's. */
data class CreditTerm(val key: String, val title: String, val text: String)

data class PriceChange(val action: String, val label: String, val now: Int, val next: Int, val from: String)

// ---- parsing ------------------------------------------------------------------

internal fun parseCase(m: Map<String, Any?>): BoardCase {
    val j = m["junior"].map()
    val chk = m["check"].map()
    return BoardCase(
        id = m["id"].int(),
        cnr = m["cnr"].str(),
        caseNo = m["case_no"].str(),
        caseType = m["case_type"].str(),
        // Names are shown in proper case however they are stored (REQ-163); nothing here is sent back.
        title = causeTitle(m["title"].str(), m["case_no"].str(), m["cnr"].str()),
        petitioner = partyName(m["petitioner"].str()),
        respondent = partyName(m["respondent"].str()),
        court = m["court"].str(),
        courtKey = m["court_key"].str(),
        room = m["room"].str(),
        // Day and range answers begin `stage` with the mark; it is shown once, by the date.
        stage = m["date_mark"].strOrNull().let { k -> if (k == null) m["stage"].str() else m["stage"].str().removePrefix(k).removePrefix(" · ") },
        nextDate = m["next_date"].strOrNull(),
        lastDate = m["last_date"].strOrNull(),
        note = m["note"].str(),
        source = m["source"].str(),
        junior = if (j.isEmpty()) null else JuniorRef(j["id"].int(), j["name"].str(), j["by"].strOrNull()),
        caseJuniorId = m["case_junior_id"].intOrNull(),
        morningCheck = m["morning_check"] == true,
        check = if (chk.isEmpty()) null else MorningCheck(chk["result"].str(), chk["for"].strOrNull(), chk["at"].strOrNull()),
        checkText = m["check_text"].strOrNull()?.takeIf { it.isNotBlank() },
        checkPaused = m["check_paused"] == true,
        itemNo = m["item_no"].str(),
        bench = m["bench"].str(),
        judge = m["judge"].str(),
        ecourtsDate = m["ecourts_date"].strOrNull(),
        hiddenFromTeam = m["hidden_from_team"] as? Boolean,
        needsEye = m["needs_eye"] == true,
        hasCnr = m["has_cnr"] != false && !(m.containsKey("cnr") && m["cnr"].str().isBlank()),
        history = m["history"].list().map { DateHistoryRow(it["date"].str(), it["source"].str(), it["label"].str(), it["at"].strOrNull(), it["superseded"] == true) },
        courtDesig = m["court_line"].str(),
        judgeLine = m["judge_line"].str(),
        folder = m["folder"].map().takeIf { it.isNotEmpty() }?.let(::parseLabelRef),
        tags = m["tags"].list().map(::parseLabelRef),
        shareText = m["share_text"].str(),
        record = parseRecord(m),
        dateMovedOn = m["date_moved_on"].strOrNull(),
        readAt = m["read_at"].strOrNull(),
        disposed = m["decided_on"].strOrNull() != null || m["disposal"].strOrNull() != null,
        dateText = m["date_text"].strOrNull(),
        namesHidden = m["names_hidden"] == true || m["high_court"].map()["names_hidden"] == true,
        unconfirmed = m["date_unconfirmed"].map().takeIf { it.isNotEmpty() }?.let { Unconfirmed(it["date"].strOrNull(), it["text"].str()) },
        dateMark = m["date_mark"].strOrNull()?.takeIf { it.isNotBlank() },
        checkFailedText = m["check_failed_text"].strOrNull(),
        lastChecked = m["last_checked"].map()["text"].strOrNull(),
        checkedSource = m["last_checked"].map()["source_label"].strOrNull(),
        readPrice = parsePrice(m["actions"].map()["read"]),
        highCourt = parseHighCourt(m["high_court"]),
    )
}

/** board/day: the server's own grouping is kept as sent (court, then room, then item; or by junior). */
internal fun parseDay(d: Map<String, Any?>): BoardDay {
    val counts = d["counts"].map()
    return BoardDay(
        date = d["date"].str(),
        items = d["items"].list().map(::parseCase),
        byCourt = d["by_court"].list().map { c ->
            CourtGroup(
                court = c["court"].str(),
                count = c["count"].int(),
                rooms = c["rooms"].list().map { r -> RoomGroup(r["room"].str(), r["items"].list().map(::parseCase)) },
            )
        },
        total = counts["total"].int(),
        withResult = counts["with_result"].int(),
        listed = counts["listed"].int(),
        format = parseFormat(d["format"].map()),
    )
}

internal fun parseSummary(d: Map<String, Any?>) = BoardSummary(
    today = d["today"].str(),
    cases = d["cases"].int(),
    listedToday = d["listed_today"].int(),
    listedTomorrow = d["listed_tomorrow"].int(),
    resultsPending = d["results_pending"].int(),
    resultsEntered = d["results_entered"].int(),
    juniors = d["juniors"].int(),
    unassignedToday = d["unassigned_today"].int(),
    credits = d["credits"].int(),
    counsel = d["counsel"] == true,
    account = parseAccountNotice(d["account"].map()),
    creditView = parseCreditView(d["credit_view"]),
    teamWaiting = com.legumlex.client.data.team.parseTeamWaiting(d["team"]),
    team = com.legumlex.client.data.team.parseBoardTeam(d["team"]),
)

internal fun parsePreview(d: Map<String, Any?>) = ImportPreview(
    importId = d["import_id"].str(),
    kind = d["kind"].str(),
    found = d["found"].int(),
    new = d["new"].int(),
    existing = d["existing"].int(),
    duplicates = d["duplicates"].int(),
    errorCount = d["error_count"].int(),
    errors = d["errors"].list().map { ImportRowError(it["row"].int(), it["message"].str()) },
    sample = d["sample"].list().map {
        ImportSample(it["cnr"].str(), it["case_no"].str(), it["court"].str(), it["next_date"].strOrNull(), it["is_new"] == true)
    },
    cost = d["cost"].map().takeIf { it.isNotEmpty() }?.let { ImportCost(it["per_case"].int(), it["cases"].int(), it["total"].int(), it["balance"].int(), it["covers"].int(), it["line"].str()) },
    cap = d["cnr_max"].int(), overLimit = d["over_limit"].int(), refused = d["refused"].int(),
)

internal fun parseImportDone(d: Map<String, Any?>) = ImportDone(
    d["added"].int(), d["updated"].int(), d["total"].int(),
    d["mismatches"].list().map { Mismatch(it["id"].int(), it["cnr"].str(), it["case_no"].str(), causeTitle(it["title"].str(), it["case_no"].str(), it["cnr"].str()), it["ecourts_date"].strOrNull(), it["your_date"].strOrNull()) },
    d["check"].map().let { ImportCheck(it["checked"].int(), it["unchecked"].int(), it["stopped"].let { v -> if (v == null || v == false) null else v.toString().ifBlank { null } }) },
    d["repeated"] == true,
    d["not_added"].list().map { NotAdded(it["cnr"].str().ifBlank { it["case_no"].str() }, it["reason"].str()) },
    d["not_added_count"].int(), d["cnr_max"].int(),
)

internal fun parseLedgerRow(it: Map<String, Any?>) =
    LedgerRow(it["id"].int(), it["when"].str(), it["kind"].str(), it["label"].str(), it["delta"].int(), it["balance_after"].int(), it["expires_at"].strOrNull())

/** A grouped history row: what the web shows (kind, day, when, delta, balance_after, what, cases). */
internal fun parseGroupedRow(it: Map<String, Any?>) =
    LedgerRow(0, it["when"].str(), it["kind"].str(), it["what"].str(), it["delta"].int(), it["balance_after"].int(), null, it["cases"].intOrNull() ?: 1)

internal fun parseLedgerPage(d: Map<String, Any?>) = d["items"].list().map { if (d["grouped"] == true) parseGroupedRow(it) else parseLedgerRow(it) }.let { LedgerPage(d["total"].intOrNull() ?: it.size, it) }

internal fun parseCredits(d: Map<String, Any?>): CreditsData {
    val costs = d["costs"].map()
    return CreditsData(
        balance = d["balance"].int(),
        expiring = d["expiring"].list().map { ExpiringLot(it["credits"].int(), it["expires_at"].str()) },
        packs = d["packs"].list().map { CreditPack(it["key"].str(), it["label"].str(), it["credits"].int(), it["price"].dbl(), it["lasts"].str(), it["bonus_pct"].int(), it["base"].dbl(), it["gst_amount"].dbl()) },
        nextLapse = d["next_lapse"].map().takeIf { it.isNotEmpty() }?.let { NextLapse(it["credits"].int(), it["expires_at"].str(), it["kind"].str()) },
        costAdd = costs["add"].int(),
        costCheck = costs["check"].int(),
        costOrder = costs["order"].int(),
        // The web's grouped rows (a morning's checks are one row) when the server sends them, else the raw ledger.
        history = if (d["history_rows"] is List<*>) d["history_rows"].list().map(::parseGroupedRow) else d["history"].list().map(::parseLedgerRow),
        purchases = d["purchases"].list().map {
            Purchase(it["id"].int(), it["pack"].str(), it["credits"].int(), it["status"].str(), it["created_at"].str(), it["paid_at"].strOrNull(), it["pay_link"].strOrNull())
        },
        creditMonths = d["credit_months"].int(),
        spent = d["spent"].map().let { SpentStats(it["today"].int(), it["month"].int(), it["all"].int()) },
        checked = d["checked"].map().let { CheckedStats(it["at"].strOrNull(), it["cases"].int(), it["credits"].int(), it["on_check"].int()) },
        howCreditsWork = d["how_credits_work"].list().map { CreditTerm(it["key"].str(), it["title"].str(), it["text"].str()) }
            .filter { it.title.isNotBlank() && it.text.isNotBlank() },
        priceChanges = d["price_changes"].list().map { PriceChange(it["action"].str(), it["label"].str(), it["now"].int(), it["next"].int(), it["from"].str()) },
        creditView = parseCreditView(d["credit_view"]),
        firstLoadMatched = d["first_load_matched"] == true || parseCreditView(d["credit_view"]).firstLoadMatched,
        showAdd = parsePrice(d["show"].map()["add"]),
        showSearch = parsePrice(d["show"].map()["search"]),
        card = d["card"].map().takeIf { it.isNotEmpty() }?.let { WalletCard(it["name"].str(), it["enrolment"].str(), it["years"].intOrNull()) },
        quickLoad = d["quick_load"].list().map { QuickLoad(it["credits"].int(), it["price"].dbl(), it["matched"].int(), it["pack"].strOrNull()?.takeIf { k -> k.isNotBlank() }) }.filter { it.credits > 0 },
        recentSpends = d["recent_spends"].list().map { RecentSpend(it["label"].str(), it["case_id"].intOrNull(), it["date"].str(), it["credits"].int()) },
        forecast = d["forecast"].map().takeIf { it.isNotEmpty() }?.let { Forecast(it["month_end"].str(), it["spent"].int(), it["expected"].int(), it["short_by"].int()) },
        perHearing = d["per_hearing"].map().takeIf { it.isNotEmpty() }?.let { PerHearing(it["active"] == true, it["credits"].int(), it["from"].str()) },
    )
}

// ---- the Counsel home (board/today) ------------------------------------------------

/** A court on today's list: its name, the bench line the server words, and how many cases. */

/** A case whose date eCourts and the diary disagree on, to settle. */
data class NeedsEye(val id: Int, val cnr: String, val caseNo: String, val title: String, val ecourtsDate: String?, val earlierDate: String?) {
    val heading: String get() = caseNo.ifBlank { cnr }
}

/** The morning check ran short of credits: how far it got. */
data class CheckShort(val checked: Int, val of: Int, val creditsHad: Int, val unchecked: Int)

data class TodayCredits(
    val balance: Int,
    val cost: Int,
    val perMorning: Int,
    /** Whole days of checks left; 0 is less than a day; null when no case is on the daily check. */
    val daysLeft: Int?,
    val daysLabel: String,
    val low: Boolean,
)

data class CounselToday(
    val empty: Boolean,
    val date: String,
    val weekday: String,
    val listedToday: Int,
    val listedTomorrow: Int,
    val casesTracked: Int,
    val onCheck: Int,
    val credits: TodayCredits,
    val short: CheckShort?,
    val checkedAt: String?,
    val courtsN: Int,
    val needsEye: List<NeedsEye>,
    /** The account's state as the web's notice says it (board/today `account`, E2E 6 Dec), or null when there is nothing to tell. */
    val account: AccountNotice? = null,
)

/** The web's counsel-page notice (board_account_notice): state, title and message, in the server's words. */
data class AccountNotice(val state: String, val title: String, val message: String, val needs: VerifyNeeds? = null)

/** REQ-116 A4: what Verified still needs (account.needs / verification.needs); null when the server does not say. */
data class VerifyNeeds(val certificate: Boolean, val pan: Boolean)

internal fun parseNeeds(v: Any?): VerifyNeeds? = (v as? Map<*, *>)?.let { VerifyNeeds(it["certificate"] == true, it["pan"] == true) }

internal fun parseAccountNotice(d: Map<String, Any?>): AccountNotice? =
    d.takeIf { it.isNotEmpty() }?.let { AccountNotice(it["state"].str(), it["title"].str(), it["message"].str(), parseNeeds(it["needs"])) }?.takeIf { it.state.isNotBlank() }

/** The web shows its notice on every counsel page only while the firm has suspended paid actions (account_notice.php). */
fun shownNotice(n: AccountNotice?): AccountNotice? = n?.takeIf { it.state == "suspended" && (it.title.isNotBlank() || it.message.isNotBlank()) }

internal fun parseToday(d: Map<String, Any?>): CounselToday {
    val c = d["credits"].map()
    val s = d["short"].map()
    return CounselToday(
        empty = d["empty"] == true,
        date = d["date"].str(),
        weekday = d["weekday"].str(),
        listedToday = d["listed_today"].int(),
        listedTomorrow = d["listed_tomorrow"].int(),
        casesTracked = d["cases_tracked"].int(),
        onCheck = d["on_check"].int(),
        credits = TodayCredits(
            balance = c["balance"].int(), cost = c["cost"].int(), perMorning = c["per_morning"].int(),
            daysLeft = c["days_left"].intOrNull(), daysLabel = c["days_label"].str(), low = c["low"] == true,
        ),
        short = if (s.isEmpty()) null else CheckShort(s["checked"].int(), s["of"].int(), s["credits_had"].int(), s["unchecked"].int()),
        checkedAt = d["checked_at"].strOrNull(),
        courtsN = d["courts_n"].int(),
        needsEye = d["needs_eye"].list().map {
            NeedsEye(it["id"].int(), it["cnr"].str(), it["case_no"].str(), causeTitle(it["title"].str(), it["case_no"].str(), it["cnr"].str()), it["ecourts_date"].strOrNull(), it["earlier_date"].strOrNull())
        },
        account = parseAccountNotice(d["account"].map()),
    )
}

internal fun parseCheckout(d: Map<String, Any?>): CheckoutOrder {
    val p = d["pack"].map()
    return CheckoutOrder(d["order"].str(), d["pay_url"].str(), d["amount"].dbl(), p["label"].str(), p["credits"].int())
}

internal fun parseOrder(d: Map<String, Any?>) = OrderStatus(d["order"].str(), d["status"].str(), d["credits"].int(), d["balance"].intOrNull())

// ---- Home (board/home) ------------------------------------------------------------------

data class HomeProfile(
    val name: String, val displayName: String, val initials: String, val barCouncil: String, val enrolmentNo: String,
    val yearsAtBar: Int?, val chambers: String, val email: String, val mobile: String,
    /** The districts of the counsel's cases; never a court room. */
    val districts: List<String>, val daysOnPlatform: Int,
    /** The firm's check of the enrolment, as the server says: pending | verified | rejected, or empty when it does not say. */
    val review: String = "",
    /** REQ-109 A4: Where You Practise. */
    val homeDistrict: String = "",
)

data class HomeTiles(
    val ongoing: Int, val criminal: Int, val civil: Int, val ni: Int, val unknown: Int,
    val hearings: Int, val busiestDate: String?, val busiestCount: Int,
    val datesCaught: Int, val disposedThisYear: Int, val oldestRunningYear: Int?,
    val notConfirmed: Int = 0,
)

/** One slice of the practice mix: the specialty's label, its share of the counsel's cases in percent, and its side (civil, criminal, both; anything else is read as unknown). */
data class MixShare(val label: String, val share: Int, val side: String = "")

/** The lean, from `analytics.specialty.lean`: the winning [side] ("civil", "criminal", "even"), the server's [title] and [sentence] (REQ-091 A5, absent on an older server), the two whole scores adding to 10 and the winner's [score] out of 10 (REQ-091 A6, absent on an older server). Null until enough cases are read. */
data class HomeLean(val side: String, val title: String, val civil: Int, val criminal: Int, val sentence: String = "", val score: Int? = null)

/** The Specialty Trait's data, from `analytics.specialty`. Every key is optional. */
data class HomeSpecialty(val lean: HomeLean?, val mix: List<MixShare>, /** The trade line ("Civil Litigator (Suits)"), only once the server names it (from 10 classified cases). */ val trade: String = "")

/** One day of this week from `analytics.week.days`: the ISO [date], the server's short [day] name and the cases [listed] on it. */
data class WeekDay(val date: String, val day: String, val listed: Int, val notConfirmed: Int = 0)

/** The week by day and the per-day [capacity] (`analytics.saturation.capacity`); null when the server sends either no days or no capacity. */
data class HomeWeek(val days: List<WeekDay>, val capacity: Int)

data class CounselHome(
    val profile: HomeProfile, val tiles: HomeTiles, val specialty: HomeSpecialty,
    val firstSteps: FirstSteps? = null,
    val week: HomeWeek? = null,
    /** REQ-112 A3 (optional): the account state board/home carries, so Awaiting Approval clears without a restart; [accountSent] says the key was there. */
    val account: AccountNotice? = null, val accountSent: Boolean = false,
    /** REQ-184 B, for a junior's or clerk's Home: who is signed in, and the dates moved since yesterday. Absent on an older server. */
    val me: HomeMe? = null, val datesMoved: Int? = null,
    /** The tiles the server sent: a member gets only those their rights open. */
    val sent: Set<String> = emptySet(),
)

/** A junior's number and council as accepted; [years] only once our office approved the enrolment. */
data class HomeMe(val name: String, val council: String, val number: String, val years: Int?)

/** "Court No. 6" among the districts is a court room, not a place: left out, as the web's profile page does. */
private val COURT_ROOM = Regex("^(court|room)\\b", RegexOption.IGNORE_CASE)

internal fun parseHome(d: Map<String, Any?>): CounselHome {
    val p = d["profile"].map()
    val sp = d["analytics"].map()["specialty"].map()
    val ln = sp["lean"].map()
    val t = d["tiles"].map()
    val dy = t["diary"].map()
    val tm = t["this_month"].map()
    val bz = tm["busiest"].map()
    val ds = t["disposed"].map()
    val me = d["me"].map()
    val bar = me["bar"].map()
    return CounselHome(
        me = me.takeIf { it.isNotEmpty() }?.let { HomeMe(it["name"].str(), bar["council"].str(), bar["number"].str(), bar["years_at_bar"].intOrNull()) },
        datesMoved = t["dates_moved"].map()["count"].intOrNull(), sent = t.keys.map { it.toString() }.toSet(),
        profile = HomeProfile(
            name = p["name"].str(), displayName = p["display_name"].str(), initials = p["initials"].str(), barCouncil = p["bar_council"].str(),
            enrolmentNo = p["enrolment_no"].str(), yearsAtBar = p["years_at_bar"].intOrNull(), chambers = p["chambers"].str(), email = p["email"].str(),
            mobile = p["mobile"].str(), districts = (p["districts"] as? List<*>)?.mapNotNull { (it as? String)?.takeIf { d -> d.isNotBlank() && !COURT_ROOM.containsMatchIn(d.trim()) } }.orEmpty(),
            daysOnPlatform = p["days_on_platform"].int(),
            review = p["review"].str().takeIf { it in setOf("pending", "verified", "rejected") }.orEmpty(),
            homeDistrict = p["home_district"].str().trim(),
        ),
        tiles = HomeTiles(
            ongoing = dy["ongoing"].int(), criminal = dy["criminal"].int(), civil = dy["civil"].int(), ni = dy["ni"].int(), unknown = dy["unknown"].int(),
            hearings = tm["hearings"].int(), busiestDate = bz["date"].strOrNull(), busiestCount = bz["count"].int(),
            datesCaught = t["dates_caught"].map()["count"].int(), disposedThisYear = ds["this_year"].int(), oldestRunningYear = ds["oldest_running_year"].intOrNull(),
            notConfirmed = tm["not_confirmed"].int(),
        ),
        specialty = HomeSpecialty(
            lean = if (ln["title"].str().isNotBlank() && ln["civil"] is Number && ln["criminal"] is Number) HomeLean(ln["side"].str(), ln["title"].str(), ln["civil"].int(), ln["criminal"].int(), ln["sentence"].str(), ln["score"].intOrNull()) else null,
            mix = sp["mix"].list().map { MixShare(it["label"].str(), it["share"].int(), it["side"].str()) },
            trade = sp["trade"].map().let { tr -> if (tr["forming"] == true) "" else tr["name"].str() },
        ),
        firstSteps = parseFirstSteps(d["first_steps"]),
        account = parseAccountNotice(d["account"].map()), accountSent = d.containsKey("account"),
        week = d["analytics"].map().let { a ->
            val days = a["week"].map()["days"].list().map { WeekDay(it["date"].str(), it["day"].str(), it["listed"].int(), it["not_confirmed"].int()) }
            val cap = a["saturation"].map()["capacity"].int()
            if (days.size == 7 && cap > 0) HomeWeek(days, cap) else null
        },
    )
}

/** The line Counsel Home shows while the firm has not yet verified the enrolment (REQ-010); nothing is said for any other state. */
const val ENROLMENT_PENDING_LINE = "Your enrolment is with our reviewers."
/** REQ-116: with two stages the review is only under way once the certificate is in (in_review); Unverified has nothing with the reviewers, Verified has the mark. */
fun enrolmentLine(p: HomeProfile, state: String? = null): String? = if (p.review == "pending" && state != "unverified" && state != "verified") ENROLMENT_PENDING_LINE else null

// ---- Add By CNR (find, then add) ------------------------------------------------------

/** The case eCourts returned for a CNR, shown before it is added. */
data class CnrPreview(val cnr: String, val caseNo: String, val caseType: String, val title: String, val court: String, val room: String, val bench: String, val nextDate: String?, val stage: String)

/** Step one's answer: [lookupId] confirms it (kept 2 hours), [charged] the credits taken now, [balance] what is left. */
data class CnrLookup(val lookupId: String, val charged: Int, val balance: Int, val case: CnrPreview)

internal fun parseLookup(d: Map<String, Any?>): CnrLookup {
    val c = d["case"].map()
    return CnrLookup(
        d["lookup_id"].str(), d["charged"].int(), d["balance"].int(),
        CnrPreview(c["cnr"].str(), c["case_no"].str(), c["case_type"].str(), causeTitle(c["title"].str(), c["case_no"].str(), c["cnr"].str()), c["court"].str(), c["room"].str(), c["bench"].str(), c["next_date"].strOrNull(), c["stage"].str()),
    )
}

// ---- Add By Case Number (REQ-109): the court and case-type lists, and the matches a search found ----

data class SearchCourt(val code: String, val label: String, val district: String, val mine: Boolean)
data class CaseTypeOption(val code: String, val label: String)

/** One case a search found; [cnr] is what a pick sends on to the CNR lookup. */
data class CaseMatch(
    val cnr: String, val caseNo: String, val filingNo: String, val filingDate: String?, val status: String, val court: String, val petitioner: String, val respondent: String,
    /** REQ-109 A1: the server ranks the matches (pending first, then likely, then newest); [likelyReason] is its own words for a Likely one. */
    val pending: Boolean = false, val likely: Boolean = false, val likelyReason: String = "",
    /** REQ-109 A2: the match's own court code (a district search spans courts). */
    val courtCode: String = "",
)

/** A search's answer: [cached] repeats within a day are free; [charged] whole credits taken now (0.6 runs as a tally on the server). */
/** [source] is ecourts, index or cache; the screen treats them alike. */
data class CaseSearch(val matches: List<CaseMatch>, val cached: Boolean, val charged: Int, val balance: Int?, val source: String = "")

internal fun parseCourts(d: Map<String, Any?>): List<SearchCourt> =
    d["courts"].list().map { SearchCourt(it["code"].str(), it["label"].str(), it["district"].str(), it["mine"] == true) }.filter { it.code.isNotBlank() }

internal fun parseCaseTypes(d: Map<String, Any?>): List<CaseTypeOption> =
    d["case_types"].list().map { CaseTypeOption(it["code"].str(), it["label"].str()) }.filter { it.code.isNotBlank() }

internal fun parseCaseSearch(d: Map<String, Any?>): CaseSearch = CaseSearch(
    d["matches"].list().map {
        CaseMatch(it["cnr"].str(), it["case_no"].str(), it["filing_no"].str(), it["filing_date"].strOrNull(), it["status"].str(), it["court"].str(), partyName(it["petitioner"].str()), partyName(it["respondent"].str()),
            it["pending"] == true, it["likely"] == true, it["likely_reason"].str(), it["court_code"].str())
    }.filter { it.cnr.isNotBlank() },
    d["cached"] == true, d["charged"].int(), d["balance"].intOrNull(), d["source"].str(),
)

/** The field a 422 names (court, case_type, number, year), from the refusal's body. */
fun Throwable.boardField(): String? = runCatching { org.json.JSONObject(apiError().body).optString("field").takeIf { it.isNotBlank() } }.getOrNull()

/** The line under the matches, in the web's words. */
internal fun caseSearchNote(found: Int, cached: Boolean): String = when {
    found == 0 -> "No case was found under this number. Please check the court, the case type, the number and the year."
    cached -> "These are the results of your search earlier today. There is no charge for seeing them again."
    else -> "Several cases can carry the same number. Check the filing number and the parties before you pick one."
}

internal fun matchParties(m: CaseMatch) = m.petitioner + if (m.respondent.isNotBlank()) " versus ${m.respondent}" else ""

// ---- Add By Case Number, smarter (REQ-109 A1): GET board/case_number/suggest ----

/** What the server read from the typed text; [cnr] is true when it is a full CNR. */
data class SuggestParsed(val type: String, val typeCode: String, val number: String, val year: String, val cnr: Boolean)
data class SuggestType(val code: String, val label: String, val count: Int)
data class SuggestDistrict(val name: String, val count: Int)
data class SuggestCourt(val code: String, val label: String, val district: String, val count: Int)
data class Suggest(
    val parsed: SuggestParsed,
    val typesMine: List<SuggestType>, val typesOther: List<SuggestType>,
    /** The court level the type is heard at, with the server's label ("Magistrate Courts"); blank when the type is unknown (nothing is filtered). */
    val level: String, val levelLabel: String,
    val courtsMine: List<SuggestCourt>, val courtsOther: List<SuggestCourt>, val hidden: Int,
    /** REQ-109 A2: the district the courts are of, the districts to choose from, the saved home district, and whether "Any Court In <District>" is offered. */
    val district: String = "", val districts: List<SuggestDistrict> = emptyList(), val home: String = "", val any: Boolean = false,
    /** REQ-109 A4: where [home] came from: profile | diary | city | none. */
    val homeSource: String = "none",
)

internal fun parseSuggest(d: Map<String, Any?>): Suggest {
    val p = d["parsed"].map(); val t = d["types"].map(); val c = d["courts"].map()
    fun types(k: String) = t[k].list().map { SuggestType(it["code"].str(), it["label"].str(), it["count"].int()) }.filter { it.code.isNotBlank() }
    fun courts(k: String) = c[k].list().map { SuggestCourt(it["code"].str(), it["label"].str(), it["district"].str(), it["count"].int()) }.filter { it.code.isNotBlank() }
    return Suggest(
        SuggestParsed(p["type"].str(), p["type_code"].str(), p["number"].str(), p["year"].str(), p["cnr"] == true),
        types("mine"), types("other"), c["level"].str(), c["level_label"].str(), courts("mine"), courts("other"), c["hidden"].int(),
        d["district"].str(), d["districts"].list().map { SuggestDistrict(it["name"].str(), it["count"].int()) }.filter { it.name.isNotBlank() }, d["home"].str(), c["any"] == true,
        d["home_source"].str().takeIf { it in setOf("profile", "diary", "city") } ?: "none",
    )
}
