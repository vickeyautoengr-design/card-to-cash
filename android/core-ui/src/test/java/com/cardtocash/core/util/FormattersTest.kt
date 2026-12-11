package com.cardtocash.core.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FormattersTest {
    @Test
    fun normalizeMobileInput_handlesIndianFormats() {
        assertEquals("+919876543210", Formatters.normalizeMobileInput("9876543210"))
        assertEquals("+919876543210", Formatters.normalizeMobileInput("+91 98765-43210"))
        assertNull(Formatters.normalizeMobileInput("12345"))
    }

    @Test
    fun rupeesInputToPaise_convertsAccurately() {
        assertEquals(100_000L, Formatters.rupeesInputToPaise("1000"))
        assertEquals(10_050L, Formatters.rupeesInputToPaise("100.50"))
        assertNull(Formatters.rupeesInputToPaise("-50"))
    }

    @Test
    fun containsSensitiveCardDigits_blocksCardNumbersAndCvv() {
        assertTrue(Formatters.containsSensitiveCardDigits("4111 2222 3333 4444"))
        assertTrue(Formatters.containsSensitiveCardDigits("CVV: 123"))
        assertFalse(Formatters.containsSensitiveCardDigits("SWP-2026-1001"))
    }
}
