package com.legumlex.client.feature.finance

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PayFirstTest {
    private val token = "0123456789abcdef0123456789abcdef"

    @Test fun tokenIsReadFromThePayUrl() =
        assertEquals(token, payTokenIn("https://dev.example/cases/pay/$token"))

    @Test fun noTokenFallsBackToTheUrlFlow() {
        assertNull(payTokenIn("https://dev.example/invoice/12/abcDEF"))
        assertNull(payTokenIn("https://dev.example/cases/landing/lead_pay/$token$token"))
        assertEquals(12, CheckoutActivity.invoiceIn("https://dev.example/invoice/12/abcDEF"))
    }

    @Test fun invoiceIdIsNullUntilPaid() {
        assertNull(payfirstInvoiceId(mapOf("data" to mapOf("invoice_id" to null))))
        assertNull(payfirstInvoiceId(mapOf("data" to mapOf("invoice_id" to 0))))
        assertNull(payfirstInvoiceId(emptyMap()))
        assertEquals(41, payfirstInvoiceId(mapOf("data" to mapOf("invoice_id" to 41.0))))
    }

    @Test fun aRazorpaySheetThatEndedPromisesNothing() {
        listOf(0, 2, 99).forEach { assertEquals("Your payment isn't confirmed yet. Please check the invoice before you pay again.", razorpayFailText(it, payFirst = false, lead = false)) }
        assertEquals("Your payment isn't confirmed yet. Please check your invoices before you pay again.", razorpayFailText(0, payFirst = true, lead = false))
        assertEquals("Your payment isn't confirmed yet. Please check My Enquiries before you pay again.", razorpayFailText(0, payFirst = true, lead = true))
        listOf(3, 6, 7, 8).forEach { assertEquals("The payment page couldn't open. Please try again.", razorpayFailText(it, payFirst = false, lead = false)) }
    }

    @Test fun paywallRoutesPayLinksNativelyAndLabelsThemFee() {
        assertEquals(true, com.legumlex.client.feature.board.opensNativeCheckout("https://dev.example/cases/pay/$token"))
        assertEquals(true, com.legumlex.client.feature.board.opensNativeCheckout("https://dev.example/invoice/12/abcDEF"))
        assertEquals(false, com.legumlex.client.feature.board.opensNativeCheckout("https://dev.example/plans"))
    }
}
