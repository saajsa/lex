package com.legumlex.client.feature.board

import org.junit.Assert.assertEquals
import org.junit.Test

class CouponFigureTest {
    @Test fun emptyIsZero() = assertEquals("+0", couponFigure(matchedFor(0, true)))
    @Test fun matchesTheLoad() = assertEquals("+400", couponFigure(matchedFor(400, true)))
    @Test fun totalIsTypedPlusMatched() = assertEquals("800", couponTotal(400, matchedFor(400, true)))
    @Test fun totalHasNoCopy() = assertEquals(false, couponTotal(400, 400)!!.contains("Double"))
    @Test fun bigTotal() = assertEquals("10,000", couponTotal(5000, 5000))
    @Test fun noAmountNoTotal() = assertEquals(null, couponTotal(null, 0))
}
