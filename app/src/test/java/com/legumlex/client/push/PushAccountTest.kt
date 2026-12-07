package com.legumlex.client.push

import com.legumlex.client.feature.board.AlertTarget
import com.legumlex.client.feature.board.alertTarget
import com.legumlex.client.feature.board.counselDeepLink
import com.legumlex.client.feature.board.parseUnread
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class PushAccountTest {
    @Test fun tokenProviderReadsTheTopLevelToken() {
        assertEquals("abc", ApiTokenProvider { mapOf("status" to true, "token" to "abc") }.fetchToken("contact-1"))
        assertEquals("def", beamsTokenFrom(mapOf("data" to mapOf("token" to "def"))))
    }

    @Test fun tokenProviderFailsQuietlyOnRefusalOrNoToken() {
        // A refusal (403, 503) surfaces as an exception the SDK reports as a failed sign-in; an answer with no token does the same.
        listOf<suspend (String) -> Map<String, Any?>>(
            { throw RuntimeException("HTTP 503 push_held") },
            { mapOf("status" to false, "code" to "push_off") },
            { mapOf("token" to " ") },
        ).forEach { f -> try { ApiTokenProvider(f).fetchToken("contact-1"); fail() } catch (_: Exception) { } }
    }

    @Test fun otherAccountMatch() {
        assertTrue(isForOtherAccount(mapOf("contact_id" to "7"), "9"))
        assertFalse(isForOtherAccount(mapOf("contact_id" to "9"), "9"))
        assertFalse(isForOtherAccount(mapOf("title" to "x"), "9"))
        assertFalse(isForOtherAccount(mapOf("contact_id" to "7"), ""))
    }

    @Test fun duplicateAlertIsSeenOnce() {
        assertTrue(SeenAlerts.firstTime("t-1")); assertFalse(SeenAlerts.firstTime("t-1")); assertTrue(SeenAlerts.firstTime(null))
    }

    @Test fun badgeParsing() {
        assertEquals(3, parseUnread(mapOf("unread" to 3.0)))
        assertEquals(2, parseUnread(mapOf("unread" to "2")))
        assertEquals(0, parseUnread(mapOf("items" to emptyList<Any>())))
        assertEquals(0, parseUnread(mapOf("unread" to -4)))
    }

    @Test fun newKindRoutes() {
        assertEquals(AlertTarget.Case(5), alertTarget("board/cases/5"))
        assertEquals(AlertTarget.Credits, alertTarget("board/credits"))
        assertEquals(AlertTarget.Profile, alertTarget("profile"))
        assertEquals(AlertTarget.Today, alertTarget("board"))
        assertEquals("legumlex://counsel/credits", counselDeepLink("board/credits"))
        assertEquals("legumlex://counsel/case/5", counselDeepLink("board/cases/5"))
    }
}
