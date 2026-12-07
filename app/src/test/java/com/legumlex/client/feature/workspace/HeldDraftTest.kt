package com.legumlex.client.feature.workspace

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.assertNull
import org.junit.Test

class HeldDraftTest {
    @Test fun no_draft_arrives_as_a_standing_that_has_not_started_and_is_not_held() {
        // What GET workspace really sends when the contact has no draft.
        val none = mapOf("started" to false, "reopened" to false, "documents" to emptyList<Any>(), "all_uploaded" to false, "codes" to false, "form" to emptyMap<String, Any>())
        assertNull(heldDraft(none))
        assertNull(heldDraft(null))
    }

    @Test fun a_started_draft_is_held_with_its_documents() {
        val d = mapOf("started" to true, "documents" to listOf(mapOf("type" to "bar_council_id", "label" to "Certificate", "uploaded" to true)))
        assertEquals("bar_council_id", heldDraft(d)!!.onb.documents.single().type)
    }

    // REQ-085 W8: POST workspace/document/remove answers {status, data: standing}, as workspace/document.
    @Test fun a_removed_certificate_leaves_the_card_empty_and_next_off() {
        val answer = mapOf("status" to true, "data" to mapOf("started" to true, "all_uploaded" to false,
            "documents" to listOf(mapOf("type" to "bar_council_id", "label" to "Certificate", "uploaded" to false))))
        val s = removedStanding(answer)
        val cert = s.onb.documents.single()
        assertEquals("bar_council_id", cert.type)
        assertFalse(cert.uploaded)          // the card goes back to Scan / Choose File
        assertFalse(s.onb.allUploaded)      // and Next is off until a new upload
    }

    @Test fun an_answer_without_a_standing_is_a_failure_not_an_empty_draft() {
        assertTrue(runCatching { removedStanding(mapOf("status" to true)) }.isFailure)
        assertTrue(runCatching { removedStanding(mapOf("status" to true, "data" to "x")) }.isFailure)
    }

}
