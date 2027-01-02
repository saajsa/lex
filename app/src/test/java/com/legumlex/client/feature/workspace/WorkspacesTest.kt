package com.legumlex.client.feature.workspace

import com.legumlex.client.data.api.jsonObject
import com.legumlex.client.feature.board.BoardAccess
import com.legumlex.client.feature.board.counselChromeFor
import com.legumlex.client.feature.board.workspaceUnknownFor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import com.legumlex.client.feature.workspace.LinkHold
import com.legumlex.client.feature.workspace.linkHold
import org.junit.Test

class WorkspacesTest {
    private val both = mapOf(
        "choose" to true, "counsel_only" to false,
        "items" to listOf(
            mapOf("kind" to "counsel", "label" to "Counsel", "status" to "active", "enter" to true, "note" to "", "can_add" to false, "can_remove" to true),
            mapOf("kind" to "portal", "label" to "Client Portal", "status" to "active", "enter" to true, "note" to "", "can_add" to false, "can_remove" to false),
        ),
    )

    @Test fun the_servers_list_is_read_as_it_comes() {
        val w = parseWorkspaceList(both)
        assertTrue(w.choose); assertFalse(w.counselOnly)
        assertEquals("Counsel", w.counsel?.label)
        assertTrue(w.counsel!!.canRemove)
        assertEquals("Client Portal", w.portal?.label)
        assertFalse(w.portal!!.canRemove)
    }

    @Test fun a_missing_answer_holds_nothing_and_asks_nothing() {
        val w = parseWorkspaceList(null)
        assertTrue(w.items.isEmpty()); assertFalse(w.choose)
        assertNull(w.counsel)
    }

    @Test fun a_pending_counsel_cannot_be_entered() {
        val w = parseWorkspaceList(mapOf("choose" to false, "items" to listOf(
            mapOf("kind" to "counsel", "label" to "Counsel", "status" to "pending", "enter" to false, "note" to "With the firm"))))
        assertFalse(w.counsel!!.enter)
        assertEquals("With the firm", w.counsel!!.note)
    }

    @Test fun the_chosen_portal_never_wears_the_counsel_chrome() {
        assertFalse(counselChromeFor(BoardAccess.Unknown, Mode.Portal))
    }

    @Test fun the_chosen_counsel_wears_it_before_the_server_answers() {
        assertTrue(counselChromeFor(BoardAccess.Unknown, Mode.Counsel))
        assertFalse(counselChromeFor(BoardAccess.No, Mode.Counsel))
    }

    @Test fun nothing_chosen_leaves_the_server_to_decide_and_stays_neutral_until_it_does() {
        assertFalse(counselChromeFor(BoardAccess.Unknown, Mode.Unknown))
        assertTrue(workspaceUnknownFor(BoardAccess.Unknown, Mode.Unknown))
        assertFalse(workspaceUnknownFor(BoardAccess.Unknown, Mode.Counsel))
        assertFalse(workspaceUnknownFor(BoardAccess.Unknown, Mode.Portal))
    }


    private fun ws(counselEnter: Boolean?, note: String = "") = Workspaces(
        listOfNotNull(
            counselEnter?.let { WorkspaceItem("counsel", "Counsel", if (it) "active" else "removed", it, note, false, it) },
            WorkspaceItem("portal", "Client Portal", "active", true, "", false, false),
        ), choose = counselEnter == true, counselOnly = false)

    @Test fun a_counsel_workspace_that_goes_makes_a_counsel_leave_it_with_a_note() {
        val c = workspaceChange(ws(true), ws(false), Mode.Counsel) as WorkspaceChange.CounselGone
        assertTrue(c.leaveCounsel); assertEquals(GONE_NOTE, c.note)
    }

    @Test fun the_servers_note_is_used_when_it_gives_one() {
        val c = workspaceChange(ws(true), ws(false, "Suspended by the firm."), Mode.Counsel) as WorkspaceChange.CounselGone
        assertEquals("Suspended by the firm.", c.note)
    }

    @Test fun a_person_in_the_portal_is_only_told_when_counsel_goes() {
        val c = workspaceChange(ws(true), ws(null), Mode.Portal) as WorkspaceChange.CounselGone
        assertFalse(c.leaveCounsel)
    }

    @Test fun a_counsel_workspace_that_appears_is_a_note_and_nothing_swaps() {
        val c = workspaceChange(ws(null), ws(true), Mode.Portal)
        assertEquals(WorkspaceChange.CounselAdded(ADDED_NOTE), c)
    }

    @Test fun no_change_and_no_earlier_list_say_nothing() {
        assertEquals(WorkspaceChange.None, workspaceChange(ws(true), ws(true), Mode.Counsel))
        assertEquals(WorkspaceChange.None, workspaceChange(null, ws(true), Mode.Counsel))
    }

    // REQ-085: the server's status_label is what shows; the known words stand in for an older answer; unknown is never entered.
    private fun one(status: String, label: String?, enter: Boolean) = parseWorkspaceList(mapOf("items" to listOf(
        mapOf("kind" to "counsel", "label" to "Counsel", "status" to status, "enter" to enter) + (if (label != null) mapOf("status_label" to label) else emptyMap()),
    ))).counsel!!

    @Test fun the_status_shows_the_servers_label() {
        assertEquals("With Our Reviewers", one("pending", "With Our Reviewers", true).statusText)
        assertEquals("Suspended By The Firm", one("firm_suspended", " Suspended By The Firm ", true).statusText)
        assertEquals("Needs A Correction", one("rejected", null, false).statusText)
        assertEquals("Paused While You Work With The Firm", one("suspended", "", false).statusText)
        assertEquals("Not Available", one("archived", null, true).statusText)
        assertEquals("Archived", one("archived", "Archived", true).statusText)
    }

    @Test fun firm_suspended_follows_the_server_and_an_unknown_status_is_never_entered() {
        assertTrue(one("firm_suspended", "Suspended By The Firm", true).enterable)
        assertFalse(one("firm_suspended", "Suspended By The Firm", false).enterable)
        assertFalse(one("archived", "Archived", true).enterable)
        assertFalse(one("suspended", null, true).enterable)
        assertTrue(one("pending", null, true).enterable)
    }

    @Test fun an_unknown_status_drops_the_counsel_push_and_reads_as_gone() {
        val odd = Workspaces(listOf(one("archived", null, true), WorkspaceItem("portal", "Client Portal", "active", true, "", false, false)), choose = true, counselOnly = false)
        assertEquals(PushRoute.Drop, workspaceForPush("counsel", odd, Mode.Portal))
        assertTrue(workspaceChange(parseWorkspaceList(both), odd, Mode.Portal) is WorkspaceChange.CounselGone)
    }

}

class PushRouteTest {
    private fun held(counsel: Boolean, portal: Boolean) = Workspaces(listOfNotNull(
        if (counsel) WorkspaceItem("counsel", "Counsel", "active", true, "", false, true) else null,
        if (portal) WorkspaceItem("portal", "Client Portal", "active", true, "", false, false) else null), counsel && portal, counsel && !portal)

    @Test fun a_push_without_a_workspace_changes_nothing() {
        assertEquals(PushRoute.Stay, workspaceForPush(null, held(true, true), Mode.Counsel))
        assertEquals(PushRoute.Stay, workspaceForPush("", null, Mode.Unknown))
    }

    @Test fun a_push_for_a_workspace_not_held_is_dropped() {
        assertEquals(PushRoute.Drop, workspaceForPush("counsel", held(false, true), Mode.Portal))
        assertEquals(PushRoute.Drop, workspaceForPush("client", held(true, false), Mode.Counsel))
    }

    @Test fun a_push_for_where_the_app_already_is_stays() {
        assertEquals(PushRoute.Stay, workspaceForPush("counsel", held(true, true), Mode.Counsel))
        assertEquals(PushRoute.Stay, workspaceForPush("client", held(true, true), Mode.Portal))
    }

    @Test fun a_push_for_the_other_workspace_opens_it_with_a_note() {
        assertEquals(PushRoute.Open(Mode.Portal, true), workspaceForPush("client", held(true, true), Mode.Counsel))
        assertEquals(PushRoute.Open(Mode.Counsel, true), workspaceForPush("counsel", held(true, true), Mode.Portal))
    }

    @Test fun at_a_cold_start_the_push_decides_without_a_note() {
        assertEquals(PushRoute.Open(Mode.Counsel, false), workspaceForPush("counsel", held(true, true), Mode.Unknown))
        // Before the list is known nothing can be dropped: the server already drops what is not held.
        assertEquals(PushRoute.Open(Mode.Portal, false), workspaceForPush("client", null, Mode.Unknown))
    }
}

class OpenDecisionTest {
    private fun ws(choose: Boolean, counselOnly: Boolean = false) = Workspaces(emptyList(), choose, counselOnly)

    @Test fun with_no_side_kept_a_person_with_both_opens_their_own_workspace() {
        assertEquals(OpenAs.Counsel, openAs(ws(choose = true)))
    }

    @Test fun counsel_only_opens_as_counsel_and_everyone_else_as_the_portal() {
        assertEquals(OpenAs.Counsel, openAs(ws(choose = false, counselOnly = true)))
        assertEquals(OpenAs.Portal, openAs(ws(choose = false)))
    }

    @Test fun the_sign_in_answer_is_enough_to_decide_without_a_second_call() {
        // The sign-in answer carries `workspaces`; open() reads it from there (no profile call, no timeout).
        val signIn = mapOf("name" to "Ravinder Kaur", "workspaces" to mapOf("choose" to true, "counsel_only" to false, "items" to emptyList<Any>()))
        assertEquals(OpenAs.Counsel, openAs(parseWorkspaceList(signIn["workspaces"].jsonObject())))
    }
}

class PushHintTest {
    @Test fun a_sign_in_or_sign_out_drops_a_push_hint() {
        WorkspaceSession.pushHint = "counsel"
        WorkspaceSession.signInData = mapOf("workspaces" to emptyMap<String, Any?>())
        WorkspaceSession.clear()
        assertNull(WorkspaceSession.pushHint)
        assertNull(WorkspaceSession.signInData)
        assertEquals(Mode.Unknown, WorkspaceSession.mode.value)
    }
}

class AfterAddCounselTest {
    private fun counsel(enter: Boolean) = WorkspaceItem("counsel", "Counsel", "pending", enter, "", false, enter)
    private val portal = WorkspaceItem("portal", "Client Portal", "active", true, "", false, false)

    @Test fun a_stale_submit_answer_does_not_decide_when_a_fresh_list_could_be_read() {
        // Worked out inside the request that granted the workspace: still the old account (Portal only).
        val stale = Workspaces(listOf(counsel(false), portal), choose = false, counselOnly = false)
        val fresh = Workspaces(listOf(counsel(true), portal), choose = true, counselOnly = false)
        assertEquals(fresh, settledAfterAdd(stale, fresh))
        assertEquals(fresh, settledAfterAdd(stale, fresh))
    }

    @Test fun when_the_second_ask_fails_the_submits_own_list_is_used() {
        val own = Workspaces(listOf(counsel(true), portal), choose = true, counselOnly = false)
        assertEquals(own, settledAfterAdd(own, null))
    }
}

class DoorNextTest {
    private fun ws(canAdd: Boolean) = Workspaces(listOf(WorkspaceItem("counsel", "Counsel", "removed", false, "", canAdd, false),
        WorkspaceItem("portal", "Client Portal", "active", true, "", false, false)), choose = false, counselOnly = false)

    @Test fun the_servers_next_decides_when_it_is_there() {
        assertEquals(DoorNext.AddCounsel, doorClientNext(null, "add_counsel"))
        assertEquals(DoorNext.AddCounsel, doorClientNext(ws(false), "add_counsel"))
        assertEquals(DoorNext.Open, doorClientNext(ws(true), "open"))
    }

    @Test fun without_it_the_existing_outcome_goes_by_can_add() {
        assertEquals(DoorNext.AddCounsel, doorClientNext(ws(true), null))
        assertEquals(DoorNext.Open, doorClientNext(ws(false), null))
        assertEquals(DoorNext.Open, doorClientNext(null, null))
        // A blank next counts as absent.
        assertEquals(DoorNext.AddCounsel, doorClientNext(ws(true), ""))
    }
}

/** REQ-183: the door decides the side. */
class DoorDecidesTest {
    private fun item(kind: String, enter: Boolean, status: String = "active", note: String = "") = WorkspaceItem(kind, kind, status, enter, note, false, false)
    private val both = Workspaces(listOf(item("counsel", true), item("portal", true)), choose = true, counselOnly = false)
    private val client = Workspaces(listOf(item("counsel", false, "none"), item("portal", true)), choose = false, counselOnly = false)
    private val counsel = Workspaces(listOf(item("counsel", true)), choose = false, counselOnly = true)

    @Test fun the_servers_open_decides_the_sign_in() {
        assertEquals("counsel", sideAtSignIn("client", "counsel", counsel))
        assertEquals("client", sideAtSignIn("client", "portal", both))
        assertEquals("none_yet", sideAtSignIn("counsel", "none_yet", client))
    }

    @Test fun a_server_without_open_goes_by_the_door_and_the_list() {
        assertEquals("client", sideAtSignIn("client", null, both))
        assertEquals("counsel", sideAtSignIn("counsel", null, both))
        assertEquals("counsel", sideAtSignIn("client", null, counsel))
        assertEquals("client", sideAtSignIn("counsel", null, client))
        assertNull(sideAtSignIn("counsel", null, null))
        assertNull(sideAtSignIn(null, null, both))
    }

    @Test fun the_kept_side_opens_without_asking() {
        assertEquals(Opening(OpenAs.Counsel), opening(both, Mode.Counsel))
        assertEquals(Opening(OpenAs.Portal), opening(both, Mode.Portal))
    }

    @Test fun an_upgrade_with_no_kept_side_opens_the_personal_workspace_for_who_holds_both() {
        assertEquals(Opening(OpenAs.Counsel), opening(both, null))
        assertEquals(Opening(OpenAs.Counsel), opening(counsel, null))
        assertEquals(Opening(OpenAs.Portal), opening(client, null))
    }

    @Test fun a_kept_side_that_cannot_be_entered_goes_to_the_other_with_a_note() {
        val gone = Workspaces(listOf(item("counsel", false, "removed"), item("portal", true)), false, false)
        assertEquals(Opening(OpenAs.NoneYet, GONE_NOTE), opening(gone, Mode.Counsel))
        assertEquals(Opening(OpenAs.NoneYet), opening(client, Mode.Counsel))
        assertEquals(Opening(OpenAs.Counsel), opening(counsel, Mode.Portal))
        // Paused with nothing else to enter: stays with the counsel-only rule (the paused screen).
        assertEquals(Opening(OpenAs.Counsel), opening(Workspaces(listOf(item("counsel", false, "suspended")), false, true), Mode.Counsel))
    }

    @Test fun the_kept_word_reads_back_and_an_alert_names_its_side() {
        for (m in listOf(Mode.Counsel, Mode.Portal)) assertEquals(m, modeOfSide(m.side))
        assertNull(modeOfSide(null)); assertNull(Mode.Unknown.side)
        assertEquals("Counsel Workspace", alertSide("counsel", "Listed today"))
        assertEquals("Client Area", alertSide("client", "Invoice due"))
        assertNull(alertSide("client", "Your Client Area"))
        assertNull(alertSide("associate", "Applied")); assertNull(alertSide(null, "x"))
    }

    @Test fun without_the_list_the_push_or_the_kept_side_decides() {
        assertEquals(Mode.Portal, sideWithoutList(null, Mode.Portal))
        assertEquals(Mode.Counsel, sideWithoutList("counsel", Mode.Portal))
        assertEquals(Mode.Counsel, sideWithoutList("associate", Mode.Counsel))
        assertEquals(Mode.Unknown, sideWithoutList(null, null))
        // The board is not asked before the side is settled on a device kept on the Client Area.
        assertFalse(com.legumlex.client.feature.board.mayAskBoard(Mode.Unknown, "client"))
        assertTrue(com.legumlex.client.feature.board.mayAskBoard(Mode.Unknown, "counsel"))
        assertTrue(com.legumlex.client.feature.board.mayAskBoard(Mode.Unknown, null))
        assertTrue(com.legumlex.client.feature.board.mayAskBoard(Mode.Counsel, "client"))
    }

    @Test fun the_kept_side_is_written_only_first_or_with_a_note() {
        assertEquals("client", sideToKeep(null, opening(client, null)))
        assertEquals("counsel", sideToKeep(null, opening(both, null)))
        // Switched to an account without that side: it opens the other and leaves the kept one for the way back.
        assertNull(sideToKeep(Mode.Counsel, opening(client, Mode.Counsel)))
        val gone = Workspaces(listOf(item("counsel", false, "removed"), item("portal", true)), false, false)
        assertEquals(SIDE_NONE, sideToKeep(Mode.Counsel, opening(gone, Mode.Counsel)))
    }

    @Test fun a_signed_in_persons_alert_waits_on_the_sign_in_route() {
        val login = com.legumlex.client.ui.navigation.Route.Login.path
        assertEquals(LinkHold.Wait, linkHold(login, Mode.Unknown, account = "client-12"))
        assertEquals(LinkHold.Drop, linkHold(login, Mode.Unknown, account = "guest"))
    }

    @Test fun the_header_names_the_side() {
        assertEquals("Client Area", com.legumlex.client.ui.navigation.headerSubtitle(lead = false, counsel = false, waiting = false))
        assertEquals("COUNSEL", com.legumlex.client.ui.navigation.headerSubtitle(lead = false, counsel = true, waiting = false))
        assertEquals("Personal Workspace", com.legumlex.client.ui.navigation.CARD_LINE)
    }

    @Test fun a_counsel_alert_changes_the_side_set_without_the_list() {
        WorkspaceSession.clear()
        WorkspaceSession.set(Mode.Portal)
        takePush("counsel")
        assertEquals(Mode.Counsel, WorkspaceSession.mode.value)
        assertNull(WorkspaceSession.pushHint)
        WorkspaceSession.clear()
        takePush("counsel")
        assertEquals(Mode.Unknown, WorkspaceSession.mode.value)
        assertEquals("counsel", WorkspaceSession.pushHint)
        WorkspaceSession.clear()
    }

    @Test fun the_late_ask_runs_once_at_a_time_and_again_after_a_failure() {
        assertTrue(lateAskDue(lead = false, asking = false, mode = Mode.Unknown, signedInScreen = true))
        assertFalse(lateAskDue(lead = false, asking = true, mode = Mode.Unknown, signedInScreen = true))
        assertFalse(lateAskDue(lead = false, asking = false, mode = Mode.Portal, signedInScreen = true))
        assertFalse(lateAskDue(lead = true, asking = false, mode = Mode.Unknown, signedInScreen = true))
        assertFalse(lateAskDue(lead = false, asking = false, mode = Mode.Unknown, signedInScreen = false))
    }
}

/** REQ-184: a sign-in at the Counsel door with no workspace never opens the Client Area. */
class NoWorkspaceTest {
    private fun ws(counsel: Boolean) = Workspaces(listOf(WorkspaceItem("counsel", "Counsel", "active", counsel, "", false, false),
        WorkspaceItem("portal", "Client Portal", "active", true, "", false, false)), choose = counsel, counselOnly = false)

    @Test fun it_is_kept_as_its_own_side_until_a_workspace_may_be_entered() {
        assertEquals(SIDE_NONE, sideAtSignIn("counsel", SIDE_NONE, ws(false)))
        assertNull(modeOfSide(SIDE_NONE))
        assertTrue(staysNoneYet(SIDE_NONE, ws(false))); assertTrue(staysNoneYet(SIDE_NONE, null))
        assertFalse(staysNoneYet(SIDE_NONE, ws(true))); assertFalse(staysNoneYet("client", ws(false)))
    }

    @Test fun a_tapped_alert_and_a_link_wait_on_that_page() =
        assertEquals(LinkHold.Wait, linkHold(com.legumlex.client.ui.navigation.Route.NoWorkspace.path, Mode.Unknown))

    @Test fun the_page_shows_nothing_of_any_side_above_it() {
        val route = com.legumlex.client.ui.navigation.Route.NoWorkspace.path
        assertFalse(com.legumlex.client.ui.navigation.showAppHeader(route))
        assertFalse(com.legumlex.client.ui.navigation.shellPadsStatusBar(route))
        assertFalse(com.legumlex.client.ui.navigation.drawsOwnDarkStatusBar(route))
    }

    @Test fun an_alert_for_the_other_door_says_where_to_sign_in() {
        assertEquals("This alert is for your Client Area. Please sign in through Client.", otherDoorSentence("client"))
        assertEquals("This alert is for your Counsel Workspace. Please sign in through Counsel.", otherDoorSentence("counsel"))
    }

    @Test fun an_alert_for_another_account_stops_being_that_once_it_signs_in() {
        assertTrue(stillOtherAccount(true, "12", "client-7")); assertTrue(stillOtherAccount(true, "", "client-7"))
        assertFalse(stillOtherAccount(true, "12", "client-12")); assertFalse(stillOtherAccount(false, "12", "client-7"))
    }

    @Test fun a_paused_workspace_stays_on_the_counsel_side() {
        val paused = Workspaces(listOf(WorkspaceItem("counsel", "Counsel", "suspended", false, "", false, false),
            WorkspaceItem("portal", "Client Portal", "active", true, "", false, false)), choose = false, counselOnly = false)
        assertEquals(Opening(OpenAs.Counsel), opening(paused, Mode.Counsel))
        assertTrue(isWorkspacePaused(paused, Mode.Counsel)); assertFalse(isWorkspacePaused(paused, Mode.Portal))
    }
}
