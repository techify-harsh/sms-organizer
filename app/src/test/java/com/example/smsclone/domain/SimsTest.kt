package com.example.smsclone.domain

import com.example.smsclone.domain.Sims.Sim
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SimsTest {
    private val two = listOf(Sim(11, 0, "Jio"), Sim(22, 1, "Airtel"))
    private val one = listOf(Sim(11, 0, "Jio"))

    @Test
    fun oneSimHidesEverything() {
        assertNull(Sims.numberFor(one, 11))
        assertNull(Sims.pick(one, 11, 11))
        assertNull(Sims.next(one, 11))
    }

    @Test
    fun labelsFollowTheSlot() {
        assertEquals(1, Sims.numberFor(two, 11))
        assertEquals(2, Sims.numberFor(two, 22))
        assertNull("unknown SIM, e.g. rows from before v6", Sims.numberFor(two, -1))
    }

    @Test
    fun replyGoesOutTheWayTheChatCameIn() {
        assertEquals(22, Sims.pick(two, lastIncomingSubId = 22, systemDefault = 11))
        assertEquals("no incoming yet: the phone default", 11, Sims.pick(two, -1, 11))
        assertEquals("default not in the list", 11, Sims.pick(two, -1, 99))
    }

    @Test
    fun switchingCycles() {
        assertEquals(22, Sims.next(two, 11))
        assertEquals(11, Sims.next(two, 22))
    }
}
