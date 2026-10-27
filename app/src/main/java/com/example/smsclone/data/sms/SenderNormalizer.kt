package com.example.smsclone.data.sms

/**
 * Collapses the many ways one sender shows up into one family key.
 *  "VM-HDFCBK", "AD-HDFCBK-S", "hdfcbk"  -> family "HDFCBK", header suffix "S"
 *  "9876543210", "09876543210", "+91 98765 43210" -> family "+919876543210"
 */
object SenderNormalizer {

    data class Sender(val family: String, val isPhone: Boolean, val headerSuffix: Char?)

    // TRAI header: 2-letter operator/circle code, hyphen, 3–11 char brand header, optional -P/-S/-T/-G suffix
    private val traiHeader = Regex("^([A-Z]{2})-([A-Z0-9]{3,11})(?:-([PSTG]))?$", RegexOption.IGNORE_CASE)
    private val suffixOnly = Regex("^([A-Z0-9]{3,11})-([PSTG])$", RegexOption.IGNORE_CASE)
    private val phoneChars = Regex("^[+]?[0-9 ()\\-]{5,20}$")

    fun normalize(raw: String): Sender {
        val address = raw.trim()
        if (',' in address) return Sender(groupFamily(address.split(',')), false, null)
        traiHeader.matchEntire(address)?.let { m ->
            return Sender(m.groupValues[2].uppercase(), false, m.groupValues[3].firstOrNull()?.uppercaseChar())
        }
        suffixOnly.matchEntire(address)?.let { m ->
            return Sender(m.groupValues[1].uppercase(), false, m.groupValues[2].first().uppercaseChar())
        }
        if (phoneChars.matches(address)) {
            return Sender(e164(address), true, null)
        }
        return Sender(address.uppercase(), false, null)
    }

    /** India-first E.164: 10 digits -> +91, 0 + 10 digits -> +91, 91 + 10 digits -> +91…; else keep digits with leading +. */
    fun e164(raw: String): String {
        val plus = raw.trim().startsWith("+")
        val digits = raw.filter { it.isDigit() }
        return when {
            digits.length == 10 -> "+91$digits"
            digits.length == 11 && digits.startsWith("0") -> "+91${digits.drop(1)}"
            digits.length == 12 && digits.startsWith("91") -> "+$digits"
            plus -> "+$digits"
            digits.length > 10 -> "+$digits"
            else -> digits // short codes such as 57575 stay as they are
        }
    }

    /** True when typed text can be sent to as it is: phone characters only, 3 to 15 digits (short codes up to full E.164). */
    fun isDialable(raw: String): Boolean {
        val t = raw.trim()
        val digits = t.count { it.isDigit() }
        return digits in 3..15 && t.lastIndexOf('+') <= 0 && t.all { it.isDigit() || it in "+ ()-" }
    }

    /**
     * S28 Chat mode: one family for a set of people, whatever order they were picked in.
     * "+919820054321,9810012345" -> "grp:+919810012345,+919820054321". The provider row's address is the members joined by ",".
     */
    fun groupFamily(members: List<String>): String =
        GROUP_PREFIX + members.map { it.trim() }.filter { it.isNotEmpty() }.map { e164(it) }.distinct().sorted().joinToString(",")

    fun isGroup(family: String): Boolean = family.startsWith(GROUP_PREFIX)
    fun groupMembers(family: String): List<String> = family.removePrefix(GROUP_PREFIX).split(',').filter { it.isNotEmpty() }
    private const val GROUP_PREFIX = "grp:"

    /** "+919876543210" -> "98765 43210" for display; others unchanged. */
    fun displayPhone(family: String): String =
        if (family.startsWith("+91") && family.length == 13) "${family.substring(3, 8)} ${family.substring(8)}" else family
}
