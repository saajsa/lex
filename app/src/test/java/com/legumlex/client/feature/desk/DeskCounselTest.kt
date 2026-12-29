package com.legumlex.client.feature.desk

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** REQ-014 014.9: the desk's wish rules, the fixed offers and the forms' hrefs (opening an account is the entry window's, REQ-158). */
class DeskCounselTest {
    // The server's own lists (lexon Enrolment).
    private val account = listOf("\\b(open|create|start)\\b.{0,20}\\baccount\\b", "\\bbecome (a )?client\\b", "\\bsign ?up\\b", "\\bregister (me|myself|with (you|the firm))\\b")
    private val counsel = listOf(
        "\\b(register|join|sign ?up|sign (me )?up|enrol|enroll|onboard)\\b.{0,25}\\bas\\s+(an?\\s+|the\\s+)?(counsel|advocate|lawyer|attorney)\\b",
        "\\b(counsel|advocate)\\s+(workspace|account|registration|sign ?up)\\b",
    )
    private val client = listOf("\\bbecome (a )?client\\b", "\\bclient account\\b", "\\bas (a )?client\\b")

    private fun wish(text: String, counselOn: Boolean = true, signUp: Boolean = true) = deskWish(text, account, counsel, client, counselOn, signUp)

    @Test fun aClearCounselWishIsCounsels() { assertEquals(WishKind.Counsel, wish("register me as an advocate")) }
    @Test fun aClearClientWishIsClients() { assertEquals(WishKind.Client, wish("I want to open an account")) }
    @Test fun explicitClientWordsWin() { assertEquals(WishKind.Client, wish("open a client account for my advocate")) }
    @Test fun aWishThatNamesACounselIsUnsure() { assertEquals(WishKind.Unsure, wish("open an account to hire an advocate")) }
    @Test fun anythingElseIsNothing() { assertEquals(WishKind.None, wish("my landlord will not return the deposit")) }
    @Test fun bankAccountsAreNotOurs() { assertEquals(WishKind.None, wish("open a bank account")) }

    @Test fun withCounselOffACounselWishIsThePointerToTheForm() {
        assertEquals(WishKind.CounselForm, wish("register me as an advocate", counselOn = false))
        // An unsure one is a client's, as before; a client wish is unchanged.
        assertEquals(WishKind.Client, wish("open an account to hire an advocate", counselOn = false))
        assertEquals(WishKind.Client, wish("I want to open an account", counselOn = false))
    }

    @Test fun withClientSignUpShutAClientWishIsNotTakenUpButAnUnsureOneIsAsked() {
        assertEquals(WishKind.None, wish("I want to open an account", signUp = false))
        assertEquals(WishKind.Unsure, wish("open an account to hire an advocate", signUp = false))
        assertEquals(WishKind.Counsel, wish("register me as an advocate", signUp = false))
    }

    @Test fun theFormsHrefsOpenTheirOwnScreens() {
        assertEquals(ChipTarget.ClientForm, chipTarget("app:lead_onboard"))
        assertEquals(ChipTarget.CounselForm, chipTarget("app:lead_counsel"))
        assertEquals(ChipTarget.Url("https://example.test/x"), chipTarget("https://example.test/x"))
    }

    @Test fun theFixedTurnsOfTheDeskConfigOfferTheWindowsSignUps() {
        val offer = fixedTurn(mapOf("step" to "counsel_offer", "say" to listOf("Shall we?"), "chips" to listOf(mapOf("id" to "open_counsel", "label" to "Register As Counsel"), mapOf("id" to "decline", "label" to "No, I Have A Question"))))
        assertEquals(listOf("open_counsel", "decline"), offer?.chips?.map { it.id })
        val forms = fixedTurn(mapOf("step" to "forms", "say" to listOf("Here are the forms."), "chips" to listOf(
            mapOf("id" to "forms_client", "label" to "Open An Account", "href" to "app:lead_onboard"),
            mapOf("id" to "forms_counsel", "label" to "Register As Counsel", "href" to "app:lead_counsel"),
        )))
        assertEquals(listOf("app:lead_onboard", "app:lead_counsel"), forms?.chips?.map { it.href })
        // Every button leads to the entry window's sign ups, or back to the question.
        assertEquals(listOf("to_counsel", "no_account"), offer!!.chips.map(::fixedAction))
        assertEquals(listOf("to_client", "to_counsel"), forms!!.chips.map(::fixedAction))
        assertEquals("to_client", fixedAction(FixedChip("clarify:client", "I am a client")))
        assertNull(fixedTurn(null)); assertNull(fixedTurn(emptyMap()))
    }

    @Test fun theGuestAnswerCarriesTheCounselWishTheClarifyAndTheForms() {
        val counselWish = parseGuestReply(mapOf("reply" to "Sign in.", "counsel" to true, "account" to true, "sign_in" to true))!!
        assertTrue(counselWish.counsel); assertTrue(counselWish.signIn)
        // The clarifying question never sends the visitor to sign in: the text box stays.
        val clarify = parseGuestReply(mapOf("reply" to "Client or advocate?", "clarify" to true, "sign_in" to true))!!
        assertTrue(clarify.clarify); assertFalse(clarify.signIn)
        val forms = parseGuestReply(mapOf("reply" to "Use a form.", "forms" to listOf(mapOf("label" to "Open An Account", "href" to "app:lead_onboard"), mapOf("label" to "Register As Counsel", "href" to "app:lead_counsel"))))!!
        assertEquals(listOf("Open An Account" to "app:lead_onboard", "Register As Counsel" to "app:lead_counsel"), forms.forms)
        assertFalse(forms.signIn)
        // A plain answer is as before.
        assertFalse(parseGuestReply(mapOf("reply" to "Hello", "left" to 1.0))!!.counsel)
        assertNull(parseGuestReply(mapOf("reply" to "")))
    }
}
