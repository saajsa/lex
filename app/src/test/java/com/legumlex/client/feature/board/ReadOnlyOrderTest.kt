package com.legumlex.client.feature.board

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

/** REQ-184: on a junior's or clerk's case page an order opens or is not there; nothing is fetched and no price is said. */
class ReadOnlyOrderTest {
    private fun order(fetched: Boolean, held: Boolean) = parseRecord(mapOf("orders" to listOf(mapOf("id" to 7.0, "date" to "2026-11-21", "state" to (if (fetched) "on_file" else "available"), "held" to held, "cost" to 9.0)))).orders.single()

    @Test fun every_combination_of_right_and_copy() {
        for (right in listOf(true, false)) for (fetched in listOf(true, false)) for (held in listOf(true, false)) {
            val o = readOnlyOrder(order(fetched, held), right)
            if (!right || (!fetched && !held)) { assertNull(o); continue }
            o!!
            assertEquals(Sym.OrderKept, orderMark(o))
            assertNull(fetchAsk(o, 9)); assertNull(orderPriceLine(o, 9))
        }
    }

    @Test fun rights_to_cases_and_list_do_not_open_an_order() = assertFalse(readOnlyOrder(order(true, false), false) != null)
}
