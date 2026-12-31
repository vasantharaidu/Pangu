package com.example

import com.example.util.UpiQrParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UpiQrParserTest {
    @Test
    fun parsesStandardUpiPayUriWithAmountAndNote() {
        val raw = "upi://pay?pa=teashop@okaxis&pn=Mazzi%20Tea+Shop&am=145.50&cu=INR&tn=Evening+tea&tr=TXN12345"
        val parsed = UpiQrParser.parse(raw)
        assertNotNull(parsed)
        parsed!!
        assertEquals("teashop@okaxis", parsed.upiId)
        assertEquals("Mazzi Tea Shop", parsed.payeeName)
        assertEquals(14550L, parsed.amountPaise)
        assertEquals("Evening tea", parsed.transactionNote)
        assertEquals("TXN12345", parsed.transactionRef)
        assertTrue(parsed.isInr)
        assertEquals("Evening tea", parsed.suggestedTitle())
        assertEquals("Dining & Chai", parsed.suggestedCategory())
        assertTrue(parsed.suggestedNotes().contains("UPI: teashop@okaxis"))
        assertTrue(parsed.suggestedNotes().contains("Ref: TXN12345"))
    }

    @Test
    fun parsesStaticMerchantQrWithoutAmount() {
        val raw = "UPI://PAY?pa=nilgiris.chennai@hdfcbank&pn=Nilgiris%20Supermarket&cu=INR"
        val parsed = UpiQrParser.parse(raw)
        assertNotNull(parsed)
        parsed!!
        assertEquals("nilgiris.chennai@hdfcbank", parsed.upiId)
        assertEquals("Nilgiris Supermarket", parsed.payeeName)
        assertNull(parsed.amountPaise)
        assertEquals("Nilgiris Supermarket", parsed.suggestedTitle())
        assertEquals("Groceries", parsed.suggestedCategory())
    }

    @Test
    fun parsesStandaloneVpaAndDetectsEmbeddedLink() {
        val vpa = UpiQrParser.parse("Ravi.Kumar@okicici")
        assertNotNull(vpa)
        assertEquals("ravi.kumar@okicici", vpa!!.upiId)
        assertNull(vpa.amountPaise)

        val embedded = UpiQrParser.parse("Pay now: upi://pay?pa=cab@ybl&pn=City%20Auto&am=240")
        assertNotNull(embedded)
        assertEquals(24000L, embedded!!.amountPaise)
        assertEquals("Travel & Auto", embedded.suggestedCategory())
    }

    @Test
    fun rejectsNonUpiLinksAndInvalidVpa() {
        assertNull(UpiQrParser.parse("https://evil.example.com/?pa=a@b&am=100"))
        assertNull(UpiQrParser.parse("upi://collect?pa=shop@okaxis&am=100"))
        assertNull(UpiQrParser.parse("upi://pay?pn=MissingVpa&am=50"))
        assertNull(UpiQrParser.parse("hello world"))
    }

    @Test
    fun flagsNonInrCurrency() {
        val parsed = UpiQrParser.parse("upi://pay?pa=shop@okaxis&am=10&cu=USD")
        assertNotNull(parsed)
        assertFalse(parsed!!.isInr)
    }
}
