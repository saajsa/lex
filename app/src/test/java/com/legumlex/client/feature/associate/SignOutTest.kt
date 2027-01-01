package com.legumlex.client.feature.associate

import com.legumlex.client.data.auth.SessionEvents
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SignOutTest {
    @After fun reset() { SessionEvents.leaving = null }

    @Test fun aRefusalDuringOnesOwnSignOutSaysNothing() {
        assertTrue(SessionEvents.ends("a", stored = "a"))
        assertFalse(SessionEvents.ends("a", stored = "b"))
        assertFalse(SessionEvents.ends("a", stored = null))
        SessionEvents.leaving = "a"
        assertFalse(SessionEvents.ends("a", stored = "a"))
        assertTrue(SessionEvents.ends("b", stored = "b"))
    }
}
