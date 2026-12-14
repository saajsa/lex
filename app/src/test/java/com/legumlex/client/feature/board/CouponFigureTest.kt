package com.legumlex.client.feature.board

import org.junit.Assert.assertEquals
import org.junit.Test

class CouponFigureTest {
    @Test fun emptyIsZero() = assertEquals("+0", couponFigure(matchedFor(0, true)))
    @Test fun matchesTheLoad() = assertEquals("+400", couponFigure(matchedFor(400, true)))
    @Test fun totalIsTypedPlusMatched() = assertEquals("You Get 800 Credits", couponTotal(400, matchedFor(400, true)))
    @Test fun noAmountNoTotal() = assertEquals(null, couponTotal(null, 0))
}
