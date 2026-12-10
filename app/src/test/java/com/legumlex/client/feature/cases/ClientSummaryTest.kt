package com.legumlex.client.feature.cases

import com.legumlex.client.feature.hearings.parseHearing
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** REQ-069: counsel's note for the client, shown under a hearing's status only when the server sends it. */
class ClientSummaryTest {
    @Test fun presentTextKeepsItsLineBreaks() {
        assertEquals("Heard today.\n\nNext date fixed.", clientSummaryOf("  Heard today.\r\n\r\nNext date fixed. "))
        assertEquals("One\nTwo", clientSummaryOf("One\rTwo"))
    }

    @Test fun absentNullBlankOrNotTextShowsNothing() {
        assertNull(clientSummaryOf(null))
        assertNull(clientSummaryOf(""))
        assertNull(clientSummaryOf("  \n "))
        assertNull(clientSummaryOf(12.0))
    }

    @Test fun theHearingDetailCarriesItOrNot() {
        assertEquals("Adjourned for evidence.", parseHearing(mapOf("id" to "7", "client_summary" to "Adjourned for evidence.")).clientSummary)
        assertNull(parseHearing(mapOf("id" to "7")).clientSummary)          // a server before REQ-069
        assertNull(parseHearing(mapOf("id" to "7", "client_summary" to null)).clientSummary)
    }
}
