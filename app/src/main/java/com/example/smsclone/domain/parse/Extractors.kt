package com.example.smsclone.domain.parse

import java.util.Calendar
import java.util.Locale
import java.util.TimeZone

/** Shared amount, date, reference and link extraction for every parser. Indian formats first. */
object Extractors {

    val zone: TimeZone = TimeZone.getTimeZone("Asia/Kolkata")

    // Rs 999, Rs.1,234.00, INR 3,210.50, ₹ 456, Rs 999/-
    private val amount = Regex("(?:rs\\.?|inr|₹)\\s*([0-9][0-9,]*(?:\\.[0-9]{1,2})?)(?:/-)?", RegexOption.IGNORE_CASE)
    private val amountTrailing = Regex("([0-9][0-9,]*(?:\\.[0-9]{1,2})?)\\s*(?:rs\\.?|inr|₹)", RegexOption.IGNORE_CASE)

    /** Amount in paise. Prefers the amount that follows one of the hint words; else the first amount. */
    fun amountPaise(body: String, hints: List<String> = emptyList()): Long? {
        val lower = body.lowercase(Locale.ROOT)
        for (hint in hints) {
            val at = lower.indexOf(hint)
            if (at < 0) continue
            val after = body.substring(at)
            amount.find(after)?.let { return toPaise(it.groupValues[1]) }
        }
        amount.find(body)?.let { return toPaise(it.groupValues[1]) }
        amountTrailing.find(body)?.let { return toPaise(it.groupValues[1]) }
        return null
    }

    private fun toPaise(s: String): Long? {
        val clean = s.replace(",", "")
        val value = clean.toDoubleOrNull() ?: return null
        return Math.round(value * 100)
    }

    private val months = listOf("jan", "feb", "mar", "apr", "may", "jun", "jul", "aug", "sep", "oct", "nov", "dec")

    // 02-Nov-26, 02 Nov 2026, 02-NOV-2026, 2nd Nov, 26Oct26, 28 Oct, 2026
    private val dayMonthName = Regex(
        "\\b(\\d{1,2})(?:st|nd|rd|th)?[-/ .]?\\s*([A-Za-z]{3,9})\\.?(?:[-/ ,']+(\\d{2,4}))?\\b",
    )
    // 10-11-2026, 15/11/26, 10.11.2026  (day first, as Indian senders write it)
    private val dayMonthNum = Regex("\\b(\\d{1,2})[-/.](\\d{1,2})[-/.](\\d{2,4})\\b")
    // 2026-11-10
    private val isoDate = Regex("\\b(20\\d{2})-(\\d{2})-(\\d{2})\\b")

    data class Found(val epochMs: Long, val index: Int)

    /**
     * The due date: the first date after one of the hint words ("due", "last date", "by", "before"),
     * else the first date in the message. Missing year means the next occurrence from [now].
     */
    fun dueDate(body: String, hints: List<String> = listOf("due date", "due on", "due by", "due", "last date", "pay by", "payable by", "before", "by"), now: Long = System.currentTimeMillis()): Long? {
        val all = allDates(body, now).sortedBy { it.index }
        if (all.isEmpty()) return null
        val lower = body.lowercase(Locale.ROOT)
        for (hint in hints) {
            var from = 0
            while (true) {
                val at = lower.indexOf(hint, from)
                if (at < 0) break
                val next = all.firstOrNull { it.index >= at && it.index - at < 40 }
                if (next != null) return next.epochMs
                from = at + hint.length
            }
        }
        return all.first().epochMs
    }

    fun allDates(body: String, now: Long = System.currentTimeMillis()): List<Found> {
        val out = ArrayList<Found>()
        for (m in isoDate.findAll(body)) {
            build(m.groupValues[1].toInt(), m.groupValues[2].toInt(), m.groupValues[3].toInt(), now)?.let { out += Found(it, m.range.first) }
        }
        for (m in dayMonthNum.findAll(body)) {
            val d = m.groupValues[1].toInt(); val mo = m.groupValues[2].toInt(); val y = year(m.groupValues[3])
            if (mo in 1..12 && d in 1..31) build(y, mo, d, now)?.let { out += Found(it, m.range.first) }
        }
        for (m in dayMonthName.findAll(body)) {
            val monthIdx = months.indexOf(m.groupValues[2].lowercase(Locale.ROOT).take(3))
            if (monthIdx < 0) continue
            val full = m.groupValues[2].lowercase(Locale.ROOT)
            if (full.length > 3 && !fullMonth(full)) continue
            val d = m.groupValues[1].toInt()
            if (d !in 1..31) continue
            val y = if (m.groupValues[3].isBlank()) null else year(m.groupValues[3])
            if (y == null) {
                nextOccurrence(monthIdx + 1, d, now)?.let { out += Found(it, m.range.first) }
            } else {
                build(y, monthIdx + 1, d, now)?.let { out += Found(it, m.range.first) }
            }
        }
        // De-duplicate overlapping matches by index.
        return out.distinctBy { it.index }
    }

    private fun fullMonth(s: String): Boolean =
        listOf("january", "february", "march", "april", "may", "june", "july", "august", "september", "sept", "october", "november", "december").any { it.startsWith(s) || s.startsWith(it) }

    private fun year(s: String): Int = s.toInt().let { if (it < 100) 2000 + it else it }

    private fun build(y: Int, m: Int, d: Int, now: Long): Long? {
        if (y < 2000 || y > 2100) return null
        val c = Calendar.getInstance(zone).apply {
            clear(); set(y, m - 1, d, 23, 59, 0)
        }
        if (c.get(Calendar.DAY_OF_MONTH) != d) return null
        return c.timeInMillis
    }

    /** The next date with that day and month at or after [now] minus a 7-day grace window (a bill due "02 Nov" seen on 03 Nov still means this year). */
    private fun nextOccurrence(month: Int, day: Int, now: Long): Long? {
        val cal = Calendar.getInstance(zone).apply { timeInMillis = now }
        val thisYear = build(cal.get(Calendar.YEAR), month, day, now) ?: return null
        return if (thisYear >= now - 7L * 86_400_000L) thisYear else build(cal.get(Calendar.YEAR) + 1, month, day, now)
    }

    // Whole words only: "disconnection: airtel.in" must not read as "connection: AIRTEL".
    private val reference = Regex(
        "\\b(?:consumer|ca|rr|k|account|a/c|acct|customer|service|connection|bp|contract|policy|loan)\\s*(?:no\\.?|number|num|id)?\\s*[:#-]?\\s*([A-Z0-9]{5,18})\\b",
        RegexOption.IGNORE_CASE,
    )
    private val mobile = Regex("\\b([6-9][0-9Xx*]{9})\\b")

    /** Consumer / CA / account number, else a 10-digit (possibly masked) mobile number. */
    fun reference(body: String): String? {
        reference.find(body)?.let { m ->
            val v = m.groupValues[1]
            if (!v.all { it.isDigit() } || v.length >= 6) return v.uppercase(Locale.ROOT)
        }
        mobile.find(body)?.let { return it.groupValues[1].uppercase(Locale.ROOT) }
        return null
    }

    private val url = Regex("(https?://[^\\s,;)]+)|\\b((?:[a-z0-9-]+\\.)+(?:in|com|co\\.in|net|org|app|io)/[^\\s,;)]*)", RegexOption.IGNORE_CASE)

    fun link(body: String): String? {
        val m = url.find(body) ?: return null
        val raw = m.value.trimEnd('.', ',')
        return if (raw.startsWith("http", ignoreCase = true)) raw else "https://$raw"
    }

    // 7:00 PM, 11.30 am, 19:00, 7 PM
    private val clock = Regex("\\b(\\d{1,2})(?:[:.](\\d{2}))?\\s*(am|pm|AM|PM|a\\.m\\.|p\\.m\\.)\\b|\\b([01]?\\d|2[0-3]):([0-5]\\d)\\b(?!\\s*(?:am|pm))")

    /** Hour and minute from the first clock time in the text, or null. */
    fun timeOfDay(body: String, after: Int = 0): Pair<Int, Int>? {
        val m = clock.find(body, after) ?: return null
        return if (m.groupValues[1].isNotEmpty()) {
            var h = m.groupValues[1].toInt(); val min = m.groupValues[2].ifEmpty { "0" }.toInt()
            val pm = m.groupValues[3].lowercase(Locale.ROOT).startsWith("p")
            if (pm && h < 12) h += 12
            if (!pm && h == 12) h = 0
            h to min
        } else {
            m.groupValues[4].toInt() to m.groupValues[5].toInt()
        }
    }

    /** The first date in the text combined with the first clock time after it (else 09:00). */
    fun dateTime(body: String, now: Long = System.currentTimeMillis(), hints: List<String> = listOf("on", "at", "scheduled", "departure", "dep", "doj", "date", "show", "appointment", "starts")): Long? {
        val dates = allDates(body, now).sortedBy { it.index }
        if (dates.isEmpty()) return null
        val lower = body.lowercase(Locale.ROOT)
        val chosen = hints.firstNotNullOfOrNull { h ->
            var from = 0
            var found: Found? = null
            while (found == null) {
                val at = lower.indexOf(h, from); if (at < 0) break
                found = dates.firstOrNull { it.index >= at && it.index - at < 30 }
                from = at + h.length
            }
            found
        } ?: dates.first()
        val time = timeOfDay(body, chosen.index) ?: timeOfDay(body) ?: (9 to 0)
        val c = Calendar.getInstance(zone).apply { timeInMillis = chosen.epochMs; set(Calendar.HOUR_OF_DAY, time.first); set(Calendar.MINUTE, time.second); set(Calendar.SECOND, 0) }
        return c.timeInMillis
    }

    private val railPnr = Regex("\\bPNR\\s*(?:no\\.?|number)?\\s*[:#-]?\\s*(\\d{10})\\b", RegexOption.IGNORE_CASE)
    private val airPnr = Regex("\\b(?:PNR|booking\\s*(?:ref(?:erence)?|id|no\\.?)|confirmation\\s*(?:no\\.?|number)?)\\s*[:#-]?\\s*([A-Z0-9]{6})\\b", RegexOption.IGNORE_CASE)
    private val orderId = Regex("\\b(?:order|order\\s*(?:id|no\\.?|number|#))\\s*[:#-]?\\s*([A-Z0-9][A-Z0-9-]{5,24})\\b", RegexOption.IGNORE_CASE)
    private val ticketId = Regex("\\b(?:ticket|tin|booking|txn)\\s*(?:id|no\\.?|number|#)?\\s*[:#-]?\\s*([A-Z0-9]{6,16})\\b", RegexOption.IGNORE_CASE)

    fun railPnr(body: String): String? = railPnr.find(body)?.groupValues?.get(1)
    fun airPnr(body: String): String? = airPnr.find(body)?.groupValues?.get(1)?.uppercase(Locale.ROOT)
    fun orderId(body: String): String? = orderId.find(body)?.groupValues?.get(1)?.uppercase(Locale.ROOT)
    fun ticketId(body: String): String? = ticketId.find(body)?.groupValues?.get(1)?.uppercase(Locale.ROOT)

    /** "from Mumbai to Delhi", "DEL-BOM", "BLR to HYD" -> "Mumbai → Delhi". */
    fun route(body: String): String? {
        Regex("\\bfrom\\s+([A-Z][A-Za-z .]{2,25}?)\\s+to\\s+([A-Z][A-Za-z .]{2,25}?)(?=[\\s,.;]|$)").find(body)?.let { return "${it.groupValues[1].trim()} → ${it.groupValues[2].trim()}" }
        Regex("\\b([A-Z]{2,5})\\s*(?:-|→)\\s*([A-Z]{2,5})\\b").find(body)?.let { return "${it.groupValues[1]} → ${it.groupValues[2]}" }
        Regex("\\b([A-Z]{3})\\s+to\\s+([A-Z]{3})\\b").find(body)?.let { return "${it.groupValues[1]} → ${it.groupValues[2]}" }
        Regex("\\b([A-Z][a-z]{2,15}(?: [A-Z][a-z]{2,15})?)\\s+to\\s+([A-Z][a-z]{2,15}(?: [A-Z][a-z]{2,15})?)\\b").find(body)?.let { return "${it.groupValues[1]} → ${it.groupValues[2]}" }
        return null
    }

    fun rupees(paise: Long): String {
        val whole = paise / 100
        val frac = paise % 100
        val grouped = indianGroup(whole)
        return if (frac == 0L) "₹$grouped" else "₹$grouped.${"%02d".format(frac)}"
    }

    /** 1234567 -> 12,34,567 */
    fun indianGroup(n: Long): String {
        val s = n.toString()
        if (s.length <= 3) return s
        val last3 = s.takeLast(3)
        var rest = s.dropLast(3)
        val parts = ArrayList<String>()
        while (rest.length > 2) { parts.add(0, rest.takeLast(2)); rest = rest.dropLast(2) }
        if (rest.isNotEmpty()) parts.add(0, rest)
        return parts.joinToString(",") + "," + last3
    }
}
