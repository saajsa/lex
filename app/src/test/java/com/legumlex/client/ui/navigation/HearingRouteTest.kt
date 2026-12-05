package com.legumlex.client.ui.navigation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** REQ-067 amendment: a hearing opens in its case; the old hearing link stays as the way in from pushes. */
class HearingRouteTest {
    @Test fun aCaseOpensAtAHearingOnlyWhenOneIsGiven() {
        assertEquals("matters/27851?hearing=31776", Route.CaseDetail.build("27851", "31776"))
        assertEquals("matters/27851", Route.CaseDetail.build("27851"))
        assertEquals("matters/27851", Route.CaseDetail.build("27851", " "))
        assertEquals("matters/{caseId}?hearing={hearing}", Route.CaseDetail.path)
    }

    @Test fun theHearingLinkKeepsItsPathForOldPushes() {
        // legumlex://hearing/{hearingId} resolves to this route; its argument name is the deep link's.
        assertEquals("hearings/d/{hearingId}", Route.HearingDetail.path)
        assertEquals("hearings/d/31776", Route.HearingDetail.build("31776"))
        assertEquals("hearingId", Route.HearingDetail.ARG)
    }

    @Test fun theCaseStillShowsTheHeaderWithAHearingGiven() {
        assertTrue(showAppHeader(Route.CaseDetail.path))
    }
}
