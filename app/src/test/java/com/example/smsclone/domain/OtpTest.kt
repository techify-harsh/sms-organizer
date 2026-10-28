package com.example.smsclone.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class OtpTest {
    @Test
    fun usualIndianWordings() {
        assertEquals("482913", Otp.find("<#> 482913 is your OTP for login. Do not share. FA+9qCX9VSu"))
        assertEquals("775533", Otp.find("Your OTP for login is 775533. Valid for 5 min."))
        assertEquals("4521", Otp.find("Use verification code 4521 to sign in"))
    }

    @Test
    fun brandCodesAndTheWebOtpLine() {
        assertEquals("629104", Otp.find("629104 is your Amazon code. @amazon.in #629104"))
        assertEquals("381920", Otp.find("G-381920 is your Google verification code."))
        assertEquals("552211", Otp.find("Sign in to Example\n\n@example.com #552211"))
    }

    @Test
    fun amountsAndReferencesAreNotCodes() {
        assertNull(Otp.find("Rs.2,450.00 debited from a/c **1234 on 26-10-26. Ref 123456789"))
        assertNull(Otp.find("Your order 4521 has shipped"))
    }
}
