package com.example.smsclone.data.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** S11 defaults, as Harsh chose them (29 Oct 2026): tab swipe stays on, rows slide after a hold, Delete asks first. */
class SettingsDefaultsTest {
    @Test
    fun swipeDefaults() {
        val p = Settings.Prefs()
        assertTrue(p.changeTabsOnSwipe)
        assertEquals(SwipeAction.MARK_READ, p.swipeLeft)
        assertEquals(SwipeAction.MOVE_TO, p.swipeRight)
        assertTrue(p.confirmSwipeDelete)
    }

    @Test
    fun groupModeDefaultIsBulk() = assertEquals(GroupMode.BULK, Settings.Prefs().groupMode)
}
