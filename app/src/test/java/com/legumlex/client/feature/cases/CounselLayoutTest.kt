package com.legumlex.client.feature.cases

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** REQ-068: the counsel on record, laid out as the redesign says. */
class CounselLayoutTest {
    private fun c(name: String, lead: Boolean = false, photo: String? = null, intro: String = "", designation: String = "") =
        CounselOnRecord(name = name, honorific = "", designation = designation, intro = intro, photoUrl = photo, lead = lead)

    @Test fun oneOrTwoCounselAreCardsEach() {
        assertEquals(1, counselLayout(listOf(c("A", lead = true))).cards.size)
        val two = counselLayout(listOf(c("A", lead = true), c("B")))
        assertEquals(listOf("A", "B"), two.cards.map { it.name })
        assertTrue(two.rows.isEmpty())
        assertTrue(counselLayout(emptyList()).cards.isEmpty())
    }

    @Test fun threeOrMoreAreTheLeadsCardAndTheRestAsRowsInOrder() {
        val four = counselLayout(listOf(c("A"), c("B", lead = true), c("C"), c("D")))
        assertEquals(listOf("B"), four.cards.map { it.name })
        assertEquals(listOf("A", "C", "D"), four.rows.map { it.name })
    }

    @Test fun withoutALeadTheFirstTakesTheCard() {
        val three = counselLayout(listOf(c("A"), c("B"), c("C")))
        assertEquals(listOf("A"), three.cards.map { it.name })
        assertEquals(listOf("B", "C"), three.rows.map { it.name })
    }

    @Test fun messageOnlyOnTheLeadAndOnlyWithAnOriginConsultation() {
        assertEquals("77", counselMessage(c("A", lead = true), "77"))
        assertNull(counselMessage(c("A", lead = true), null))
        assertNull(counselMessage(c("A", lead = true), " "))
        assertNull(counselMessage(c("B"), "77"))
    }

    @Test fun salutationsReadAsWords() {
        assertEquals("Advocate", counselSalutation("Adv."))
        assertEquals("Senior Advocate", counselSalutation("Sr. Adv"))
        assertEquals("Dr.", counselSalutation(" Dr. "))
        assertEquals("", counselSalutation(""))
    }
}
