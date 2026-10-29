package com.example.smsclone.notify

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** The person notification's Call button: the sender's number, else a mobile number in the SMS, else no button. */
class CallNumberTest {
    @Test
    fun phoneSenderIsDialled() = assertEquals("+919876543210", Notifier.callNumber("+919876543210", "hi"))

    @Test
    fun numberInTheTextWhenTheSenderIsNotAPhone() {
        assertEquals("9876543210", Notifier.callNumber("JM-ACMECO", "Call our agent on 98765 43210 today"))
        assertEquals("+919876543210", Notifier.callNumber("JM-ACMECO", "Ring +91-98765 43210"))
    }

    @Test
    fun noNumberNoButton() {
        assertNull(Notifier.callNumber("JM-ACMECO", "Your order 123456 has shipped"))
        assertNull(Notifier.callNumber("JM-ACMECO", "Account 12345678901234 credited"))
    }
}
