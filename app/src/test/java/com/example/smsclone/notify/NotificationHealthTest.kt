package com.example.smsclone.notify

import android.app.NotificationManager
import com.example.smsclone.notify.NotificationHealth.Problem
import com.example.smsclone.notify.NotificationHealth.Signals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class NotificationHealthTest {
    private val healthy = Signals(
        permissionGranted = true, appEnabled = true, channelImportance = NotificationManager.IMPORTANCE_HIGH,
        channelShouldAlert = true, backgroundRestricted = false, posted = true, dndSilences = false,
    )

    @Test
    fun aHealthyPhoneHasNoProblem() {
        assertNull(NotificationHealth.diagnose(healthy))
        assertNull("not checked yet", NotificationHealth.diagnose(healthy.copy(posted = null)))
        assertNull("channel not created yet", NotificationHealth.diagnose(healthy.copy(channelImportance = null)))
    }

    @Test
    fun eachSwitchIsNamed() {
        assertEquals(Problem.PERMISSION, NotificationHealth.diagnose(healthy.copy(permissionGranted = false)))
        assertEquals(Problem.APP_BLOCKED, NotificationHealth.diagnose(healthy.copy(appEnabled = false)))
        assertEquals(Problem.CHANNEL_OFF, NotificationHealth.diagnose(healthy.copy(channelImportance = NotificationManager.IMPORTANCE_NONE)))
        assertEquals(Problem.CHANNEL_SILENT, NotificationHealth.diagnose(healthy.copy(channelImportance = NotificationManager.IMPORTANCE_LOW)))
        assertEquals(Problem.BACKGROUND_RESTRICTED, NotificationHealth.diagnose(healthy.copy(backgroundRestricted = true)))
        assertEquals(Problem.NOT_SHOWN, NotificationHealth.diagnose(healthy.copy(posted = false)))
        assertEquals(Problem.DND, NotificationHealth.diagnose(healthy.copy(dndSilences = true)))
    }

    @Test
    fun theSwitchThatStopsEverythingWins() {
        val everythingOff = Signals(false, false, NotificationManager.IMPORTANCE_NONE, true, true, false, true)
        assertEquals(Problem.PERMISSION, NotificationHealth.diagnose(everythingOff))
        assertEquals(Problem.CHANNEL_OFF, NotificationHealth.diagnose(everythingOff.copy(permissionGranted = true, appEnabled = true)))
        assertEquals("a hidden alert outranks DND", Problem.NOT_SHOWN, NotificationHealth.diagnose(healthy.copy(posted = false, dndSilences = true)))
    }

    @Test
    fun offersAreQuietOnPurpose() {
        val offers = healthy.copy(channelShouldAlert = false, channelImportance = NotificationManager.IMPORTANCE_LOW, dndSilences = true)
        assertNull(NotificationHealth.diagnose(offers))
        assertEquals("but still flagged when off", Problem.CHANNEL_OFF, NotificationHealth.diagnose(offers.copy(channelImportance = NotificationManager.IMPORTANCE_NONE)))
    }

    @Test
    fun phoneMakersMapToTheirGuide() {
        assertEquals(NotificationHealth.Maker.SAMSUNG, NotificationHealth.maker("samsung"))
        assertEquals(NotificationHealth.Maker.XIAOMI, NotificationHealth.maker("Redmi"))
        assertEquals(NotificationHealth.Maker.ONEPLUS_OPPO, NotificationHealth.maker("realme"))
        assertEquals(NotificationHealth.Maker.VIVO, NotificationHealth.maker("iQOO"))
        assertEquals(NotificationHealth.Maker.OTHER, NotificationHealth.maker("Google"))
    }
}
