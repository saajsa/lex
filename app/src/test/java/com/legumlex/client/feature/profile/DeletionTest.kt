package com.legumlex.client.feature.profile

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DeletionTest {
    private fun ans(req: Any?) = mapOf("status" to true, "data" to mapOf("request" to req, "sla_days" to 30))

    @Test fun noRequestParsesToNullAndSlaDays() {
        assertNull(parseDeletion(ans(null)))
        assertEquals(30, parseSlaDays(ans(null)))
        assertEquals(30, parseSlaDays(emptyMap()))
    }

    @Test fun pendingRequestParsesAndShowsItsDate() {
        val d = parseDeletion(ans(mapOf("id" to 7.0, "status" to "pending", "requested_at" to "2026-12-03 10:00:00", "sla_deadline" to "2027-01-02 10:00:00", "can_cancel" to true)))!!
        assertEquals(7, d.id); assertTrue(d.canCancel)
        assertEquals("Deletion Requested on 3 Dec 2026", deletionLine(d))
    }

    @Test fun approvedRequestCannotBeCancelled() {
        val d = parseDeletion(ans(mapOf("id" to 7, "status" to "approved", "requested_at" to null, "can_cancel" to false)))!!
        assertFalse(d.canCancel)
        assertEquals("Deletion Requested", deletionLine(d))
    }

    @Test fun onlyExactDeleteConfirms() {
        assertTrue(deleteConfirmed("DELETE")); assertTrue(deleteConfirmed(" DELETE "))
        assertFalse(deleteConfirmed("delete")); assertFalse(deleteConfirmed(""))
    }
}
