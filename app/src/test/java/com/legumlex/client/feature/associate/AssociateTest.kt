package com.legumlex.client.feature.associate

import com.legumlex.client.data.team.Bearer
import com.legumlex.client.data.team.Sees
import com.legumlex.client.data.team.bearerFor
import com.legumlex.client.data.team.isNotOpen
import com.legumlex.client.data.team.parseJoin
import com.legumlex.client.data.team.parseMe
import com.legumlex.client.data.team.parseTeamWaiting
import com.legumlex.client.feature.board.RangeDay
import com.legumlex.client.feature.board.parseCase
import com.legumlex.client.ui.navigation.Route
import com.legumlex.client.ui.navigation.showAppFooter
import com.legumlex.client.ui.navigation.showAppHeader
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AssociateTest {
    @Test fun anAssociatesTokenNeverGoesToAClientRoute() {
        for (path in listOf("profile", "team", "team/accept", "dashboard/stats", "push/beams_token", "board/summary", "logout"))
            assertEquals(path, Bearer.None, bearerFor(path, hasW = false, contact = false, associate = true))
        assertEquals(Bearer.Associate, bearerFor("associate/me", false, contact = false, associate = true))
        assertEquals(Bearer.Associate, bearerFor("board/cases/4", true, contact = false, associate = true))
        // A counsel who serves elsewhere uses their own.
        assertEquals(Bearer.Contact, bearerFor("associate/me", false, contact = true, associate = true))
        assertEquals(Bearer.Contact, bearerFor("board/day", true, contact = true, associate = false))
        assertEquals(Bearer.None, bearerFor("associate/me", false, contact = false, associate = false))
    }

    @Test fun joinLinksAreReadAndNothingElse() {
        assertEquals("ab12_-Z", joinKey("https://www.legumlex.com/team/member/join/ab12_-Z"))
        assertEquals("k9", joinKey("Join me: https://lex.dvl.to/team/member/join/k9?x=1"))
        assertNull(joinKey("https://www.legumlex.com/team/member"))
        assertNull(joinKey("k9"))
        assertNull(joinKey(null))
    }

    @Test fun tabsFollowTheRights() {
        assertEquals(listOf(Tab.Home, Tab.Calendar, Tab.Alerts, Tab.Profile), tabsFor(Sees(cases = true, list = false, orders = false)))
        assertEquals(listOf(Tab.Home, Tab.Profile), tabsFor(Sees(cases = false, list = true, orders = true)))
        assertEquals(listOf(Tab.Home, Tab.Profile), tabsFor(null))
    }

    @Test fun workspacesSayTheirState() {
        val me = parseMe(mapOf("workspaces" to listOf(
            mapOf("member" to 1.0, "client_id" to 1237603.0, "counsel" to "A", "role_name" to "Clerk / Paralegal", "state" to "open", "open" to true, "last_day" to "2027-01-20", "sees" to mapOf("cases" to true)),
            mapOf("state" to "applied", "asked_name" to "Junior Associate", "open" to false),
            mapOf("state" to "closed", "open" to false, "say" to "Access is closed."),
        )))
        assertEquals("Clerk / Paralegal, until 20 January 2027", workspaceLine(me.workspaces[0]))
        assertEquals(1237603, me.workspaces[0].clientId)
        assertEquals("Applied as Junior Associate", workspaceLine(me.workspaces[1]))
        assertEquals("Access is closed.", workspaceLine(me.workspaces[2]))
        assertNull(me.person)
    }

    @Test fun stepsAreTheServers() {
        val v = parseJoin(mapOf("steps" to listOf("role", "email", "send"), "step" to "email", "number" to 2.0, "holder" to mapOf("name" to "C", "client_id" to 5.0), "form" to mapOf("seconds" to 600.0)))
        assertEquals(listOf("role", "email", "send"), v.steps)
        assertEquals("email", v.step)
        assertNull(v.personId)
    }

    @Test fun hearingsAheadAreCountedOnTheFirstDay() {
        fun case(id: Int) = parseCase(mapOf("id" to id.toDouble()))
        val today = LocalDate.of(2027, 1, 1)
        val a = ahead(listOf(RangeDay("2027-01-12", listOf(case(3))), RangeDay("2027-01-04", listOf(case(1), case(2)))), today)!!
        assertEquals(2, a.count)
        assertEquals(listOf(1, 2, 3), a.next.map { it.id })
        assertEquals("hearings on Monday", hearingsLine(a, today))
        assertNull(ahead(listOf(RangeDay("2026-12-30", listOf(case(1)))), today))
    }

    @Test fun refusalsAndTheTeamButton() {
        assertTrue(isNotOpen("not_open") && isNotOpen("rest_place"))
        assertFalse(isNotOpen("no_right") || isNotOpen(null))
        assertEquals(2, parseTeamWaiting(mapOf("on" to true, "waiting" to 2.0)))
        assertNull(parseTeamWaiting(null))
    }

    @Test fun theAssociatePagesDrawTheirOwnChrome() {
        assertFalse(showAppHeader(Route.Associate.path))
        assertFalse(showAppFooter(Route.Associate.path))
    }

    @Test fun experienceLinesAreSentAsPhpReadsThem() {
        val f = aboutFields("a", "c", "x", "y", "z", listOf(com.legumlex.client.data.team.Line("w", "h", "f", "t")))
        assertEquals("w", f["lines[0][what]"])
        assertEquals("t", f["lines[0][to]"])
    }
}
