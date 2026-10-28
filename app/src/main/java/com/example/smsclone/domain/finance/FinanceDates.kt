package com.example.smsclone.domain.finance

import java.util.Calendar
import java.util.Locale
import java.util.TimeZone

/**
 * The date shapes Indian bank SMS use, day first: 27-10-26, 27/10/2026, 10-May-26, 10 SEP 25, 27/OCT/2026,
 * 5 September, 2026, 2026-10-27, and any of them with a time glued on (27-10-26:14:30:05, 27-10-26 02:30 PM).
 * A missing year is the one that puts the date nearest before [reference].
 */
object FinanceDates {
    val zone: TimeZone = TimeZone.getTimeZone("Asia/Kolkata")
    private const val DAY = 24 * 60 * 60 * 1000L

    private val months = listOf("jan", "feb", "mar", "apr", "may", "jun", "jul", "aug", "sep", "oct", "nov", "dec")
    private val iso = Regex("^(\\d{4})-(\\d{2})-(\\d{2})")
    private val dayFirst = Regex("^(\\d{1,2})[-/ ](\\d{1,2}|[A-Za-z]{3,9})(?:[-/ ,]+(\\d{2,4}))?")
    private val time = Regex("^(\\d{1,2}):(\\d{2})(?::(\\d{2}))?(?:\\s?([AaPp])[Mm]\\b)?")

    data class Parsed(val epochMs: Long, val hasTime: Boolean)

    fun parse(text: String, reference: Long): Parsed? {
        val t = text.trim()
        val y: Int; val m: Int; val d: Int; val rest: String
        val isoM = iso.find(t)
        if (isoM != null) {
            y = isoM.groupValues[1].toInt(); m = isoM.groupValues[2].toInt(); d = isoM.groupValues[3].toInt()
            rest = t.substring(isoM.range.last + 1)
        } else {
            val dm = dayFirst.find(t) ?: return null
            d = dm.groupValues[1].toInt()
            val mon = dm.groupValues[2]
            m = mon.toIntOrNull() ?: (months.indexOf(mon.take(3).lowercase(Locale.ROOT)) + 1)
            val yy = dm.groupValues[3]
            y = when {
                yy.isEmpty() -> -1
                yy.length == 2 -> 2000 + yy.toInt()
                yy.length == 4 -> yy.toInt()
                else -> return null
            }
            rest = t.substring(dm.range.last + 1) // "27-10-26:14:30:05" glues the time on with a colon
        }
        if (m !in 1..12 || d !in 1..31) return null
        val cal = Calendar.getInstance(zone, Locale.ROOT)
        cal.clear()
        cal.set(if (y > 0) y else yearOf(reference), m - 1, d, 0, 0, 0)
        if (cal.get(Calendar.DAY_OF_MONTH) != d) return null
        var hasTime = false
        time.find(rest.trimStart(':', ' '))?.let { tm ->
            var h = tm.groupValues[1].toInt()
            val min = tm.groupValues[2].toInt()
            val s = tm.groupValues[3].toIntOrNull() ?: 0
            val ap = tm.groupValues[4].lowercase(Locale.ROOT)
            if (ap == "p" && h < 12) h += 12
            if (ap == "a" && h == 12) h = 0
            if (h in 0..23 && min in 0..59) {
                cal.set(Calendar.HOUR_OF_DAY, h); cal.set(Calendar.MINUTE, min); cal.set(Calendar.SECOND, s); hasTime = true
            }
        }
        var ms = cal.timeInMillis
        if (y < 0 && ms > reference + 2 * DAY) {
            cal.add(Calendar.YEAR, -1); ms = cal.timeInMillis
        }
        return Parsed(ms, hasTime)
    }

    /**
     * When the money moved: the SMS's own date when it names the same day (the SMS time is exact), the named date when
     * it is plausibly earlier (late delivery, a statement of last week), else the SMS date. A garbled or far date never wins.
     */
    fun eventDate(text: String?, smsDate: Long): Long {
        val p = text?.let { parse(it, smsDate) } ?: return smsDate
        if (sameDay(p.epochMs, smsDate)) return smsDate
        if (p.epochMs > smsDate + 2 * DAY || p.epochMs < smsDate - 400 * DAY) return smsDate
        return p.epochMs
    }

    /** A due date: may be weeks ahead of the SMS. */
    fun dueDate(text: String?, smsDate: Long): Long? {
        val p = text?.let { parse(it, smsDate + 90 * DAY) } ?: return null
        return p.epochMs.takeIf { it > smsDate - 60 * DAY && it < smsDate + 120 * DAY }
    }

    fun sameDay(a: Long, b: Long): Boolean {
        val ca = Calendar.getInstance(zone).apply { timeInMillis = a }
        val cb = Calendar.getInstance(zone).apply { timeInMillis = b }
        return ca.get(Calendar.YEAR) == cb.get(Calendar.YEAR) && ca.get(Calendar.DAY_OF_YEAR) == cb.get(Calendar.DAY_OF_YEAR)
    }

    /** The India-time calendar day, for "same day" comparisons. */
    fun dayOf(ms: Long): Int = Calendar.getInstance(zone).apply { timeInMillis = ms }.let { it.get(Calendar.YEAR) * 1000 + it.get(Calendar.DAY_OF_YEAR) }

    private fun yearOf(ms: Long) = Calendar.getInstance(zone).apply { timeInMillis = ms }.get(Calendar.YEAR)
}
