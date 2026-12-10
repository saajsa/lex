package com.legumlex.client.feature.auth

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** REQ-072 (debug button, more accounts): DEV_ACCOUNTS parsing. Test values only. */
class DevAccountsTest {
    @Test fun blank_gives_none() {
        assertTrue(parseDevAccounts("").isEmpty())
        assertTrue(parseDevAccounts("  ").isEmpty())
    }

    @Test fun one() {
        assertEquals(listOf(DevAccount("C1 Harpreet", "h@x.invalid", "pw1")), parseDevAccounts("C1 Harpreet|h@x.invalid|pw1"))
    }

    @Test fun several_in_order_with_spaces_and_a_trailing_separator() {
        val a = parseDevAccounts(" C1 Harpreet | h@x.invalid | pw1 ; C2 Neha|n@x.invalid|p|w2;")
        assertEquals(listOf("C1 Harpreet", "C2 Neha"), a.map { it.label })
        assertEquals("p|w2", a[1].password)
    }

    @Test fun malformed_entries_are_skipped() {
        val a = parseDevAccounts("NoPassword|a@x.invalid;|b@x.invalid|pw;Bad|not-an-email|pw;Good|g@x.invalid|pw")
        assertEquals(listOf("Good"), a.map { it.label })
    }

    @Test fun the_password_never_shows_in_text() {
        assertFalse(DevAccount("C1", "h@x.invalid", "secret-pw").toString().contains("secret-pw"))
    }

    @Test fun labels_with_commas_and_brackets_parse_whole() {
        assertEquals(listOf("Baljit Singh (Counsel, Punjab)"), parseDevAccounts("Baljit Singh (Counsel, Punjab)|b@x.invalid|pw").map { it.label })
    }

    @Test fun clients_and_counsel_are_grouped_only_when_both_are_there() {
        val c1 = DevAccount("C1 Harpreet", "h@x.invalid", "a")
        val k1 = DevAccount("Baljit Singh (Counsel, Punjab)", "b@x.invalid", "b")
        assertEquals(listOf("Clients" to listOf(c1), "Counsel" to listOf(k1)), devAccountGroups(listOf(k1, c1)))
        assertEquals(listOf(null to listOf(c1)), devAccountGroups(listOf(c1)))
        assertTrue(devAccountGroups(emptyList()).isEmpty())
    }
}
