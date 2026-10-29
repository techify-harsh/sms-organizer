package com.example.smsclone.ui.conversation

import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Calendar

/** A chat opens at its last row, which sits below every day separator, not at "number of messages". */
class ConversationListIndexTest {
    private fun noonDaysAgo(days: Int): Long = Calendar.getInstance().apply {
        add(Calendar.DAY_OF_YEAR, -days); set(Calendar.HOUR_OF_DAY, 12); set(Calendar.MINUTE, 0)
    }.timeInMillis

    private fun msg(id: Long, at: Long) = MessageUi(id, "m$id", at, outgoing = false, failed = false, pending = false, otpCode = null, starred = false)

    @Test
    fun manyDays_lastRowCountsEverySeparator() {
        val messages = (60 downTo 1).mapIndexed { i, d -> msg(i + 1L, noonDaysAgo(d)) } // one a day for 60 days
        // 60 messages + 60 separators: the spacer is row 120. The old target, messages + 1 = 61, was mid-chat.
        assertEquals(120, lastItemIndex(messages, scheduledCount = 0))
        assertEquals(itemIndexOf(messages, 60L) + 1, lastItemIndex(messages, 0))
    }

    @Test
    fun oneDay_andScheduledSends() {
        val base = noonDaysAgo(0)
        val messages = (1..5).map { msg(it.toLong(), base + it * 60_000L) }
        assertEquals(6, lastItemIndex(messages, 0)) // 1 separator + 5 messages, spacer at 6
        assertEquals(8, lastItemIndex(messages, 2))
    }

    @Test
    fun empty() {
        assertEquals(0, lastItemIndex(emptyList(), 0))
    }
}
