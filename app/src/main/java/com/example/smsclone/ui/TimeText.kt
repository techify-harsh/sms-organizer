package com.example.smsclone.ui

import android.content.Context
import com.example.smsclone.R
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

object TimeText {
    @Volatile var use24h: Boolean = false
    private val time12 = SimpleDateFormat("h:mm a", Locale.getDefault())
    private val time24 = SimpleDateFormat("HH:mm", Locale.getDefault())
    private val time: SimpleDateFormat get() = if (use24h) time24 else time12
    private val dayTime = SimpleDateFormat("EEE d MMM, h:mm a", Locale.getDefault())
    private val dayTime24 = SimpleDateFormat("EEE d MMM, HH:mm", Locale.getDefault())
    private val dateOnly = SimpleDateFormat("EEE, d MMM yyyy", Locale.getDefault())

    /** "Tue 4 Nov, 4:00 PM" for scheduled messages and reminders with a time. */
    fun dateTime(ms: Long): String = (if (use24h) dayTime24 else dayTime).format(Date(ms))
    fun longDate(ms: Long): String = dateOnly.format(Date(ms))
    fun fileStamp(): String = SimpleDateFormat("yyyyMMdd-HHmm", Locale.US).format(Date())
    private val dayMonth = SimpleDateFormat("d MMM", Locale.getDefault())
    private val dayMonthYear = SimpleDateFormat("d MMM yy", Locale.getDefault())
    private val weekdayDate = SimpleDateFormat("EEE, d MMM", Locale.getDefault())

    /** Thread row: time today, date otherwise. */
    fun rowStamp(ms: Long, now: Long = System.currentTimeMillis()): String = when {
        sameDay(ms, now) -> time.format(Date(ms))
        sameYear(ms, now) -> dayMonth.format(Date(ms))
        else -> dayMonthYear.format(Date(ms))
    }

    fun clock(ms: Long): String = time.format(Date(ms))

    fun dayLabel(context: Context, ms: Long, now: Long = System.currentTimeMillis()): String = when {
        sameDay(ms, now) -> context.getString(R.string.date_today)
        sameDay(ms, now - 86_400_000L) -> context.getString(R.string.date_yesterday)
        else -> weekdayDate.format(Date(ms))
    }

    /** Reminder dates: "today", "tomorrow" (in the app language), else "2 Nov" (with year when not this year). Used in notifications too. */
    fun dateLabel(context: Context, ms: Long, now: Long = System.currentTimeMillis()): String = when {
        sameDay(ms, now) -> context.getString(R.string.date_today_inline)
        sameDay(ms, now + 86_400_000L) -> context.getString(R.string.date_tomorrow_inline)
        sameYear(ms, now) -> dayMonth.format(Date(ms))
        else -> dayMonthYear.format(Date(ms))
    }

    fun isToday(ms: Long, now: Long = System.currentTimeMillis()) = sameDay(ms, now)
    fun isPast(ms: Long, now: Long = System.currentTimeMillis()) = ms < now && !sameDay(ms, now)

    fun dayKey(ms: Long): Long {
        val c = Calendar.getInstance().apply { timeInMillis = ms }
        return c.get(Calendar.YEAR) * 1000L + c.get(Calendar.DAY_OF_YEAR)
    }

    private fun sameDay(a: Long, b: Long) = dayKey(a) == dayKey(b)
    private fun sameYear(a: Long, b: Long): Boolean {
        val ca = Calendar.getInstance().apply { timeInMillis = a }
        val cb = Calendar.getInstance().apply { timeInMillis = b }
        return ca.get(Calendar.YEAR) == cb.get(Calendar.YEAR)
    }
}
