package com.legumlex.client.feature.reports

import com.legumlex.client.data.auth.SessionRole
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReportsGateTest {
    @Test fun reports_are_asked_only_of_a_known_client() {
        assertFalse(mayAskReports(roleKnown = false, lead = false))
        assertFalse(mayAskReports(roleKnown = true, lead = true))
        assertTrue(mayAskReports(roleKnown = true, lead = false))
    }

    @Test fun reading_the_stored_role_makes_it_known() {
        SessionRole.set("lead")
        assertTrue(SessionRole.known.value)
        assertTrue(SessionRole.isLead)
        SessionRole.set(null)
    }
}
