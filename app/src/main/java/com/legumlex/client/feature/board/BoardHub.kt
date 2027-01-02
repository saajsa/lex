package com.legumlex.client.feature.board

import android.content.Context
import com.legumlex.client.feature.consultations.apiError
import com.legumlex.client.feature.profile.ProfileHub
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Whether this sign-in has the Daily Board, as the server says. */
sealed interface BoardAccess {
    /** Not asked yet, or the server could not be reached. */
    data object Unknown : BoardAccess

    /** Not for this account, or the server's switch is off (404 board_off, 403): the feature stays hidden. */
    data object No : BoardAccess

    data class Yes(val summary: BoardSummary) : BoardAccess
}

/**
 * Who has the Daily Board, app-wide: Home's tile and More's row show only when
 * the server answers the board's summary. The server decides (its switch, the
 * contact's permission, a board profile), so a 404 or 403 hides the feature and
 * nothing else changes. A plain singleton, as the app's other hubs are; cleared
 * at sign-out and when the person switches accounts.
 */
object BoardHub {
    /** The server said the Counsel workspace is paused (403 code `paused`): the paused screen shows. Cleared at sign-out, and by any answer that is not that refusal. */
    private val _paused = MutableStateFlow(false)
    val paused: StateFlow<Boolean> = _paused.asStateFlow()
    /** The server's own words for the pause (they differ for a staff account and an engagement); null shows PAUSED_TEXT. */
    private val _pausedMessage = MutableStateFlow<String?>(null)
    val pausedMessage: StateFlow<String?> = _pausedMessage.asStateFlow()
    fun markPaused(on: Boolean, message: String? = null) { _paused.value = on; _pausedMessage.value = if (on) message else null }

    private val _access = MutableStateFlow<BoardAccess>(BoardAccess.Unknown)
    val access: StateFlow<BoardAccess> = _access.asStateFlow()

    /**
     * The server was asked and could not be reached (or did not answer in time), and nothing is known yet: distinct from Unknown, which is "still asking".
     * Home then shows its "cannot reach the server" block with Try Again, and the shell shows its chrome instead of waiting. Cleared by any answer.
     */
    private val _unreachable = MutableStateFlow(false)
    val unreachable: StateFlow<Boolean> = _unreachable.asStateFlow()
    fun markUnreachable() { if (_access.value is BoardAccess.Unknown) _unreachable.value = true }

    /** Try Again: ask once more, and wait again for the answer. */
    suspend fun retry(context: Context) { _unreachable.value = false; refresh(context) }

    /** The credits chip in the Counsel header: balance and whether it is low, as board/today last said. */
    data class Chip(val balance: Int, val low: Boolean)
    private val _chip = MutableStateFlow<Chip?>(null)
    val chip: StateFlow<Chip?> = _chip.asStateFlow()
    fun setChip(balance: Int, low: Boolean) { _chip.value = Chip(balance, low) }

    /** REQ-101: the credit state, trial and paywall cards as the server last said (summary or credits); UNKNOWN until it sends them. */
    private val _view = MutableStateFlow(CreditView.UNKNOWN)
    val view: StateFlow<CreditView> = _view.asStateFlow()
    fun setView(v: CreditView) { _view.value = v; if (!v.wall) _wallFlag.value = false }
    /** REQ-118: the plan as the server returned it after a Play purchase. */
    fun setPlan(p: PlanView) { _view.value = _view.value.copy(plan = p) }

    /** REQ-118: opens the Plan screen (set by the app's root, which holds the navigation). */
    var openPlans: () -> Unit = {}

    /** REQ-103: a board route answered 402 `board_wall` (set by the HTTP layer); cleared when the server's credit_view says the wall is gone. */
    private val _wallFlag = MutableStateFlow(false)
    val wallFlag: StateFlow<Boolean> = _wallFlag.asStateFlow()
    fun markWall() { _wallFlag.value = true }

    /** REQ-106 A6: a deposit sheet is open on the wall; the wall stays up (and the sheet with it) until the user taps Done or closes. */
    private val _depositHold = MutableStateFlow(false)
    val depositHold: StateFlow<Boolean> = _depositHold.asStateFlow()
    fun holdWall(on: Boolean) { _depositHold.value = on }

    /** The web's counsel-page notice, as board/today last said (null: nothing to tell). */
    private val _notice = MutableStateFlow<AccountNotice?>(null)
    val notice: StateFlow<AccountNotice?> = _notice.asStateFlow()
    fun setNotice(n: AccountNotice?) { _notice.value = n }

    /**
     * The balance after a spend or a purchase, as the server reported it: the chip follows. A balance that went up is no longer low;
     * one that went down keeps the flag it had (the server's own flag arrives with board/today).
     */
    fun applyBalance(balance: Int) {
        val old = _chip.value
        _chip.value = Chip(balance, old?.low == true && balance <= old.balance)
        // REQ-103: the wall goes the moment the balance reaches the line (the server's own view follows on the next summary).
        val v = _view.value
        if ((v.wall || _wallFlag.value) && wallReleased(balance, v.wallBelow)) { _view.value = v.copy(wall = false); _wallFlag.value = false }
    }

    /** The day chosen on the Calendar (yyyy-MM-dd): the bar's Print prints it; null until a day is chosen (today then). */
    private val _chosen = MutableStateFlow<String?>(null)
    val chosen: StateFlow<String?> = _chosen.asStateFlow()
    fun choose(date: String?) { _chosen.value = date }

    private var seenToday: java.time.LocalDate? = null

    /** A new day: a chosen day that was the old today moves to the new one (a day picked on purpose stays). */
    fun rollover(today: java.time.LocalDate) {
        val prev = seenToday
        seenToday = today
        if (prev != null && prev != today && _chosen.value == BoardDates.api(prev)) _chosen.value = BoardDates.api(today)
    }

    /** Whether this run is known to be in the Counsel workspace (the chooser's answer, or the server's counsel-only). */
    private fun expectCounsel() = com.legumlex.client.feature.workspace.WorkspaceSession.mode.value == com.legumlex.client.feature.workspace.Mode.Counsel

    /** REQ-087 A6: the Counsel bell's badge, the server's unread count of the alerts. */
    private val _alertsUnread = MutableStateFlow(0)
    val alertsUnread: StateFlow<Int> = _alertsUnread.asStateFlow()
    fun setAlertsUnread(n: Int) { _alertsUnread.value = n.coerceAtLeast(0) }
    suspend fun refreshAlerts(context: Context) {
        val repo = BoardRepository(context)
        repo.alertsUnread().onSuccess { setAlertsUnread(it) }
        repo.today().onSuccess { setEye(it.needsEye.size) }
    }

    /** REQ-110: the cases that Need Your Eye (unattended), added to the bell's badge. */
    private val _eye = MutableStateFlow(0)
    val eye: StateFlow<Int> = _eye.asStateFlow()
    fun setEye(n: Int) { _eye.value = n.coerceAtLeast(0) }

    /** REQ-177: the Team button's count follows the Team as last read. */
    fun setTeamWaiting(n: Int) {
        val yes = _access.value as? BoardAccess.Yes ?: return
        if (yes.summary.teamWaiting != null) _access.value = BoardAccess.Yes(yes.summary.copy(teamWaiting = n))
    }

    fun clear() { com.legumlex.client.feature.team.counsel.TeamPhotos.clear(); _alertsUnread.value = 0; _eye.value = 0; _paused.value = false; _pausedMessage.value = null; _unreachable.value = false; _access.value = BoardAccess.Unknown; _chip.value = null; _notice.value = null; _view.value = CreditView.UNKNOWN; _wallFlag.value = false; _chosen.value = null; seenToday = null }

    fun set(summary: BoardSummary) { _unreachable.value = false; _access.value = BoardAccess.Yes(summary); _notice.value = summary.account; setView(summary.creditView) }

    /** The server refused the board (404 board_off, 403): hide it. */
    fun hide() { _unreachable.value = false; _access.value = BoardAccess.No }

    /**
     * Ask the server. A contact whose profile lists no board permission is not
     * asked at all (every other client). A server that cannot be reached leaves
     * what was known as it was.
     */
    suspend fun refresh(context: Context) {
        // In the Client Portal the board is not part of the workspace: nothing is asked.
        if (com.legumlex.client.feature.workspace.WorkspaceSession.mode.value == com.legumlex.client.feature.workspace.Mode.Portal) { hide(); return }
        if (!mayAskBoard(com.legumlex.client.feature.workspace.WorkspaceSession.mode.value, com.legumlex.client.data.auth.TokenStore(context.applicationContext).keptSide())) return
        val repo = BoardRepository(context)
        val first = repo.summary()
        // 403 `paused` is the server's own word for a paused workspace: nothing is retried or guessed, the paused screen shows.
        if (isPausedRefusal(first)) { markPaused(true, pausedMessageOf(first)); hide(); return }
        if (first.isSuccess) markPaused(false)
        var r = first
        val answers = mutableListOf(answerOf(first))
        // A known counsel is not turned away by one refusal: ask once more before believing it.
        if (needsRetry(expectCounsel(), answers[0])) { kotlinx.coroutines.delay(1_500); r = repo.summary(); answers += answerOf(r) }
        when (decideAccess(expectCounsel(), answers)) {
            Verdict.Yes -> r.onSuccess { set(it) }
            Verdict.No -> {
                // A person in the Counsel workspace whom the server now refuses gets "No workspace yet.", with the server's words.
                val wasCounsel = expectCounsel()
                // A paused account is shown the paused screen.
                if (wasCounsel && !com.legumlex.client.feature.workspace.isWorkspacePaused(com.legumlex.client.feature.workspace.WorkspaceSession.workspaces.value, com.legumlex.client.feature.workspace.Mode.Counsel)) {
                    val said = r.exceptionOrNull()?.apiError()?.message
                    com.legumlex.client.feature.workspace.WorkspaceSession.loseCounsel(com.legumlex.client.data.auth.TokenStore(context.applicationContext))
                    com.legumlex.client.feature.workspace.WorkspaceSession.say(said ?: com.legumlex.client.feature.workspace.GONE_NOTE)
                }
                hide()
            }
            // Not reached (not refused): what was known stays; with nothing known the attempt is recorded as failed, not left as "still asking".
            Verdict.Keep -> if (answers.last() == Answer.Failed) markUnreachable()
        }
    }

    private fun answerOf(r: Result<BoardSummary>): Answer = answerOfResult(r)
}

/** REQ-183: before the side is settled, a device kept on the Client Area does not ask: a Yes would open Counsel. */
fun mayAskBoard(mode: com.legumlex.client.feature.workspace.Mode, kept: String?): Boolean =
    !(mode == com.legumlex.client.feature.workspace.Mode.Unknown && kept == "client")

/** One server answer as the board's access rule reads it: fine, refused (404 or 403), or not answered at all. */
/** Whether the server refused with 403 `paused` (the Counsel workspace is paused while the person is engaged with the firm). */
fun isPausedRefusal(r: Result<*>): Boolean = r.exceptionOrNull()?.apiError()?.let { pausedRefusal(it.http, it.code) } == true

fun pausedMessageOf(r: Result<*>): String? = r.exceptionOrNull()?.apiError()?.message

fun pausedRefusal(http: Int?, code: String?): Boolean = http == 403 && code == "paused"

fun answerOfResult(r: Result<*>): Answer {
    if (r.isSuccess) return Answer.Ok
    val err = r.exceptionOrNull()?.apiError()
    return if (err?.http == 404 || err?.http == 403) Answer.Refused else Answer.Failed
}

enum class Answer { Ok, Refused, Failed }
enum class Verdict { Yes, No, Keep }

/** Whether a refusal is asked again before it is believed: only for an account known as counsel. */
fun needsRetry(expectCounsel: Boolean, first: Answer): Boolean = expectCounsel && first == Answer.Refused

/**
 * What the server's board/summary answers decide. Only a refusal (404 or 403) can decide No: a failure to reach the server
 * decides nothing. An account never known as counsel is refused on the first refusal; a remembered counsel only when the
 * retry refuses too (two refusals); an answer that is not a refusal (success or failure) after a first refusal rescues it.
 */
fun decideAccess(expectCounsel: Boolean, answers: List<Answer>): Verdict {
    val last = answers.lastOrNull() ?: return Verdict.Keep
    return when {
        last == Answer.Ok -> Verdict.Yes
        last == Answer.Failed -> Verdict.Keep
        expectCounsel && answers.size < 2 -> Verdict.Keep
        else -> Verdict.No
    }
}

/** The Counsel workspace is on when the server says so (board/summary `counsel`): a separate chrome and home. */
fun isCounsel(access: BoardAccess): Boolean = (access as? BoardAccess.Yes)?.summary?.counsel == true

/** The chrome is the Counsel's: the server said so, or it did last time and has not yet answered this time. */
fun counselChrome(access: BoardAccess, expectCounsel: Boolean): Boolean =
    isCounsel(access) || (access is BoardAccess.Unknown && expectCounsel)

/** Nothing is known yet (no answer, nothing remembered): neutral chrome, no client label. */
fun workspaceUnknown(access: BoardAccess, expectCounsel: Boolean): Boolean =
    access is BoardAccess.Unknown && !expectCounsel

/** The chrome for this run: the chooser's answer first; without one, the server's board answer decides. */
fun counselChromeFor(access: BoardAccess, mode: com.legumlex.client.feature.workspace.Mode): Boolean = when (mode) {
    com.legumlex.client.feature.workspace.Mode.Portal -> false
    com.legumlex.client.feature.workspace.Mode.Counsel -> counselChrome(access, true)
    com.legumlex.client.feature.workspace.Mode.Unknown -> counselChrome(access, false)
}

/** Neutral chrome only while nothing is known: no choice made and no board answer yet. */
fun workspaceUnknownFor(access: BoardAccess, mode: com.legumlex.client.feature.workspace.Mode): Boolean =
    mode == com.legumlex.client.feature.workspace.Mode.Unknown && workspaceUnknown(access, false)

/** What Home's wait for the board's answer shows: the spinner while asking, the error block once the server could not be reached, nothing once something is known. */
enum class BoardWait { Asking, Unreachable, Known }

fun boardWait(access: BoardAccess, unreachable: Boolean): BoardWait = when {
    access !is BoardAccess.Unknown -> BoardWait.Known
    unreachable -> BoardWait.Unreachable
    else -> BoardWait.Asking
}

/** How long Home waits for the board's answer before saying the server could not be reached. */
const val BOARD_WAIT_MS = 10_000L

/** Whether the app asks again on coming back to the front: after a refusal, and after the server could not be reached (not while still asking). */
fun reaskOnResume(access: BoardAccess, unreachable: Boolean): Boolean = access is BoardAccess.No || (access is BoardAccess.Unknown && unreachable)
