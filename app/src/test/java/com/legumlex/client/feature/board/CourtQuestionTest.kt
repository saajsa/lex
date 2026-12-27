package com.legumlex.client.feature.board

import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.HttpException
import retrofit2.Response

class CourtQuestionTest {
    private fun refused(code: Int) = Result.failure<HcOffer>(HttpException(Response.error<Any>(code, "".toResponseBody())))
    private val on = HcOffer(true, listOf(HcCourt("PHHC", "High Court", emptyList())), null)
    private val off = HcOffer(false, emptyList(), null)

    @Test fun fourAnswers() {
        assertEquals(off, hcAnswer(refused(404), false))
        assertNull(hcAnswer(Result.failure(java.net.UnknownHostException()), false))
        assertNull(hcAnswer(Result.failure(java.net.SocketTimeoutException()), false))
        assertNull(hcAnswer(refused(503), false))
        assertEquals(on, hcAnswer(Result.success(on), false))
        assertEquals(off, hcAnswer(Result.success(off), false))
    }

    @Test fun paidLookupStillResumes() = assertTrue(hcAnswer(Result.failure(java.net.UnknownHostException()), true)?.on == false)

    @Test fun priceWords() {
        val said = "Finding the case uses 3 credits, even if you don't add it."
        assertEquals(said, hcPriceLine(Price(false, 3, "3 Credits", text = "Finding the case uses 3 credits.")))
        assertEquals(said, hcPriceLine(Price(false, 3, "3 Credits", text = said)))
        assertEquals("Finding the case is included in your plan.", hcPriceLine(Price(true, 0, "Included", text = "Finding the case is included in your plan.")))
        assertEquals("", hcPriceLine(Price(false, 3, "3 Credits")))
    }
}
