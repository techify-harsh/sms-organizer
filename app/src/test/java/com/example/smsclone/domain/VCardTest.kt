package com.example.smsclone.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class VCardTest {
    @Test
    fun oneContactTwoNumbers() {
        assertEquals(
            "BEGIN:VCARD\nVERSION:3.0\nFN:Ananya Rao\nTEL;TYPE=CELL:+919810012345\nTEL;TYPE=CELL:+912226540000\nEND:VCARD",
            VCard.build("Ananya Rao", listOf("+919810012345", "+912226540000")),
        )
    }

    @Test
    fun namesWithCommasAndSemicolonsAreEscaped() {
        val card = VCard.build("Rao, Ananya; Dr", listOf("9810012345"))
        assertTrue(card, card.contains("FN:Rao\\, Ananya\\; Dr\n"))
    }

    @Test
    fun repeatedAndBlankNumbersDropOutAndANamelessCardUsesTheNumber() {
        val card = VCard.build(" ", listOf("+919810012345", " ", "+919810012345"))
        assertEquals("BEGIN:VCARD\nVERSION:3.0\nFN:+919810012345\nTEL;TYPE=CELL:+919810012345\nEND:VCARD", card)
    }
}
