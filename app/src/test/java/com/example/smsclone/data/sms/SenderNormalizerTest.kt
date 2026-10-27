package com.example.smsclone.data.sms

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The compose To field turns typed text into a chip only when it is dialable; anything else shows the danger helper. */
class SenderNormalizerTest {
    @Test
    fun dialableNumbers() {
        listOf("9810012345", "098100 12345", "+91 98100 12345", "+91-98100-12345", "(022) 2345 6789", "57575", "123").forEach {
            assertTrue("should be dialable: $it", SenderNormalizer.isDialable(it))
        }
    }

    @Test
    fun notDialable() {
        listOf("", "12", "98a12", "Ananya", "98100+12345", "1234567890123456", "9810012345#", "  ").forEach {
            assertFalse("should not be dialable: $it", SenderNormalizer.isDialable(it))
        }
    }

    @Test
    fun chipsResolveToE164() {
        assertEquals("+919810012345", SenderNormalizer.e164("098100 12345"))
        assertEquals("+919810012345", SenderNormalizer.e164("+91 98100 12345"))
        assertEquals("57575", SenderNormalizer.e164("57575"))
    }

    @Test
    fun groupFamilyIsTheSortedMemberSet() {
        val a = SenderNormalizer.groupFamily(listOf("+919820054321", "9810012345"))
        val b = SenderNormalizer.groupFamily(listOf("098100 12345", "+91 98200 54321", "9820054321"))
        assertEquals("grp:+919810012345,+919820054321", a)
        assertEquals(a, b)
        assertTrue(SenderNormalizer.isGroup(a))
        assertEquals(listOf("+919810012345", "+919820054321"), SenderNormalizer.groupMembers(a))
        // The provider row's address for a group is its members joined by ","; it normalizes to the same family.
        val sender = SenderNormalizer.normalize("+919820054321,+919810012345")
        assertEquals(a, sender.family)
        assertFalse(sender.isPhone)
    }
}
