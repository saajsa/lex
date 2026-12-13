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

    @Test fun swipeLeftIsCounselRightIsClientShortIsNothing() {
        assertEquals(Side.Counsel, swipeSide(-120f, 64f))
        assertEquals(Side.Client, swipeSide(120f, 64f))
        assertEquals(Side.Counsel, swipeSide(-64f, 64f))
        assertNull(swipeSide(30f, 64f)); assertNull(swipeSide(-30f, 64f)); assertNull(swipeSide(0f, 64f))
    }

    @Test fun secondaryButtonPerSide() {
        assertEquals(FirstRunAnswer.Account, sideSecondary(Side.Client))
        assertEquals(FirstRunAnswer.Counsel, sideSecondary(Side.Counsel))
    }

    @Test fun tileEntranceIsStaggeredAndEndsAtOne() {
        assertEquals(0f, com.legumlex.client.feature.auth.tileProgress(0f, 3), 0.0001f)
        assertEquals(1f, com.legumlex.client.feature.auth.tileProgress(700f + 90f * 5, 5), 0.0001f)
        assertTrue(com.legumlex.client.feature.auth.tileProgress(300f, 0) > com.legumlex.client.feature.auth.tileProgress(300f, 2))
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
