package com.legumlex.client.ui.components

import com.legumlex.client.data.auth.Door
import com.legumlex.client.data.auth.parseDoor
import com.legumlex.client.data.team.parseMe
import com.legumlex.client.data.team.parseWorkspace
import com.legumlex.client.feature.auth.officeToLand
import com.legumlex.client.feature.profile.PersonAccount
import com.legumlex.client.feature.profile.hiddenAccountSide
import com.legumlex.client.feature.profile.offeredAccounts
import com.legumlex.client.feature.workspace.Mode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** REQ-184: which cards, in what order, with which button. */
class WorkspaceCardsTest {
    private fun office(state: String, open: Boolean, vararg more: Pair<String, Any?>) = mapOf(
        "member" to 5, "client_id" to 9, "counsel" to "Asha Example", "role_name" to "Junior Associate", "state" to state, "open" to open, *more,
    )
    private fun card(state: String, open: Boolean, vararg more: Pair<String, Any?>) = officeCard(parseWorkspace(office(state, open, *more)))

    @Test fun an_open_office_says_what_is_seen() {
        val c = card("open", true, "since" to "2026-12-12", "sees" to mapOf("cases" to true, "list" to true, "orders" to false))
        assertEquals(listOf("Cases and cause list", "Calendar and alerts", "View only"), c.ticks)
        assertEquals("Since 12 December 2026", c.line)
        assertEquals("Open Office", c.button); assertTrue(c.enabled)
        assertEquals("Cases and orders", card("open", true, "sees" to mapOf("orders" to true)).ticks[0])
        assertEquals("Open until 2 January 2027", card("reading", true, "read_until" to "2027-01-02 10:00:00").line)
        assertEquals("Until 2 January 2027", card("open", true, "last_day" to "2027-01-02").line)
    }

    @Test fun applied_waits_and_can_be_withdrawn() {
        val c = card("applied", false, "applied_at" to "2027-01-02", "can" to mapOf("withdraw" to true))
        assertFalse(c.enabled); assertEquals("Waiting For The Counsel", c.button); assertEquals("Withdraw Application", c.link)
        assertEquals("Sent on 2 January 2027", c.ticks[0])
    }

    @Test fun a_shut_office_shows_the_servers_reason_and_is_not_pressable() {
        val c = card("closed", false, "say" to "The plan has ended.")
        assertEquals("The plan has ended.", c.note); assertEquals("Not Open", c.button); assertFalse(c.enabled); assertNull(c.link)
        assertEquals("Awaiting Acceptance", card("awaiting_acceptance", false).button)
    }

    @Test fun a_figure_not_sent_is_left_out() {
        val c = personalCard("Rahul", null, null)
        assertEquals("", c.figure); assertEquals("", c.line)
        assertEquals("1 case in your diary", personalCard("Rahul", 0, 1).line)
        assertEquals(14, parseMe(mapOf("own" to mapOf("name" to "R", "listed_today" to 3, "cases" to 14))).own?.cases)
        assertNull(parseMe(mapOf("own" to null)).own)
    }

    @Test fun opening_a_workspace_offers_only_what_the_server_allows() {
        assertEquals(listOf("open", "join"), offerCards(true, true).map { it.key })
        assertEquals(listOf("join"), offerCards(false, true).map { it.key })
    }

    private val choose = parseDoor(mapOf("role" to "choose", "ticket" to "t", "choices" to listOf(
        mapOf("to" to "client", "name" to "Personal Workspace", "person" to "Manpreet", "own" to mapOf("name" to "Manpreet", "listed_today" to 3, "cases" to 14)),
        mapOf("to" to "workspace", "name" to "Office Of", "person" to "Jaspal", "offices" to listOf(office("open", true), office("closed", false))),
    ))) as Door.Choose

    @Test fun two_people_get_the_own_card_first_then_each_open_office() {
        val cards = doorCards(choose.choices, "counsel")
        assertEquals(listOf("client", "workspace:9"), cards.map { it.key })
        assertEquals("For Jaspal", cards[1].under)
    }

    @Test fun the_client_area_is_never_a_card_at_the_counsel_door() {
        val both = parseDoor(mapOf("role" to "choose", "choices" to listOf(
            mapOf("to" to "client", "name" to "Client Area", "own" to null), mapOf("to" to "workspace", "name" to "Office Of", "person" to "J")))) as Door.Choose
        assertEquals(listOf("workspace"), doorCards(both.choices, "counsel").map { it.key })
        assertEquals("Open", doorCards(both.choices, "counsel")[0].button)
    }

    @Test fun the_tapped_office_is_landed_in_unless_the_mobile_is_due() {
        assertEquals(9, officeToLand(Door.Associate(null), 9))
        assertEquals(4, officeToLand(Door.Associate(4), null))
        assertNull(officeToLand(Door.Associate(null, confirmMobile = true), 9))
    }

    @Test fun an_associate_in_no_office_is_offered_both_ways() {
        assertEquals("No workspace yet.", choiceWords(own = false, none = true).first)
        assertEquals("Choose an office.", choiceWords(own = false, none = false).first)
        assertEquals("Choose a workspace.", choiceWords(own = true, none = false).first)
    }

    @Test fun a_suspended_counsel_who_shares_a_phone_still_has_a_card() {
        val both = parseDoor(mapOf("role" to "choose", "choices" to listOf(mapOf("to" to "client", "name" to "Personal Workspace", "person" to "M", "own" to null)))) as Door.Choose
        assertEquals(listOf("client"), doorCards(both.choices, "counsel").map { it.key })
    }

    @Test fun switch_account_offers_only_the_side_that_is_open() {
        fun a(id: Int, side: String, current: Boolean = false) = PersonAccount(id, "", "", current, side)
        val all = listOf(a(1, "client", true), a(2, "counsel"), a(3, "both"), a(4, ""))
        assertEquals(listOf(1, 3, 4), offeredAccounts(all, Mode.Portal).map { it.id })
        assertEquals(listOf(1, 2, 3, 4), offeredAccounts(all, Mode.Counsel).map { it.id })
    }

    @Test fun an_alert_for_a_hidden_account_is_said_with_its_side() {
        val all = listOf(PersonAccount(1, "", "", true, "client"), PersonAccount(2, "", "", false, "counsel"))
        assertEquals("counsel", hiddenAccountSide("2", all, Mode.Portal))
        assertNull(hiddenAccountSide("2", all, Mode.Counsel)); assertNull(hiddenAccountSide("9", all, Mode.Portal)); assertNull(hiddenAccountSide("2", all, Mode.Unknown))
    }
}
