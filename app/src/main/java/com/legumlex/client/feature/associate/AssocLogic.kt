package com.legumlex.client.feature.associate

import com.legumlex.client.data.team.Sees
import com.legumlex.client.data.team.Workspace
import com.legumlex.client.feature.board.BoardCase
import com.legumlex.client.feature.board.BoardDates
import com.legumlex.client.feature.board.RangeDay
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale

// The plain rules of the associate's screens, apart from the drawing.

private val JoinLink = Regex("""/team/(?:member/)?join/([A-Za-z0-9_-]+)""")

/** The key of a join link (pasted, scanned or opened), else null. */
fun joinKey(text: String?): String? = text?.let { JoinLink.find(it)?.groupValues?.get(1) }

/** An edited field keeps the person's words; an untouched one takes the server's new value. */
fun <T> kept(now: T, was: T, server: T): T = if (now == was) server else now

/** A team push waits while it names another account of this phone (the account switcher is offered first). */
fun teamPushWaits(to: String?, marked: Boolean, account: String): Boolean =
    if (to.isNullOrBlank()) marked else !com.legumlex.client.feature.workspace.alertForAccount(to, account)

/** Whether the counsel has taken something away since the tabs were last drawn. */
fun lostRight(was: Sees?, now: Sees): Boolean = was != null && ((was.cases && !now.cases) || (was.list && !now.list) || (was.orders && !now.orders))

/** Whether a failed reading of a workspace's summary puts the person back on the list. */
fun leavesOnFailure(http: Int?, opening: Boolean): Boolean = opening || http == 403 || http == 404

/** Continue Without It: only at `confirm_mobile`, and only when the server says the code may wait (it could not be sent). */
fun mayGoWithout(askMobile: Boolean, code: com.legumlex.client.data.team.Code?): Boolean = askMobile && code?.mayWait == true

/** The tabs of a workspace's bar, from the server's `team.sees`: home and profile always. */
enum class Tab { Home, Calendar, Alerts, Profile }

fun tabsFor(sees: Sees?): List<Tab> = listOfNotNull(Tab.Home, Tab.Calendar.takeIf { sees?.cases == true }, Tab.Alerts.takeIf { sees?.cases == true }, Tab.Profile)

/** "Junior Associate, until 20 January", "Applied as Junior Associate", or the server's sentence where it is not open. */
fun workspaceLine(w: Workspace): String = when {
    w.state == "applied" -> "Applied as ${w.askedName ?: w.roleName}"
    w.state == "awaiting_acceptance" -> w.say.ifBlank { "Awaiting Acceptance" }
    !w.open -> w.say.ifBlank { w.why }
    w.lastDay != null -> "${w.roleName}, until ${dayWords(w.lastDay)}"
    else -> w.roleName
}

/** "20 January 2027"; the text as it is when it is no date. */
fun dayWords(iso: String?): String = BoardDates.parse(iso?.take(10))?.let { "${it.dayOfMonth} ${it.month.getDisplayName(TextStyle.FULL, Locale.ENGLISH)} ${it.year}" } ?: iso.orEmpty()

/** "Mar 2024". */
fun monthWords(iso: String?): String = BoardDates.parse(iso?.take(10))?.let { "${it.month.getDisplayName(TextStyle.SHORT, Locale.ENGLISH)} ${it.year}" } ?: iso.orEmpty()

/** "Sun 31 Jan 2027". */
fun shortDay(iso: String?): String = BoardDates.parse(iso?.take(10))?.let {
    "${it.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.ENGLISH)} ${it.dayOfMonth} ${it.month.getDisplayName(TextStyle.SHORT, Locale.ENGLISH)} ${it.year}"
} ?: iso.orEmpty()

/** The next cases listed from [today], one line each, and how many are listed on the first such day. */
data class Ahead(val date: LocalDate, val count: Int, val next: List<BoardCase>)

fun ahead(days: List<RangeDay>, today: LocalDate, most: Int = 4): Ahead? {
    val listed = days.mapNotNull { d -> BoardDates.parse(d.date)?.takeIf { !it.isBefore(today) && d.items.isNotEmpty() }?.let { it to d.items } }.sortedBy { it.first }
    val first = listed.firstOrNull() ?: return null
    return Ahead(first.first, first.second.size, listed.flatMap { it.second }.distinctBy { it.id }.take(most))
}

fun hearingsLine(a: Ahead, today: LocalDate): String {
    val day = when (a.date) {
        today -> "today"
        today.plusDays(1) -> "tomorrow"
        else -> "on " + a.date.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.ENGLISH)
    }
    return (if (a.count == 1) "hearing " else "hearings ") + day
}
