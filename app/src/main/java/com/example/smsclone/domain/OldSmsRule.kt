package com.example.smsclone.domain

import com.example.smsclone.data.db.Category
import com.example.smsclone.data.db.MessageMeta
import com.example.smsclone.data.db.ThreadMeta
import java.time.Instant
import java.time.ZoneId

/**
 * Message rules › Clear old messages (Harsh, 29 Oct 2026): every day, messages older than 3, 6 or 12 months in the
 * ticked tabs go to the Recycle bin. Starred messages stay. A tab is a thread's category, archived chats included.
 * The choice is pure here so it can be tested on the JVM; the job is `OldSms` in work/Workers.kt.
 */
object OldSmsRule {
    /** In the order the tabs show. */
    val TABS = listOf(Category.PERSONAL, Category.FINANCE, Category.TRANSACTIONS, Category.PROMOTIONS)
    val MONTHS = listOf(3, 6, 12)
    /** Harsh's ask: "delete messages over a year old in transactions and updates". */
    val DEFAULT_TABS = setOf(Category.FINANCE, Category.TRANSACTIONS)
    const val DEFAULT_MONTHS = 12

    fun cleanTabs(tabs: Set<String>): Set<String> = tabs.filterTo(LinkedHashSet()) { it in TABS }
    fun cleanMonths(months: Int?): Int = if (months in MONTHS) months!! else DEFAULT_MONTHS

    /** Calendar months back from [now] in the phone's zone, so "3 months" on 31 May is 28 or 29 Feb, not 1 Mar. */
    fun cutoff(now: Long, months: Int, zone: ZoneId = ZoneId.systemDefault()): Long =
        Instant.ofEpochMilli(now).atZone(zone).minusMonths(months.toLong()).toInstant().toEpochMilli()

    fun threadsIn(threads: List<ThreadMeta>, tabs: Set<String>): List<Long> = threads.filter { it.category in tabs }.map { it.threadId }

    /** Unstarred messages received strictly before [cutoff]. */
    fun pick(messages: List<MessageMeta>, cutoff: Long): List<Long> = messages.filter { !it.starred && it.receivedAt < cutoff }.map { it.smsId }

    /** True when going from one choice to another can clear more: a tab added or a shorter age. Those ask first. */
    fun widens(fromTabs: Set<String>, fromMonths: Int, toTabs: Set<String>, toMonths: Int): Boolean =
        !fromTabs.containsAll(toTabs) || toMonths < fromMonths
}
