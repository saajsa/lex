package com.legumlex.client.feature.board

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** REQ-085 A7: board/today's `account` notice, shown as the web's account_notice.php shows it. */
class AccountNoticeTest {
    private fun today(account: Any?) = parseToday(mapOf("credits" to emptyMap<String, Any?>(), "account" to account))

    @Test fun the_notice_is_read_from_board_today() {
        val n = today(mapOf("state" to "suspended", "code" to "admin_suspended", "title" to "Paid Actions Are Paused", "message" to "The firm has paused paid actions.")).account!!
        assertEquals("suspended", n.state); assertEquals("Paid Actions Are Paused", n.title); assertEquals("The firm has paused paid actions.", n.message)
    }

    @Test fun no_notice_when_the_server_sends_none() {
        assertNull(today(null).account)
        assertNull(today(emptyMap<String, Any?>()).account)
        assertNull(today(mapOf("state" to "", "title" to "x")).account)
    }

    @Test fun the_summary_carries_it_too() {
        assertEquals("Paid Actions Are Suspended", parseSummary(mapOf("account" to mapOf("state" to "suspended", "title" to "Paid Actions Are Suspended", "message" to "M"))).account?.title)
        assertNull(parseSummary(emptyMap()).account)
    }

    @Test fun only_a_suspension_with_words_shows_as_on_the_web() {
        assertEquals("suspended", shownNotice(AccountNotice("suspended", "T", "M"))?.state)
        assertNull(shownNotice(AccountNotice("rejected", "T", "M")))
        assertNull(shownNotice(AccountNotice("suspended", "", "")))
        assertNull(shownNotice(null))
    }
}
