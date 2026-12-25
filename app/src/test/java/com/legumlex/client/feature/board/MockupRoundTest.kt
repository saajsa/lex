package com.legumlex.client.feature.board

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate

/** The Home, Calendar and court-waiting changes of 20 Dec 2026 (owner, from the mock-up). */
class MockupRoundTest {
    @Test fun oneTickAYear() {
        assertEquals(14, yearTicks(14)); assertEquals(1, yearTicks(0)); assertEquals(MAX_YEAR_TICKS, yearTicks(52)); assertEquals(0, yearTicks(null))   // not known: none
        assertEquals("14 years at the Bar", yearsLine(14)); assertEquals("1 year at the Bar", yearsLine(1))
    }

    @Test fun theWeekTurnsOnADragOrAFlick() {
        assertEquals(1, weekTurns(-100f, 400f, 0f, 2f))          // past 22% to the left: the next week
        assertEquals(-1, weekTurns(100f, 400f, 0f, 2f))
        assertEquals(0, weekTurns(-60f, 400f, 0f, 2f))           // short and slow: springs back
        assertEquals(1, weekTurns(-30f, 400f, -1000f, 2f))       // a flick
        assertEquals(0, weekTurns(-30f, 0f, -1000f, 2f))         // not measured yet
    }

    @Test fun aSecondQuickSwipeNeverSticksTheWeek() = runBlocking {
        val t = WeekTurner()
        assertEquals(WeekRelease.SpringBack, t.release(0)); assertFalse(t.turning)
        assertEquals(WeekRelease.Turn, t.release(1))
        assertEquals(WeekRelease.Ignore, t.release(1)); assertEquals(WeekRelease.Ignore, t.release(0))   // a swipe or a cancel while it turns
        var week = 0
        t.turn { week++ }
        assertEquals(1, week); assertFalse(t.turning)
        assertEquals(WeekRelease.Turn, t.release(-1))                                                    // the next swipe counts
        runCatching { t.turn { throw kotlinx.coroutines.CancellationException("cut short") } }
        assertFalse(t.turning); assertEquals(WeekRelease.Turn, t.release(1))                             // and after a turn cut short
    }

    @Test fun monthsAndDays() {
        val d = LocalDate.of(2026, 12, 20)
        assertEquals(LocalDate.of(2026, 11, 1), monthJump(d, -1)); assertEquals(LocalDate.of(2027, 1, 1), monthJump(d, 1))
        assertEquals(1, dayDirection(d, d.plusDays(3))); assertEquals(-1, dayDirection(d, d.minusDays(1))); assertEquals(0, dayDirection(null, d)); assertEquals(0, dayDirection(d, d))
    }

    /** The real OkHttp against a server on this computer that takes the second request, then goes away: OkHttp tries again by itself and is refused. */
    @Test fun aRequestSentThenLostIsNotNothingCharged() {
        val server = java.net.ServerSocket(0, 5, java.net.InetAddress.getLoopbackAddress())
        val url = "http://127.0.0.1:${server.localPort}/"
        val serving = kotlin.concurrent.thread {
            server.accept().use { s ->
                val lines = s.getInputStream().bufferedReader()
                fun request() { while (!lines.readLine().isNullOrEmpty()) Unit }
                request(); s.getOutputStream().apply { write("HTTP/1.1 200 OK\r\nContent-Length: 0\r\n\r\n".toByteArray()); flush() }
                request(); server.close()
            }
        }
        val http = okhttp3.OkHttpClient()
        fun post() = runCatching { http.newCall(okhttp3.Request.Builder().url(url).post(okhttp3.FormBody.Builder().build()).build()).execute().close() }
        assertEquals(true, post().isSuccess)
        val lost = post().exceptionOrNull()!!
        serving.join(5000)
        assertEquals("$lost ${lost.suppressed.toList()}", CourtFail.ConnectionBroke, courtFail(lost))
        val refused = post().exceptionOrNull()!!                                                         // nobody listens: never sent
        assertEquals("$refused ${refused.suppressed.toList()}", CourtFail.NoConnection, courtFail(refused))
    }

    @Test fun courtFailures() {
        assertEquals(CourtFail.NoAnswer, courtFail(java.net.SocketTimeoutException()))
        assertEquals(CourtFail.NoConnection, courtFail(java.net.UnknownHostException()))
        assertEquals(CourtFail.NoConnection, courtFail(java.net.ConnectException())); assertEquals(CourtFail.NoConnection, courtFail(java.net.NoRouteToHostException()))
        // Broken after it may have been sent: no promise that nothing was charged.
        listOf(java.net.SocketException("Connection reset"), java.io.EOFException(), java.io.IOException("unexpected end of stream"), javax.net.ssl.SSLException("closed"))
            .forEach { assertEquals(CourtFail.ConnectionBroke, courtFail(it)) }
        // OkHttp sent it, lost the connection, tried again and found no network: the first failure decides.
        assertEquals(CourtFail.ConnectionBroke, courtFail(java.net.UnknownHostException().apply { addSuppressed(java.net.SocketException("Connection reset")) }))
        assertEquals(CourtFail.NoConnection, courtFail(java.net.ConnectException().apply { addSuppressed(java.net.ConnectException()) }))
        assertNull(courtFailChip(CourtFail.ConnectionBroke)); assertEquals("Your Connection Dropped" to "Please try again soon. You won't be charged twice.", courtFailText(CourtFail.ConnectionBroke))
        assertEquals("No Answer Yet" to "Please check back again soon. You won't be charged twice.", courtFailText(CourtFail.NoAnswer))
        assertEquals("No Connection" to "Please check your connection and try again.", courtFailText(CourtFail.NoConnection))
        // The court's site is named only when the server says it was the court.
        assertEquals(CourtFail.CourtDown, serverFail(503, "ecourts_failed"))
        listOf("ecourts_off", "busy", null).forEach { assertEquals(CourtFail.ServerError, serverFail(503, it)) }
        assertEquals(CourtFail.ServerError, serverFail(500, null))
        assertNull(serverFail(422, "cnr")); assertNull(serverFail(402, "insufficient_credits")); assertNull(serverFail(null, null))
        assertEquals("The Court's Site Is Down" to "Please check back again. You haven't been charged.", courtFailText(CourtFail.CourtDown))
        assertEquals("Something Went Wrong" to "Please check back again.", courtFailText(CourtFail.ServerError))
        assertNull(courtFailChip(CourtFail.CourtDown)); assertNull(courtFailChip(CourtFail.ServerError))
        assertEquals("You Stopped Waiting" to "Nothing was added. If you try again soon, you won't be charged twice.", courtFailText(CourtFail.Stopped))
        assertNull(courtFail(IllegalStateException("refused")))
        assertEquals("Nothing Charged", courtFailChip(CourtFail.NoConnection)); assertNull(courtFailChip(CourtFail.NoAnswer))
    }
}
