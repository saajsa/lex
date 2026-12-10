package com.legumlex.client.feature.cases

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** REQ-067 Amendment 2: an opened hearing shows its status last; its orders are buttons that open the order. */
class HearingCardTest {
    private fun order(id: String, doc: Boolean) = CaseOrder(
        id = id, date = null, type = "order", relief = null, summary = "A summary", fullText = null, coram = null, nextDate = null,
        purposeNext = null, hasDocument = doc, documentName = if (doc) "Order" else null, ocrStatus = "done",
    )

    @Test fun onlyOrdersWithTheirDocumentBecomeButtonsInOrder() {
        assertEquals(listOf("1", "3"), orderButtons(listOf(order("1", true), order("2", false), order("3", true))).map { it.id })
        assertTrue(orderButtons(listOf(order("2", false))).isEmpty())
        assertTrue(orderButtons(emptyList()).isEmpty())
    }

    @Test fun aPastScheduledHearingWithNoOutcomeIsListed() {
        assertEquals("Listed", hearingStatusText("Scheduled", null, past = true))
        assertEquals("Scheduled", hearingStatusText("Scheduled", null, past = false))
        assertEquals("Completed", hearingStatusText("Completed", null, past = true))
    }
}
