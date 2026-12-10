package com.legumlex.client.feature.home

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** REQ-072 W2-7: Home shows consultation figures only when the server says the contact may open consultations. */
class ConsultationsOfferedTest {
    @Test fun refused_hides() { assertFalse(parseWorkspaces(mapOf("consultations_offered" to false)).consultationsOffered) }
    @Test fun offered_shows() { assertTrue(parseWorkspaces(mapOf("consultations_offered" to true)).consultationsOffered) }
    @Test fun an_older_server_that_does_not_say_keeps_them() { assertTrue(parseWorkspaces(mapOf("figures" to mapOf("total" to 3))).consultationsOffered) }
}
