package com.legumlex.client.feature.board

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FirstStepsTest {
    private fun fs(balance: Int, trial: Int = 100, given: Boolean = true) = FirstSteps(true, 0, balance, trial, given)

    @Test fun show_decides_and_an_absent_block_is_todays_home() {
        val shown = parseFirstSteps(mapOf("show" to true, "cases" to 0, "balance" to 100, "trial_credits" to 100, "trial_given" to true))!!
        assertEquals(100, shown.balance); assertTrue(shown.trialGiven)
        assertNull(parseFirstSteps(mapOf("show" to false, "balance" to 100)))
        assertNull(parseFirstSteps(null))
        assertNull(parseFirstSteps(emptyMap<String, Any?>()))
    }

    @Test fun home_carries_the_block_only_when_the_server_shows_it() {
        fun home(extra: Map<String, Any?>) = parseHome(mapOf("profile" to mapOf("name" to "X"), "tiles" to emptyMap<String, Any?>()) + extra)
        assertNull(home(emptyMap()).firstSteps)
        assertNull(home(mapOf("first_steps" to mapOf("show" to false))).firstSteps)
        assertEquals(0, home(mapOf("first_steps" to mapOf("show" to true, "balance" to 0))).firstSteps!!.balance)
    }

    @Test fun step_three_promises_no_credits() {
        assertEquals("Your cause list is ready by 7 AM. Each case checked costs 1 credit.", stepThreeText(1))
        assertEquals("Your cause list is ready by 7 AM. Each case checked costs 2 credits.", stepThreeText(2))
        assertFalse(stepThreeText(1).contains("start you off"))
    }
}
