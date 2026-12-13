package com.legumlex.client.feature.auth

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** REQ-103 W4: the seen flag and the four routes. */
class FirstRunTest {
    private class Fake(var s: Boolean = false) : FirstRunFlag {
        override fun seen() = s
        override fun markSeen() { s = true }
        override fun reset() { s = false }
    }

    @Test fun showsOnceToASignedOutDevice() {
        val f = Fake()
        assertTrue(firstRunDue(f, signedIn = false))
        f.markSeen()
        assertFalse(firstRunDue(f, signedIn = false))   // never again, also after sign-out
    }

    @Test fun aSignedInDeviceCountsItSeenForGood() {
        val f = Fake()
        assertFalse(firstRunDue(f, signedIn = true))
        assertTrue(f.seen())
        assertFalse(firstRunDue(f, signedIn = false))
    }

    @Test fun resetReplaysIt() {
        val f = Fake(true); f.reset()
        assertTrue(firstRunDue(f, signedIn = false))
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
