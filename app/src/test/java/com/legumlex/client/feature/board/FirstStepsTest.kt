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

    @Test fun search_price_comes_from_the_server_or_not_at_all() {
        val on = parseFirstSteps(mapOf("show" to true, "search_tenths" to 6))!!
        assertEquals(6, on.searchTenths); assertEquals("0.6", tenthsLabel(6)); assertEquals("1", tenthsLabel(10)); assertEquals("1.5", tenthsLabel(15))
        assertNull(parseFirstSteps(mapOf("show" to true))!!.searchTenths)
        assertNull(parseFirstSteps(mapOf("show" to true, "search_tenths" to 0))!!.searchTenths)
    }

    @Test fun figures_map_the_servers_numbers() {
        val f = firstStepFigures(fs(100).copy(searchTenths = 6), "", listOf("Moga"), trialLeft = 25, costAdd = 4)
        assertEquals("Moga", f.district); assertEquals("0.6", f.searchPrice); assertEquals(4, f.cnrCredits); assertEquals(0.25f, f.balanceFill, 0.001f)
        assertEquals("Ludhiana", firstStepFigures(fs(0), "Ludhiana", listOf("Moga"), null, null).district)
        val bare = firstStepFigures(fs(0), "", emptyList(), null, 0)
        assertEquals("", bare.district); assertNull(bare.searchPrice); assertNull(bare.cnrCredits); assertEquals(0f, bare.balanceFill, 0f)
        assertEquals(1f, firstStepFigures(fs(60), "", emptyList(), null, null).balanceFill, 0f)
        assertEquals(0.04f, firstStepFigures(fs(1), "", emptyList(), trialLeft = 1, costAdd = null).balanceFill, 0.001f)
    }
}
