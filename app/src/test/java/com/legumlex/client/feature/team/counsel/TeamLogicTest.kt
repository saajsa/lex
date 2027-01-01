package com.legumlex.client.feature.team.counsel

import com.legumlex.client.data.team.parseTeam
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.time.LocalDate

class TeamLogicTest {
    private val today = LocalDate.parse("2027-01-01")
    private fun person(member: Int, name: String = "Harleen Sidhu") = mapOf("member" to member, "person" to member, "name" to name, "role_name" to "Junior Associate")
    private fun resignation(member: Int, over: Boolean, accepted: Boolean, answer: String? = null) = person(member, "Navneet Brar") + mapOf(
        "last_day" to "2027-01-20", "over" to over, "accepted" to accepted, "answer" to answer, "later_day" to "2027-01-31",
        "can" to mapOf("accept" to !accepted, "speak" to (answer == null && !over), "later" to (answer == null && !over)),
    )
    private fun team(state: String = "open", apps: List<Map<String, Any?>> = emptyList(), res: List<Map<String, Any?>> = emptyList(), people: List<Map<String, Any?>> = emptyList()) =
        parseTeam(mapOf("state" to state, "applications" to apps, "resignations" to res, "people" to people))

    @Test fun waitingAndTakingLeaveAreApart() {
        val t = team(res = listOf(resignation(1, false, false), resignation(2, true, false), resignation(3, false, true)))
        assertEquals(listOf(1), waitingResignations(t).map { it.person.member })
        assertEquals(listOf(2, 3), takingLeave(t).map { it.person.member })
        assertEquals("Has given a resignation", resignationLine(t.resignations[0]))
        assertEquals("Served until 20 January. Awaits your acceptance", resignationLine(t.resignations[1]))
        assertEquals("Accepted, until 20 January", resignationLine(t.resignations[2]))
    }

    @Test fun applicationLines() {
        val a = person(1) + mapOf("asks_for_name" to "Junior Associate", "open_until" to "2027-01-14")
        val t = team(apps = listOf(a, a + ("another_role" to true)))
        assertEquals("Applies as Junior Associate, until 14 Jan", applicationLine(t.applications[0]))
        assertEquals("Asks to serve as Junior Associate", applicationLine(t.applications[1]))
    }

    @Test fun eachStateOfAPersonInPlainWords() {
        fun line(state: String, opened: String? = null) = personLine(team(people = listOf(person(1) + mapOf("state" to state, "opened_at" to opened))).people[0], today)
        assertEquals("Not opened yet", line("open"))
        assertEquals("Opened today", line("open", "2027-01-01 09:00:00"))
        assertEquals("Opened yesterday", line("open", "2026-12-31 09:00:00"))
        assertEquals("Access To Cases Closed", line("access_closed"))
        assertEquals("No place at the moment", line("no_place"))
        assertEquals("Access At Rest", line("rest"))
    }

    @Test fun tilesOnlyWhenAllIsWell() {
        val open = person(1) + ("state" to "open")
        assertTrue(peopleAsGrid(team(people = listOf(open))))
        assertFalse(peopleAsGrid(team("reading", people = listOf(open))))
        assertFalse(peopleAsGrid(team(people = listOf(open, person(2) + ("state" to "rest")))))
        assertTrue(noTeamYet(team()))
        assertEquals("Your Plan Has Ended", stateTitle(team("reading")))
        assertEquals(null, stateTitle(team("closed")))
    }

    @Test fun resignationChoicesAreTheServers() {
        fun r(over: Boolean, accepted: Boolean, answer: String? = null) = team(res = listOf(resignation(1, over, accepted, answer))).resignations[0]
        assertEquals(listOf("accept", "speak", "later"), resignationChoices(r(false, false)))
        assertEquals(listOf("accept"), resignationChoices(r(false, false, "later")))
        assertEquals(emptyList<String>(), resignationChoices(r(true, true)))
        assertEquals("You Asked For 31 January" to "Navneet has not answered yet.", askedLine(r(false, false, "later")))
        assertEquals(null, askedLine(r(false, false)))
    }

    @Test fun aMobileIsGrouped() {
        assertEquals("90000 00104", mobileLine("9000000104", true))
        assertEquals("+919000000104, Not Confirmed", mobileLine("+919000000104", false))
    }

    @Test fun aConflictReadsTheTeamAgain() {
        assertTrue(reloadAfter(409))
        assertFalse(reloadAfter(422)); assertFalse(reloadAfter(null))
    }

    /** No price, nothing to buy, no pointer to the website, and the words the owner ruled out. */
    @Test fun noPriceAndNoForbiddenWords() {
        val dir = File("src/main/java/com/legumlex/client/feature/team/counsel")
        val words = dir.listFiles()!!.flatMap { f -> Regex("\"(?:[^\"\\\\]|\\\\.)*\"").findAll(f.readText()).map { it.value }.toList() }
        assertTrue(words.isNotEmpty())
        val banned = Regex("₹|\\bprice|\\bbuy\\b|website|legumlex\\.com|declined|removed|\\bverified|—|id card", RegexOption.IGNORE_CASE)
        assertEquals(emptyList<String>(), words.filter { banned.containsMatchIn(it) })
    }
}
