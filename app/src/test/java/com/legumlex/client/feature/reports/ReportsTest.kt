package com.legumlex.client.feature.reports

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReportsTest {
    @Test fun needsAKindAndFiveCharacters() {
        assertFalse(reportReady("", "it broke"))
        assertFalse(reportReady("idea", "  abc "))
        assertTrue(reportReady("idea", "abcde"))
    }

    @Test fun fieldsFollowTheContract() {
        val f = reportFields("broken", " it broke ", "home", "A B", "15", "/customers_api/v1/cases" to 500).toMap()
        assertEquals("it broke", f["text"])
        assertEquals("client", f["app"])
        assertEquals("500", f["request_code"])
        assertFalse("request_path" in reportFields("idea", "abcde", "", "A", "15", null).toMap())
    }

    @Test fun theReportsOwnCallIsNotTheLastFailure() {
        Reports.failed("/customers_api/v1/cases", 500)
        Reports.failed("/customers_api/v1/reports", 404)
        assertEquals("/customers_api/v1/cases" to 500, Reports.lastFailed)
    }
}
