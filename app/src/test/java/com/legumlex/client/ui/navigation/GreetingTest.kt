package com.legumlex.client.ui.navigation

import org.junit.Assert.assertEquals
import org.junit.Test

class GreetingTest {
    @Test fun byHour() {
        assertEquals("Good Morning", greeting(0))
        assertEquals("Good Morning", greeting(11))
        assertEquals("Good Afternoon", greeting(12))
        assertEquals("Good Afternoon", greeting(16))
        assertEquals("Good Evening", greeting(17))
        assertEquals("Good Evening", greeting(23))
    }
}
