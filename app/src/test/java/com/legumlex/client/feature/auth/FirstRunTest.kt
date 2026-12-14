package com.legumlex.client.feature.auth

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** REQ-103 W4: the seen flag and the four routes. */
class FirstRunTest {
    private class Fake(var s: Side? = null) : SideFlag {
        override fun side() = s
        override fun set(s: Side) { this.s = s }
        override fun clear() { s = null }
    }

    @Test fun anUnchosenDeviceStartsAtTheChoice() = assertNull(launchSide(Fake(), signedIn = false))

    @Test fun aChosenSideGoesStraightToItsSplash() {
        val f = Fake(); f.set(Side.Counsel)
        assertEquals(Side.Counsel, launchSide(f, signedIn = false))
        f.set(Side.Client)
        assertEquals(Side.Client, launchSide(f, signedIn = false))
    }

    @Test fun aSignedInDeviceIgnoresTheFlagAndLeavesIt() {
        val f = Fake(Side.Client)
        assertNull(launchSide(f, signedIn = true))
        assertEquals(Side.Client, f.side())
    }

    @Test fun changeSideClearsIt() {
        val f = Fake(Side.Counsel); f.clear()
        assertNull(launchSide(f, signedIn = false))
    }

    @Test fun sideTagsRoundTrip() {
        assertEquals(Side.Counsel, Side.of("counsel")); assertEquals(Side.Client, Side.of("client")); assertNull(Side.of("x")); assertNull(Side.of(null))
    }

    @Test fun dragCommitsPastThirtyPercentOrOnAFlingElseReturns() {
        assertEquals(Side.Counsel, dragVerdict(-330f, 0f, 1000f, 2000f))
        assertEquals(Side.Client, dragVerdict(300f, 0f, 1000f, 2000f))
        assertNull(dragVerdict(-299f, 0f, 1000f, 2000f))
        assertEquals(Side.Client, dragVerdict(80f, 2500f, 1000f, 2000f))
        assertNull(dragVerdict(80f, -2500f, 1000f, 2000f)) // a fling against the drag returns
        assertNull(dragVerdict(0f, 0f, 1000f, 2000f))
    }

    @Test fun secondaryButtonPerSide() {
        assertEquals(FirstRunAnswer.Account, sideSecondary(Side.Client))
        assertEquals(FirstRunAnswer.Counsel, sideSecondary(Side.Counsel))
    }

    @Test fun swipeAnimationPulsesInTheSwipeDirectionAndTheDotFades() {
        assertEquals(0.18f, chevronAlpha(0f, 0), 0.001f); assertEquals(1f, chevronAlpha(0.5f, 0), 0.001f)
        assertEquals(chevronAlpha(0.5f, 0), chevronAlpha(0.6f, 1), 0.001f)   // the next chevron is 0.16s (a tenth of a cycle) behind
        assertEquals(0f, dotAlpha(0f), 0.001f); assertEquals(1f, dotAlpha(0.5f), 0.001f); assertEquals(0f, dotAlpha(1f), 0.001f)
        assertEquals(0.5f, dotAlpha(0.075f), 0.001f)
    }

    @Test fun cardWordsPerSide() {
        assertEquals(listOf("COUNSEL", "WORKSPACE"), SideCopy.cardHeading(Side.Counsel)); assertEquals(listOf("HEARINGS", "ORDERS", "CASES"), SideCopy.block(Side.Counsel))
        assertEquals(listOf("YOUR LEGAL", "MATTERS"), SideCopy.cardHeading(Side.Client)); assertEquals(listOf("CASES", "ADVOCATE", "DOCUMENTS"), SideCopy.block(Side.Client))
        assertEquals("I AM COUNSEL", SideCopy.bar(Side.Counsel)); assertEquals("SWIPE RIGHT", SideCopy.swipe(Side.Client))
    }

    @Test fun theCutRisesLeftToRightAndLeavesThePanelItsHeight() {
        val c = sideCut(400f, 800f, 24f, 1f)
        assertEquals(800f - 268f - 24f, c.leftY, 0.001f)
        assertEquals(c.leftY - 40f, c.rightY, 0.001f)
        assertTrue(c.rightY < c.leftY && c.leftY > 800f * 0.45f)
    }

    @Test fun sideWordsAreThreeOneLineBenefitsPerSide() {
        for (side in Side.entries) {
            assertEquals(3, SideCopy.benefits(side).size)
            assertTrue(SideCopy.benefits(side).all { !it.contains("—") && !it.endsWith(".") })
        }
        assertEquals("Open An Account", SideCopy.second(Side.Client)); assertEquals("Register As Counsel", SideCopy.second(Side.Counsel))
    }

    @Test fun fourRoutesUnderTheDeskSwitchesOn() {
        val s = DeskSwitches(accountDesk = true, counselDesk = true, signUp = true)
        assertEquals(PetalRoute.GoogleSignIn, firstRunRoute(FirstRunAnswer.Matter, s))
        assertEquals(PetalRoute.Chat(MSG_OPEN_ACCOUNT), firstRunRoute(FirstRunAnswer.Account, s))
        assertEquals(PetalRoute.Chat(MSG_REGISTER_COUNSEL), firstRunRoute(FirstRunAnswer.Counsel, s))
        assertNull(firstRunRoute(FirstRunAnswer.SignIn, s))
    }

    @Test fun fourRoutesWhenTheDeskIsOffButSignUpIsOpen() {
        val s = DeskSwitches(signUp = true)
        assertEquals(PetalRoute.OnboardScreen, firstRunRoute(FirstRunAnswer.Account, s))
        assertEquals(PetalRoute.CounselScreen, firstRunRoute(FirstRunAnswer.Counsel, s))
        assertEquals(PetalRoute.GoogleSignIn, firstRunRoute(FirstRunAnswer.Matter, s))
    }

    @Test fun shutPetalsFallBackToSignIn() {
        val s = DeskSwitches()
        assertNull(firstRunRoute(FirstRunAnswer.Account, s))
        assertNull(firstRunRoute(FirstRunAnswer.Counsel, s))
    }

    @Test fun handoffIsTakenOnce() {
        FirstRunHandoff.pending = FirstRunAnswer.Counsel
        assertEquals(FirstRunAnswer.Counsel, FirstRunHandoff.take())
        assertNull(FirstRunHandoff.take())
    }
}
