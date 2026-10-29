package com.example.smsclone.domain

import com.example.smsclone.data.db.Category
import com.example.smsclone.data.db.CategorySource
import com.example.smsclone.data.db.MessageMeta
import com.example.smsclone.data.db.ThreadMeta
import com.example.smsclone.data.settings.Settings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId

/** Message rules › Clear old messages: which age, which tabs, which messages. */
class OldSmsRuleTest {
    private val ist = ZoneId.of("Asia/Kolkata")
    private fun at(y: Int, m: Int, d: Int, h: Int = 12) = LocalDateTime.of(y, m, d, h, 0).atZone(ist).toInstant().toEpochMilli()

    private fun thread(id: Long, category: String, archived: Boolean = false) = ThreadMeta(
        threadId = id, senderFamily = "f$id", displayName = "T$id", address = "a$id", category = category,
        categorySource = CategorySource.DEFAULT, archived = archived, lastMessageAt = 0, snippet = "", createdAt = 0, updatedAt = 0,
    )

    private fun msg(id: Long, threadId: Long, at: Long, starred: Boolean = false) = MessageMeta(
        smsId = id, threadId = threadId, address = "a$threadId", receivedAt = at, direction = "in", starred = starred, bodyHash = "h$id", createdAt = at,
    )

    @Test
    fun offUntilTurnedOn_defaultsAreTransactionsAndUpdatesOverAYear() {
        val p = Settings.Prefs()
        assertFalse(p.clearOldOn)
        assertEquals(setOf(Category.FINANCE, Category.TRANSACTIONS), p.clearOldTabs)
        assertEquals(12, p.clearOldMonths)
    }

    @Test
    fun cutoffIsCalendarMonthsBack() {
        val now = at(2026, 10, 29)
        assertEquals(at(2026, 7, 29), OldSmsRule.cutoff(now, 3, ist))
        assertEquals(at(2026, 4, 29), OldSmsRule.cutoff(now, 6, ist))
        assertEquals(at(2025, 10, 29), OldSmsRule.cutoff(now, 12, ist))
        // 31 May minus three months has no 31 Feb: it lands on the last day of February.
        assertEquals(at(2026, 2, 28), OldSmsRule.cutoff(at(2026, 5, 31), 3, ist))
    }

    @Test
    fun onlyTickedTabs_archivedIncluded() {
        val threads = listOf(
            thread(1, Category.PERSONAL), thread(2, Category.FINANCE), thread(3, Category.TRANSACTIONS),
            thread(4, Category.PROMOTIONS), thread(5, Category.FINANCE, archived = true),
        )
        assertEquals(listOf(2L, 3L, 5L), OldSmsRule.threadsIn(threads, setOf(Category.FINANCE, Category.TRANSACTIONS)))
        assertEquals(listOf(4L), OldSmsRule.threadsIn(threads, setOf(Category.PROMOTIONS)))
        assertEquals(emptyList<Long>(), OldSmsRule.threadsIn(threads, emptySet()))
    }

    @Test
    fun oldUnstarredGo_starredAndNewStay() {
        val cutoff = at(2025, 10, 29)
        val messages = listOf(
            msg(10, 2, at(2024, 1, 1)), // old: goes
            msg(11, 2, at(2024, 1, 2), starred = true), // old but starred: stays
            msg(12, 2, cutoff), // exactly at the cutoff: not older, stays
            msg(13, 2, cutoff - 1), // a millisecond older: goes
            msg(14, 2, at(2026, 10, 1)), // new: stays
        )
        assertEquals(listOf(10L, 13L), OldSmsRule.pick(messages, cutoff))
    }

    @Test
    fun askFirstOnlyWhenTheChoiceClearsMore() {
        val fu = setOf(Category.FINANCE, Category.TRANSACTIONS)
        assertTrue("a tab added", OldSmsRule.widens(fu, 12, fu + Category.PROMOTIONS, 12))
        assertTrue("a shorter age", OldSmsRule.widens(fu, 12, fu, 6))
        assertFalse("a tab taken off", OldSmsRule.widens(fu, 12, setOf(Category.FINANCE), 12))
        assertFalse("a longer age", OldSmsRule.widens(fu, 3, fu, 12))
        assertFalse("no change", OldSmsRule.widens(fu, 6, fu, 6))
    }

    @Test
    fun storedValuesAreCleaned() {
        assertEquals(12, OldSmsRule.cleanMonths(null))
        assertEquals(12, OldSmsRule.cleanMonths(7))
        assertEquals(3, OldSmsRule.cleanMonths(3))
        assertEquals(setOf(Category.PERSONAL), OldSmsRule.cleanTabs(setOf(Category.PERSONAL, "starred", "bogus")))
    }
}
