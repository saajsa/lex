package com.legumlex.client.feature.team.counsel

import com.legumlex.client.data.team.Application
import com.legumlex.client.data.team.Line
import com.legumlex.client.data.team.Resignation
import com.legumlex.client.data.team.TeamPerson
import com.legumlex.client.data.team.TeamView
import com.legumlex.client.feature.board.BoardDates
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

// What the counsel's Team screens say (mock 6, screens 1 to 14). Server sentences are shown as they are.

private val SHORT = DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH)
private val LONG = DateTimeFormatter.ofPattern("d MMMM", Locale.ENGLISH)
private val FULL = DateTimeFormatter.ofPattern("EEE d MMM yyyy", Locale.ENGLISH)
private val SINCE = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH)

private fun fmt(s: String?, f: DateTimeFormatter) = BoardDates.parse(s)?.format(f).orEmpty()
fun shortDay(s: String?) = fmt(s, SHORT)
fun longDay(s: String?) = fmt(s, LONG)
fun fullDay(s: String?) = fmt(s, FULL)
fun sinceLine(s: String?) = "Since ${fmt(s, SINCE)}"
fun firstName(name: String) = name.trim().substringBefore(' ')

fun applicationLine(a: Application): String =
    if (a.anotherRole) "Asks to serve as ${a.asksForName}" else "Applies as ${a.asksForName}, until ${shortDay(a.openUntil)}"

/** Resignations that want an answer now (the "Waits For You" rows). */
fun waitingResignations(t: TeamView) = t.resignations.filter { !it.accepted && !it.over }
/** Accepted, or the last day is over: the "Taking Leave" rows. */
fun takingLeave(t: TeamView) = t.resignations.filter { it.accepted || it.over }

fun resignationLine(r: Resignation): String = when {
    r.accepted -> "Accepted, until ${longDay(r.lastDay)}"
    r.over -> "Served until ${longDay(r.lastDay)}. Awaits your acceptance"
    else -> "Has given a resignation"
}

fun openedLine(openedAt: String?, today: LocalDate): String {
    val d = BoardDates.parse(openedAt) ?: return "Not opened yet"
    return when (d) {
        today -> "Opened today"
        today.minusDays(1) -> "Opened yesterday"
        else -> "Opened ${d.format(SHORT)}"
    }
}

fun personLine(p: TeamPerson, today: LocalDate): String = when (p.state) {
    "access_closed" -> "Access To Cases Closed"
    "no_place" -> "No place at the moment"
    "rest" -> "Access At Rest"
    else -> openedLine(p.openedAt, today)
}

fun resignationOf(t: TeamView, member: Int) = t.resignations.firstOrNull { it.person.member == member }

/** Photo tiles when all is well; plain rows that say each person's state otherwise (screen 11). */
fun peopleAsGrid(t: TeamView) = t.state == "open" && t.people.all { it.state == "open" }

fun noTeamYet(t: TeamView) = t.applications.isEmpty() && t.resignations.isEmpty() && t.people.isEmpty()

fun stateTitle(t: TeamView): String? = if (t.state == "reading") "Your Plan Has Ended" else null

/** A 409 means the screen is no longer what is written (or the places moved): the Team is read again. */
fun reloadAfter(http: Int?) = http == 409

/** The resignation screen's choices, as the server allows them. */
fun resignationChoices(r: Resignation): List<String> = listOfNotNull(
    "accept".takeIf { r.canAccept }, "speak".takeIf { r.canSpeak }, "later".takeIf { r.canLater },
)

/** What the counsel asked, while the person has not answered; null when nothing is out. */
fun askedLine(r: Resignation): Pair<String, String>? = when (r.answer) {
    "later" -> "You Asked For ${longDay(r.laterDay)}" to "${firstName(r.person.name)} has not answered yet."
    "speak" -> "You Asked To Speak First" to "${firstName(r.person.name)} has been told."
    else -> null
}

fun yesNo(b: Boolean) = if (b) "Yes" else "No"
/** A ten digit number in two halves, as the mock-up writes it; anything else as the server sent it. */
fun mobileLine(mobile: String, confirmed: Boolean): String {
    val m = if (mobile.length == 10 && mobile.all(Char::isDigit)) mobile.take(5) + " " + mobile.drop(5) else mobile
    return if (confirmed) m else "$m, Not Confirmed"
}

/** One entry of the resume's thread: the date column ([year], [month]) and the line under the place. */
data class Span(val year: String, val month: String?, val until: String, val current: Boolean)

private val YEAR = Regex("""\b(19|20)\d\d\b""")
private val MONTH = Regex("""\b(jan|feb|mar|apr|may|jun|jul|aug|sep|oct|nov|dec)[a-z]*""", RegexOption.IGNORE_CASE)

/** From and to are the person's own words ("Jun 2024", "Present"). Work is dated by its start, study by its end. */
fun span(l: Line): Span {
    val study = l.kind == "study"
    val dated = if (study) l.to.ifBlank { l.from } else l.from.ifBlank { l.to }
    val current = !study && l.to.trim().equals("present", ignoreCase = true)
    val until = when {
        study -> listOf(l.from, l.to).filter { it.isNotBlank() }.joinToString(" To ")
        l.to.isNotBlank() -> "To ${l.to.trim()}"
        else -> ""
    }
    return Span(YEAR.find(dated)?.value ?: "-", if (study) null else MONTH.find(dated)?.groupValues?.get(1)?.uppercase(), until, current)
}

/** "Answer By 14 Jan". */
fun answerBy(openUntil: String): String = "Answer By ${BoardDates.parse(openUntil.take(10))?.let { "${it.dayOfMonth} ${it.month.getDisplayName(java.time.format.TextStyle.SHORT, java.util.Locale.ENGLISH)}" } ?: openUntil}"
