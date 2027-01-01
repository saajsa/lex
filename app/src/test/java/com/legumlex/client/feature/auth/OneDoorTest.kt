package com.legumlex.client.feature.auth

import com.legumlex.client.data.auth.Door
import com.legumlex.client.data.auth.DoorChoice
import com.legumlex.client.data.auth.SignInException
import com.legumlex.client.data.auth.parseDoor
import com.legumlex.client.data.auth.replacing
import com.legumlex.client.data.auth.signInAgain
import com.legumlex.client.data.team.Code
import com.legumlex.client.feature.associate.mayGoWithout
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** REQ-177 D1: one sign-in door. */
class OneDoorTest {
    private fun to(data: Map<String, Any?>, side: Side = Side.Counsel) = parseDoor(data).let { it to afterSignIn(it, data["status"] as? String ?: "", side, true) }

    @Test fun contactsAndLeadsAreAsBefore() {
        for (side in Side.entries) assertEquals(Door.Client to AfterSignIn.App, to(mapOf("token" to "t"), side))
        assertEquals(Door.Lead to AfterSignIn.App, to(mapOf("role" to "lead", "status" to "lead"), Side.Client))
        assertEquals(Door.Lead to AfterSignIn.App, to(mapOf("role" to "lead", "status" to "awaiting_approval")))
    }

    @Test fun anUnknownAccountOnTheCounselSideIsOfferedTheTwoWays() =
        assertEquals(Door.Lead to AfterSignIn.Offer, to(mapOf("role" to "lead", "status" to "lead")))

    @Test fun withTheTeamOffNothingIsOffered() {
        assertEquals(AfterSignIn.App, afterSignIn(Door.Lead, "lead", Side.Counsel, false))
        assertEquals(AfterSignIn.App, afterSignIn(Door.Lead, "lead", Side.Counsel, true, chosen = true))
        assertFalse(teamOpen(mapOf("sign_up" to true)))
        assertFalse(teamOpen(null))
        assertTrue(teamOpen(mapOf("team" to true)))
    }

    @Test fun aClientWithNoWorkspaceAtTheCounselDoorIsOfferedTheWays() {
        assertEquals(AfterSignIn.Offer, afterSignIn(Door.Client, "", Side.Counsel, false, noneYet = true))
        assertEquals(AfterSignIn.App, afterSignIn(Door.Client, "", Side.Client, true))
    }

    @Test fun anAssociateLandsByLanding() {
        fun landing(vararg p: Pair<String, Any?>) = to(mapOf("role" to "associate", "landing" to mapOf(*p)), Side.Client)
        assertEquals(Door.Associate(1237603) to AfterSignIn.Associate, landing("to" to "workspace", "client_id" to 1237603.0, "member" to 27282.0))
        assertEquals(Door.Associate(null) to AfterSignIn.Associate, landing("to" to "workspaces", "client_id" to 5.0))
        assertEquals(Door.Associate(null) to AfterSignIn.Associate, landing("to" to "confirm_mobile"))
    }

    @Test fun bothIsAsked() = assertEquals(
        Door.Choose("abc", listOf(DoorChoice("client", "Client Area", "Yours."), DoorChoice("workspace", "Your Workspaces", "Theirs."))),
        parseDoor(mapOf("role" to "choose", "ticket" to "abc", "choices" to listOf(mapOf("to" to "client", "name" to "Client Area", "say" to "Yours."), mapOf("to" to "workspace", "name" to "Your Workspaces", "say" to "Theirs.")))),
    )

    @Test fun aFailedChoiceGoesBackToTheWaysUnlessTheServerWasNotReached() {
        assertEquals("Please sign in again.", signInAgain(SignInException("Please sign in again.", code = 409)))
        assertEquals("Please sign in again.", signInAgain(SignInException("Server returned no token")))
        assertEquals(null, signInAgain(SignInException("Network error. Please try again.", cause = java.io.IOException())))
    }

    @Test fun aCardSaysWhoseItIs() = assertEquals(
        Door.Choose("t", listOf(DoorChoice("client", "Client Area", "Yours.", "Asha Example", "Client"))),
        parseDoor(mapOf("role" to "choose", "ticket" to "t", "choices" to listOf(mapOf("to" to "client", "name" to "Client Area", "say" to "Yours.", "person" to "Asha Example", "role" to "Client")))),
    )

    @Test fun theFormerPersonIsForgottenBeforeTheNewOneIsStored() = runBlocking {
        val done = mutableListOf<String>()
        replacing({ done += "forget" }) { done += "store" }
        assertEquals(listOf("forget", "store"), done)
    }

    @Test fun noWayPastTheCodeUnlessTheServerSaysItMayWait() {
        val waits = Code("9", false, 0, null, true)
        assertTrue(mayGoWithout(true, waits))
        assertFalse(mayGoWithout(false, waits))
        assertFalse(mayGoWithout(true, waits.copy(mayWait = false)))
        assertFalse(mayGoWithout(true, null))
    }

    @Test fun theNewStepsGoBackToSignIn() {
        val ways = signInWays(Side.Counsel, false)
        for (s in listOf(EntryStep.Offer, EntryStep.Join)) {
            assertEquals(EntryStep.Ways, entryBack(s, false, ways))
            assertEquals(EntryStep.Ways, entryStepFor(s, ways))
        }
    }
}
