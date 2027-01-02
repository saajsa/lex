package com.legumlex.client.feature.associate

import com.legumlex.client.data.team.parseMe
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** REQ-184: where an app start goes without asking. */
class StartOfficeTest {
    private fun office(id: Int, open: Boolean) = mapOf("client_id" to id.toDouble(), "member" to id.toDouble(), "open" to open, "state" to if (open) "open" else "closed")
    private fun me(vararg w: Map<String, Any?>, askMobile: Boolean = false, own: Boolean = false) = parseMe(
        mapOf("person" to mapOf("ask_mobile" to askMobile), "workspaces" to w.toList(), "own" to if (own) mapOf("name" to "C") else null),
    )

    @Test fun one_open_office_is_opened() {
        assertEquals(1, startOffice(me(office(1, true)), null)?.clientId)
        assertEquals(1, startOffice(me(office(1, true), office(2, false)), 2)?.clientId)
    }

    @Test fun a_shut_office_asks() {
        assertNull(startOffice(me(office(1, false)), 1))
        assertNull(startOffice(me(), 1))
    }

    @Test fun several_open_the_last_one_while_it_is_open() {
        val two = me(office(1, true), office(2, true))
        assertEquals(2, startOffice(two, 2)?.clientId)
        assertNull(startOffice(two, null))
        assertNull(startOffice(me(office(1, true), office(2, true), office(3, false)), 3))
    }

    @Test fun a_counsel_and_a_mobile_to_confirm_ask() {
        assertNull(startOffice(me(office(1, true), own = true), 1))
        assertNull(startOffice(me(office(1, true), askMobile = true), 1))
    }

    @Test fun only_the_apps_own_start_is_taken_once() {
        assertFalse(AssocLanding.takeStart())
        AssocLanding.fromStart()
        assertTrue(AssocLanding.takeStart()); assertFalse(AssocLanding.takeStart())
    }
}
