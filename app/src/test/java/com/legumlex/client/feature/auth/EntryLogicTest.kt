package com.legumlex.client.feature.auth

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** REQ-158: the entry window's decisions. */
class EntryLogicTest {
    private fun flag(s: Side?) = object : SideFlag { override fun side() = s; override fun set(s: Side) = Unit }
    private val client = signInWays(Side.Client, false)
    private val counsel = signInWays(Side.Counsel, false)

    @Test fun itOpensOnTheSideUsedLastAndANewInstallOnClient() {
        assertEquals(Side.Client, openingSide(flag(null)))
        assertEquals(Side.Counsel, openingSide(flag(Side.Counsel)))
    }

    @Test fun theMarkFoldsOnEachChangeOfSideAndNotOnArrival() {
        val change = SideChange(Side.Client)
        assertFalse(change.plays(Side.Client, false))
        assertTrue(change.plays(Side.Counsel, false))
        assertFalse(change.plays(Side.Counsel, false))
        assertTrue(change.plays(Side.Client, false))
        assertFalse(change.plays(Side.Counsel, true))
        assertFalse(change.plays(Side.Counsel, false))
    }

    @Test fun theWordIsNeverUnderTheBandAndEndsWithTheFold() {
        // The loop crosses the word's place between these two points of the splash's progress.
        for (ms in 0..FOLD_MS) if (foldProgress(ms.toFloat()) in .48f..(.58f)) for (i in 0..6) for (dir in listOf(1, -1)) {
            assertEquals(1f, kotlin.math.abs(rollOut(ms.toFloat(), i, 0f, dir)))
            assertEquals(1f, kotlin.math.abs(rollIn(ms.toFloat(), i, dir)))
        }
        assertEquals(0f, rollIn(FOLD_MS.toFloat(), 6, 1))
        assertEquals(1f, foldProgress(FOLD_MS.toFloat()))
        assertEquals(1f, rollOut(400f, 0, 1f, 1))
    }

    @Test fun eachSideHasItsOwnWaysAndTheDemoOnlyEmail() {
        assertEquals(listOf(Way.Google, Way.Mobile, Way.Email), client)
        assertEquals(listOf(Way.Google, Way.Mobile), counsel)
        assertEquals(listOf(Way.Email), signInWays(Side.Counsel, true))
        assertEquals(EntryStep.Email, openSignIn(signInWays(Side.Client, true)))
        assertEquals(EntryStep.Ways, openSignIn(client))
    }

    @Test fun backGoesOneStepThenToTheLandingPage() {
        assertEquals(EntryStep.Mobile, entryBack(EntryStep.Mobile, codeSent = true, ways = client))
        assertEquals(EntryStep.Ways, entryBack(EntryStep.Mobile, codeSent = false, ways = client))
        assertEquals(EntryStep.Ways, entryBack(EntryStep.Email, false, client))
        assertEquals(EntryStep.Landing, entryBack(EntryStep.Email, false, listOf(Way.Email)))
        assertEquals(EntryStep.Landing, entryBack(EntryStep.Ways, false, client))
        assertEquals(EntryStep.Landing, entryBack(EntryStep.SignUp, false, client))
        assertNull(entryBack(EntryStep.Landing, false, client))
    }

    @Test fun aChangeOfSideKeepsOnlyWhatTheNewSideHas() {
        assertEquals(EntryStep.Ways, entryStepFor(EntryStep.Email, counsel))
        assertEquals(EntryStep.Mobile, entryStepFor(EntryStep.Mobile, counsel))
        assertEquals(EntryStep.Landing, entryStepFor(EntryStep.SignUp, counsel))
        assertEquals(EntryStep.Landing, entryStepFor(EntryStep.Landing, counsel))
    }

    @Test fun theSplashAndTheSignInLinkAreTakenOnce() {
        EntryHandOver.fromSplash(); EntryHandOver.wantSignIn()
        assertTrue(EntryHandOver.takeSplash()); assertFalse(EntryHandOver.takeSplash())
        assertTrue(EntryHandOver.takeSignIn()); assertFalse(EntryHandOver.takeSignIn())
    }

    @Test fun theDeckSeatsTheCardsBothWaysRound() {
        assertEquals(listOf(0, 1, 2, -2, -1), (0..4).map { cardGap(it, 0) })
        assertEquals(listOf(-1, 0, 1, 2, -2), (0..4).map { cardGap(it, 1) })
        assertEquals(5, sideWords(Side.Client).cards.size)
        assertEquals(5, sideWords(Side.Counsel).cards.size)
    }

    @Test fun noDebugSignInInARelease() {
        assertTrue(debugSignIns(false, "a@b.c", "pw", "adv@b.c", "empty@b.c").isEmpty())
        assertEquals(listOf(DebugSignIn.TestContact), debugSignIns(true, "a@b.c", "", "adv@b.c", "empty@b.c"))
    }

    @Test fun theNumberIsReadAsTheServerExpectsIt() {
        assertEquals("9876543210", localTenDigits("+91 98765 43210"))
        assertEquals("9876543210", localTenDigits("09876543210"))
        assertTrue(numberReady(false, "9876543210")); assertFalse(numberReady(false, "98765"))
        assertTrue(numberReady(true, "+44 7700 900123")); assertFalse(numberReady(true, "+44 77"))
    }

    @Test fun the_counsel_sign_up_is_one_step_of_the_window() {
        assertEquals(EntryStep.Landing, entryBack(EntryStep.Counsel, false, signInWays(Side.Counsel, false)))
        assertEquals(EntryStep.Landing, entryStepFor(EntryStep.Counsel, signInWays(Side.Client, false)))
    }
}
