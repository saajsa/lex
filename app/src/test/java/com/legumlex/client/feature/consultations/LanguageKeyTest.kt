package com.legumlex.client.feature.consultations

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** REQ-072 D1: an untranslated language key is never shown as a message. */
class LanguageKeyTest {
    @Test fun keys_are_detected() {
        assertTrue(looksLikeLanguageKey("not_permission_to_perform_this_action"))
        assertTrue(looksLikeLanguageKey("no_permission"))
        assertTrue(looksLikeLanguageKey(" access_denied_2 "))
    }

    @Test fun sentences_and_single_words_are_not_keys() {
        assertFalse(looksLikeLanguageKey("You do not have permission to view consultations."))
        assertFalse(looksLikeLanguageKey("Forbidden"))
        assertFalse(looksLikeLanguageKey("forbidden"))
        assertFalse(looksLikeLanguageKey("Not_Permission"))
        assertFalse(looksLikeLanguageKey(""))
    }
}
