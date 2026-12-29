package com.legumlex.client.feature.signup

import com.legumlex.client.feature.lead.OnbDoc
import com.legumlex.client.feature.lead.OnbStanding
import com.legumlex.client.feature.lead.standingOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** REQ-158 step C: client sign up's decisions. */
class ClientSignUpLogicTest {
    private val types = listOf("individual" to "Individual", "nri" to "NRI", "pvt_ltd" to "Private Limited", "company" to "Company")
    private fun doc(type: String, required: Boolean = true, uploaded: Boolean = true, problem: String? = null, read: Boolean = true, kept: Boolean = false) =
        OnbDoc(type, type, "Server words", required, uploaded, kept, null, read, emptyList(), problem)
    private fun standing(type: String? = "individual", docs: List<OnbDoc> = listOf(doc("pan")), reopened: Boolean = false) =
        OnbStanding("a@example.org", "", types, type, docs, true, reopened, "")
    private fun review(vararg over: Pair<String, Any?>) = reviewOfClient(mapOf(
        "entity_type" to "individual", "given_name" to "Meera", "family_name" to "Kapoor", "pan_read" to "ABCDE1234F", "codes" to true,
        "details" to mapOf("address" to "Plot 12", "city" to "Mohali", "state" to "Punjab", "pincode" to "160071", "mobile" to "+919876543210"),
        "locked" to listOf("pan_number"), "sources" to mapOf("pan_number" to "PAN Card"), "consent" to "I confirm.") + over)
    private fun filled(r: ClientReview) = mutableMapOf<String, String>().also { fillFields(it, r) }

    @Test fun theGeneralCompanyKindIsNotOffered() { assertEquals(listOf("individual", "nri", "pvt_ltd"), kindsOf(standing()).map { it.first }) }

    @Test fun theServersNeedsAreKept() {
        val s = standingOf(mapOf("entity_types" to listOf(mapOf("value" to "nri", "label" to "NRI", "needs" to listOf("Passport")))))
        assertEquals(listOf("Passport"), s.needs["nri"])
    }

    @Test fun aDraftOfACounselIsTheOtherSides() {
        assertEquals(true, counselDraft(standing("advocate")))
        assertEquals(false, counselDraft(standing(null)))
    }

    @Test fun documentLinesAndReadiness() {
        assertEquals("Of the person or entity registering", docLine(doc("pan", uploaded = false)))
        assertEquals("Server words", docLine(doc("udyam", uploaded = false)))
        assertEquals("Read", docLine(doc("pan")))
        assertEquals("Saved", docLine(doc("pan", read = false)))
        assertEquals("On file", docLine(doc("pan", kept = true)))
        assertEquals("Replace this one", docLine(doc("pan", problem = "Not a PAN card.")))
        assertEquals(true, docsReady(standing(docs = listOf(doc("pan"), doc("oci", required = false, uploaded = false)))))
        assertEquals(false, docsReady(standing(docs = listOf(doc("pan"), doc("aadhaar", uploaded = false)))))
        assertEquals(false, docsReady(standing(docs = listOf(doc("pan", problem = "x")))))
    }

    @Test fun theReadingsFillTheFieldsButNotOverWhatWasTyped() {
        val f = mutableMapOf("city" to "Kharar", "firstname" to "Typed")
        fillFields(f, review("locked" to listOf("name", "firstname")))
        assertEquals("Kharar", f["city"])
        assertEquals("Meera", f["firstname"])
        assertEquals("9876543210", f["phonenumber"])
    }

    @Test fun anNrisCountryIsFoundByItsName() {
        val r = review("entity_type" to "nri", "details" to mapOf("country_name" to "Canada"), "countries" to listOf(mapOf("id" to 38.0, "name" to "Canada")))
        assertEquals("38", r.values["country"])
    }

    @Test fun whatIsMissingIsSaid() {
        assertEquals("Registered name is needed.", detailsProblem(mapOf(), "pvt_ltd", emptySet()))
        assertEquals("First name is needed.", detailsProblem(mapOf(), "individual", emptySet()))
        assertEquals("", detailsProblem(mapOf(), "individual", setOf("firstname", "lastname")))
        assertEquals("A pincode has six digits.", addressProblem(mapOf("address" to "a", "city" to "c", "zip" to "12", "state" to "s"), "individual", emptySet()))
        assertEquals("Country you live in is needed.", addressProblem(mapOf("address" to "a", "city" to "c"), "nri", emptySet()))
    }

    @Test fun whereADraftGoesOn() {
        val r = review()
        val f = filled(r)
        assertEquals(ClientScreen.Who, resumeScreen(standing(null), null, f, null))
        assertEquals(ClientScreen.Docs, resumeScreen(standing(docs = listOf(doc("pan", uploaded = false))), null, f, null))
        assertEquals(ClientScreen.Details, resumeScreen(standing(), r, f, null))
        assertEquals(ClientScreen.Address, resumeScreen(standing(), r, f, ClientScreen.Address))
        assertEquals(ClientScreen.Mobile, resumeScreen(standing(), r, f, ClientScreen.Code))
        assertEquals(ClientScreen.Confirm, resumeScreen(standing(), review("phone" to mapOf("verified" to mapOf("number" to "+919876543210"))), f, null))
        assertEquals(ClientScreen.Code, resumeScreen(standing(), review("phone" to mapOf("pending" to mapOf("number" to "+919876543210", "state" to "sent", "resend_in" to 40))), f, null))
        // Sent back: the firm's note and the files come first.
        assertEquals(ClientScreen.Docs, resumeScreen(standing(reopened = true), r, f, null))
        assertEquals(ClientScreen.Confirm, resumeScreen(standing(reopened = true), review("phone" to mapOf("record_verified" to true)), f, ClientScreen.Confirm))
    }

    @Test fun backAndTheStepLine() {
        assertNull(clientBack(ClientScreen.Docs, reopened = true, keepMobile = false))
        assertEquals(ClientScreen.Address, clientBack(ClientScreen.Confirm, false, keepMobile = true))
        assertEquals(ClientScreen.Mobile, clientBack(ClientScreen.Confirm, false, false))
        assertNull(clientNode(1, reopened = true))
        assertEquals(ClientScreen.Who, clientNode(1, false))
    }

    @Test fun whatIsSentLeavesOutWhatTheDocumentsFixAndTheNumberOnRecord() {
        val f = mapOf("firstname" to "Meera", "company" to "Kapoor", "city" to " Mohali ")
        val sent = submitFields(f, setOf("firstname", "company_name"), "+919876543210", keep = false)
        assertNull(sent["firstname"]); assertNull(sent["company"])
        assertEquals("Mohali", sent["city"]); assertEquals("1", sent["terms"]); assertEquals("+919876543210", sent["phonenumber"])
        assertNull(submitFields(f, emptySet(), "+919876543210", keep = true)["phonenumber"])
        // Never a number off a document.
        assertEquals(false, TYPED.any { it in setOf("pan_number", "gstin", "aadhaar", "passport") })
    }

    @Test fun aRefusalGoesBackToItsStep() {
        assertEquals(ClientScreen.Docs, clientRefused("document_pan"))
        assertEquals(ClientScreen.Mobile, clientRefused("phone_verify"))
        assertNull(clientRefused(""))
    }

    @Test fun aReadingNamesItsDocumentShortly() {
        assertEquals("Read from your registration", lockedNote(review("sources" to mapOf("gstin" to "Udyam or GST Registration")), "gstin"))
        assertEquals("Read from your document", lockedNote(review("sources" to mapOf<String, Any>()), "pan"))
    }
}
