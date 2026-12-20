package com.legumlex.client.feature.profile

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class StateProfileTest {
    @Test fun savedStateComesFromDataState() {
        assertEquals("Punjab", parseSavedState(mapOf("status" to true, "data" to mapOf("state" to "Punjab"))))
        assertNull(parseSavedState(mapOf("status" to true, "data" to mapOf("state" to ""))))
        assertNull(parseSavedState(mapOf("status" to true)))
    }

    @Test fun profileStateParsesAndIsOptional() {
        assertEquals("Delhi", parseProfile(mapOf("name" to "A", "state" to "Delhi")).state)
        assertNull(parseProfile(mapOf("name" to "A")).state)
    }

    @Test fun listHasTheServersThirtySixOnce() {
        assertEquals(36, INDIAN_STATES.size); assertEquals(36, INDIAN_STATES.toSet().size)
    }
}
