package com.legumlex.client.feature.board

import com.legumlex.client.feature.workspace.LinkHold
import com.legumlex.client.feature.workspace.Mode
import com.legumlex.client.feature.workspace.alertForAccount
import com.legumlex.client.feature.workspace.linkHold
import com.legumlex.client.ui.navigation.Route
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** REQ-178: a New Order alert opens its order. */
class AlertOrderTest {
    @Test fun `the link carries the order, and is the case alone without one`() {
        assertEquals("legumlex://counsel/case/7?order=31", counselDeepLink("board/cases/7", "31"))
        assertEquals("legumlex://counsel/case/7", counselDeepLink("board/cases/7", null))
        assertEquals(AlertTarget.Case(7, 31), alertTarget("board/cases/7", 31))
        assertEquals("board/cases/7?order=31", Route.BoardCase.build(7, 31))
        assertEquals("board/cases/7", Route.BoardCase.build(7))
    }

    @Test fun `the list reads the order id, and none from an older server`() {
        fun list(data: Map<String, Any?>) = parseAlerts(mapOf("items" to listOf(mapOf("id" to 4.0, "kind" to "order", "data" to data))))
        assertEquals(31, list(mapOf("order_id" to 31.0)).single().orderId)
        assertEquals(0, list(mapOf("route" to "board/cases/7")).single().orderId)
    }

    @Test fun `a held order is opened, and its price is said until paid`() {
        val held = parseCourtOrder(mapOf("id" to 31.0, "state" to "available", "held" to true, "cost" to 9.0))
        assertEquals("Open This Order?" to "Open", orderQuestion(held))
        assertEquals("9 Credits", orderPriceLine(held, null))
        val old = parseCourtOrder(mapOf("id" to 31.0, "state" to "available"))
        assertFalse(old.held)
        assertEquals("Fetch This Order?" to "Fetch", orderQuestion(old))
        assertNull(orderPriceLine(parseCourtOrder(mapOf("id" to 31.0, "state" to "on_file", "cost" to 9.0)), 9))
    }

    @Test fun `a counsel alert waits for the sign-in and for its own account`() {
        assertEquals(LinkHold.Wait, linkHold(Route.Login.path, Mode.Unknown, keep = true))
        assertEquals(LinkHold.Drop, linkHold(Route.Login.path, Mode.Unknown))
        assertTrue(alertForAccount("12", "client-12"))
        assertTrue(alertForAccount(null, "client-12"))
        assertFalse(alertForAccount("12", "client-13"))
        assertFalse(alertForAccount("12", "guest"))
    }
}
