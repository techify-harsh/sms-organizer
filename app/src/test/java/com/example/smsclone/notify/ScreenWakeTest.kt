package com.example.smsclone.notify

import com.example.smsclone.data.db.Category
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ScreenWakeTest {
    @Test
    fun peopleAndCodesWakeALockedPhoneWhenTheToggleIsOn() {
        assertTrue(ScreenWake.shouldWake(true, Category.PERSONAL, isOtp = false, muted = false, screenOn = false))
        assertTrue(ScreenWake.shouldWake(true, Category.TRANSACTIONS, isOtp = true, muted = false, screenOn = false))
    }

    @Test
    fun nothingElseWakes() {
        assertFalse("toggle off", ScreenWake.shouldWake(false, Category.PERSONAL, false, false, false))
        assertFalse("muted chat", ScreenWake.shouldWake(true, Category.PERSONAL, false, muted = true, screenOn = false))
        assertFalse("screen already on", ScreenWake.shouldWake(true, Category.PERSONAL, false, false, screenOn = true))
        assertFalse("an update that is not a code", ScreenWake.shouldWake(true, Category.TRANSACTIONS, isOtp = false, muted = false, screenOn = false))
        assertFalse("offers", ScreenWake.shouldWake(true, Category.PROMOTIONS, isOtp = false, muted = false, screenOn = false))
    }
}
