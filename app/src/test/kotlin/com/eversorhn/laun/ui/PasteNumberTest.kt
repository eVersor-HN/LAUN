package com.eversorhn.laun.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class PasteNumberTest {
    @Test fun cleansCommonFormats() {
        assertEquals("+436601234567", phoneNumberFrom("+43 660 1234567"))
        assertEquals("+436601234567", phoneNumberFrom("tel:+43-660-123-45-67"))
        assertEquals("06641234567", phoneNumberFrom(" (0664) 123 45 67 \n"))
        assertEquals("+4917155501", phoneNumberFrom("+49 (171) 555.01"))
        assertEquals("*100#", phoneNumberFrom("*100#"))
        assertEquals("436601234567", phoneNumberFrom("Ruf an: 43 660 1234567+"))
    }

    @Test fun rejectsTextWithoutANumber() {
        assertEquals(null, phoneNumberFrom("hallo"))
        assertEquals(null, phoneNumberFrom("12"))
        assertEquals(null, phoneNumberFrom(""))
    }
}
