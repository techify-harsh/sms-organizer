package net.smsdesk.data.sms

/**
 * One chat per exact sender ID (Harsh, 29 Oct 2026): the key is the address as received, so "JM-HDFCBK-S",
 * "VM-HDFCBK-T", "HDFCBK-S" and "hdfcbk" are four chats, and an ID without an operator code can never join a bank's.
 * Phone numbers are the one exception: "9876543210", "09876543210", "+91 98765 43210" -> "+919876543210".
 * [Sender.kind] says what the ID is under the TRAI rules (replica/truecaller-research.md §6.3a).
 */
object SenderNormalizer {

    enum class Kind {
        /** A mobile or landline number, Indian or foreign. */
        PHONE,
        /** 3–9 digits that are not a mobile number: 1909, 121, the 5NNNN codes international senders get. */
        SHORT_CODE,
        /**
         * Operator prefix, a 3–6 character (or 3–8 digit) header, an optional -P/-S/-T/-G: "JM-HDFCBK-S", "AD-AxisBk",
         * "JM-JioPay-S". The header's case carries no identity (TRAI, Feb 2023), and real banks use lower case.
         */
        REGISTERED,
        /** Looks prefixed but breaks the header rules: "AX-ICICIBNK", "VM-HDFC-BANK", "jm-hdfcbk-s" (operators write the prefix in capitals). */
        MALFORMED,
        /** Letters with no operator prefix: "HDFCBK", "HDFCBK-S". No legitimate domestic route gives these. */
        UNPREFIXED,
        /** Any character outside printable ASCII: a Cyrillic "В", a full-width letter, a zero-width space. */
        NON_ASCII,
        GROUP,
    }

    /**
     * [family] is the chat key, case and all. [header] (upper-cased) and [headerSuffix] are set only for [Kind.REGISTERED]: an unprefixed
     * "HDFCBK-S" has no header, because no operator vouched for it.
     */
    data class Sender(
        val family: String,
        val isPhone: Boolean,
        val headerSuffix: Char?,
        val kind: Kind = if (isPhone) Kind.PHONE else Kind.UNPREFIXED,
        val header: String? = null,
    ) {
        val registered: Boolean get() = kind == Kind.REGISTERED
    }

    // TRAI header (TCCCPR 2018 CoP): 2-letter operator/circle code in capitals, a 3–6 character header (letters in any case;
    // a few real ones carry a digit, e.g. "INT3EE") or 3–8 digits, optional -P/-S/-T/-G. Harsh's inbox, 29 Oct 2026.
    private val traiHeader = Regex("^([A-Z]{2})-([A-Za-z0-9]{3,6}|[0-9]{3,8})(?:-([PSTG]))?$")
    private val prefixedShape = Regex("^[A-Za-z]{2}-.+")
    private val phoneChars = Regex("^[+]?[0-9 ()\\-]{5,20}$")
    private val shortDigits = Regex("^[0-9]{3,4}$")
    private const val BIDI_MARKS = "\u200E\u200F\u202A\u202B\u202C\u202D\u202E\u2066\u2067\u2068\u2069"

    fun normalize(raw: String): Sender {
        val address = raw.trim()
        if (',' in address) return Sender(groupFamily(address.split(',')), false, null, Kind.GROUP)
        if (address.any { it.code !in 0x20..0x7E }) {
            // A number pasted from contacts can carry direction marks; it is still that number. Letters with them are not.
            val bare = address.filterNot { it in BIDI_MARKS }
            if (bare != address && phoneChars.matches(bare)) return normalize(bare)
            return Sender(alnumKey(address), false, null, Kind.NON_ASCII)
        }
        if (phoneChars.matches(address)) {
            val digits = address.count { it.isDigit() }
            val kind = if (!address.startsWith("+") && digits in 3..9) Kind.SHORT_CODE else Kind.PHONE
            return Sender(e164(address), true, null, kind)
        }
        if (shortDigits.matches(address)) return Sender(address, false, null, Kind.SHORT_CODE)
        traiHeader.matchEntire(address)?.let { m ->
            return Sender(address, false, m.groupValues[3].firstOrNull(), Kind.REGISTERED, m.groupValues[2].uppercase())
        }
        if (prefixedShape.matches(address)) return Sender(alnumKey(address), false, null, Kind.MALFORMED)
        return Sender(alnumKey(address), false, null, Kind.UNPREFIXED)
    }

    /** The address as received; only a sender that names itself like a group key ("grp:…") is set apart. */
    private fun alnumKey(address: String) = if (address.startsWith(GROUP_PREFIX, ignoreCase = true)) "id:$address" else address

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
