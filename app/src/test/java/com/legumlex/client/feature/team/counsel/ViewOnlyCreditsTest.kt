package com.legumlex.client.feature.team.counsel

import com.legumlex.client.feature.board.CheckShort
import com.legumlex.client.feature.board.TodayCredits
import com.legumlex.client.feature.board.creditBanners
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

class ViewOnlyCreditsTest {
    private val short = CheckShort(1, 3, 1, 2)
    private val low = TodayCredits(0, 1, 1, 0, "", true)

    @Test fun anAssociateIsToldNothingOfCredits() {
        assertEquals(null to null, creditBanners(short, low, viewOnly = true))
        assertEquals(null to null, creditBanners(null, low, viewOnly = true))
    }

    @Test fun theCounselStillIs() {
        assertEquals(short to null, creditBanners(short, low, viewOnly = false))
        assertNotNull(creditBanners(null, low, viewOnly = false).second)
    }
}
