package com.example.smsclone.domain

import com.example.smsclone.data.sms.SenderNormalizer
import com.example.smsclone.data.sms.SenderNormalizer.Kind
import java.time.LocalDate
import java.time.ZoneId

/**
 * The fixed list of money senders that may enter Transactions (replica/truecaller-research.md §6.3b), in
 * `resources/money_senders.tsv`: every header TRAI's 2020 register gives to a bank, a card issuer or an RBI-authorised
 * wallet (grade R), overlaid with headers a bank names itself (A, B) or third parties name (C). Unsourced headers stay
 * out (Harsh, 29 Oct 2026). It changes only with an app update: add a row with its source, then bump [VERSION].
 */
object MoneySenders {
    const val VERSION = 2

    data class Entry(val header: String, val entity: String, val grade: Char, val source: String)

    val entries: List<Entry> by lazy {
        val stream = MoneySenders::class.java.getResourceAsStream("/money_senders.tsv") ?: error("money_senders.tsv missing")
        stream.bufferedReader().useLines { lines ->
            lines.filter { it.isNotBlank() && !it.startsWith("#") }.map { line ->
                val (header, entity, grade, source) = line.split('\t')
                Entry(header, entity, grade.single(), source)
            }.toList()
        }
    }
    private val byHeader by lazy { entries.associateBy { it.header } }

    /** "PUNJAB NATIONAL BANK" -> "Punjab National Bank", "UCO BANK LTD" -> "UCO Bank": the register's names, for warnings. */
    fun displayName(entity: String): String {
        val trimmed = entity.replace(Regex("(?i)[ ,.]*(private limited|pvt\\.? ltd\\.?|limited|ltd\\.?)$"), "").trim()
        if (trimmed != trimmed.uppercase()) return trimmed
        return trimmed.split(' ').joinToString(" ") { w ->
            when {
                w.lowercase() in setOf("of", "and", "the") -> w.lowercase()
                w.length <= 4 && w.none { it in "AEIOU" } || w.length <= 3 -> w // UCO, IDBI, HDFC, SBM stay capitals
                else -> w.lowercase().replaceFirstChar { it.uppercase() }
            }
        }.replaceFirstChar { it.uppercase() }
    }

    /**
     * Real senders that are not on the list: banks without a source yet, sister companies (funds, insurers, brokers),
     * wallets. A registered ID with one of these headers raises no look-alike flag; the same name without an
     * operator code is still an imitation. They never admit anything.
     */
    val knownEntities: Set<String> = setOf(
        "AXISMR", "AXISBN", "AXISMF", "SBMSMS", "SBIUPI", "SBILIF", "SBIMFD", "ICICIT", "ICICIP", "ICICIO", "ICICIS", "ICIBNK",
        "HDFCCC", "HDFCLI", "HDFCMF", "PAYZAP", "KOTAKB", "KOTAKM", "YESBNK", "IDFCFB", "IDFCFR", "INDUSB", "INDUSL", "PNBSMS",
        "BOBTXN", "BOBSMS", "BOBCRD", "CANBNK", "UNIONB", "IOBCHN", "IOBBNK", "FEDBNK", "AUBANK", "BANDHN", "CITIBK", "SCBANK",
        "HSBCIN", "AMEXIN", "MYAMEX", "DBSBNK", "PAYTMB", "PYTMBK", "AIRBNK", "JIOPBK", "SLCEIT", "ONECRD", "PHONPE", "GPAYIN",
        "PAYTM", "MOBIKW", "CREDIN", "CREDCL", "BHIMUP", "NPCIUP", "CAMSMF", "KFINTK", "NSDLCA", "CDSLIN", "CDSLTX", "ZERODH",
        "GROWWS", "UPSTOX", "ANGELB", "LICIND", "BAJAJF", "BFLFIN", "TATACP", "IDBIBK", "DCBBNK", "DCBANK", "SBMIND",
    )

    /**
     * Operators added -P/-S/-T/-G from 6 May 2025 (TCCCPR second amendment), route by route: on Harsh's phone HDFC's last
     * suffix-less SMS is from 7 May and Axis's first suffixed one from 2 June. So a suffix-less ID counts as normal until 1 July 2025.
     */
    val SUFFIX_CUTOFF: Long = LocalDate.of(2025, 7, 1).atStartOfDay(ZoneId.of("Asia/Kolkata")).toInstant().toEpochMilli()

    fun entry(header: String?): Entry? = header?.let { byHeader[it] }

    /** Transactions: a registered ID, a listed header, -S or -T (or no suffix on a message from before the cutoff). */
    fun admits(sender: SenderNormalizer.Sender, date: Long): Boolean {
        if (sender.kind != Kind.REGISTERED || entry(sender.header) == null) return false
        return when (sender.headerSuffix) {
            'S', 'T' -> true
            null -> date < SUFFIX_CUTOFF
            else -> false
        }
    }
}

/**
 * Says how far to trust a sender, from its exact ID and (optionally) one message. It only warns: nothing here moves,
 * hides or admits a message. Look-alike rules from research §6.3c: L1 same header in the wrong form, L2 digit or
 * letter swaps, L3 a bank's name plus a bank word, L5 a number or unregistered ID that writes like a bank.
 * L4 (one edit away) is left out: real neighbours such as AXISMF/AXISMR would trip it.
 */
object SenderTrust {
    enum class Level { NONE, GREY, AMBER, RED }

    enum class Reason {
        /** Letters without an operator code, nothing else wrong. Grey. */
        NO_OPERATOR_CODE,
        /** Not registered and its ID copies a bank sender (L1–L3), or a registered header with a digit for a bank's letter. Red. */
        IMITATES,
        /** Registered, but its header looks like a bank's (L2, L3). Amber. */
        LOOKS_LIKE,
        /** A listed bank header with -G, or with no suffix on a message from July 2025 on. Amber. */
        UNUSUAL_SUFFIX,
        /** A number or an unregistered ID writing like a bank: credited, KYC, a bank's name (L5). Red. */
        BANK_WORDING,
        /** A one-time code from a number or an unregistered ID. Red. */
        OTP,
        /** A link from an unregistered ID. Red. */
        LINK,
    }

    /** [imitates] is the bank header the ID copies, [rule] the look-alike rule that matched (L1, L2, L3, L5). */
    data class Verdict(val level: Level, val reason: Reason? = null, val imitates: String? = null, val rule: String? = null) {
        val red: Boolean get() = level == Level.RED
    }

    private val NONE = Verdict(Level.NONE)

    /** Look-alike targets: every listed and known money header. */
    private val targets: Set<String> by lazy { MoneySenders.entries.map { it.header }.toSet() + MoneySenders.knownEntities }

    /** Brand stems of the big banks for L3, each with the header a warning names ("Not HDFC Bank", like JM-HDFCBK-S). */
    private val stems = linkedMapOf(
        "HDFC" to "HDFCBK", "ICICI" to "ICICIB", "AXIS" to "AXISBK", "SBI" to "SBIINB", "KOTAK" to "KOTAKB", "RBL" to "RBLBNK",
        "IDFC" to "IDFCFB", "PNB" to "PNBSMS", "BOB" to "BOBTXN", "CANARA" to "CANBNK", "INDUS" to "INDUSB", "IDBI" to "IDBIBK",
        "PAYTM" to "PAYTMB",
    )
    private val bankWords = Regex("^(BANK|BNK|BK|BN|ALERTS?|ALRT|TXN|KYC|CARE|HELP|OTP|UPI|CARD|CRD|CC|SMS|INFO|SERVICE|SUPPORT|LTD|IN|INDIA|NETBANKING)+$")

    private val digitSwaps = mapOf('0' to 'O', '1' to 'I', '5' to 'S', '8' to 'B', '3' to 'E', '4' to 'A', '6' to 'G', '7' to 'T', '2' to 'Z', 'L' to 'I')

    private val bankNames = Regex(
        "\\b(hdfc|icici|sbi|state bank|axis bank|kotak|yes bank|pnb|punjab national|bank of baroda|canara|union bank|idfc|indusind|" +
            "federal bank|rbl|idbi|indian overseas|paytm|bank of india)\\b",
        RegexOption.IGNORE_CASE,
    )
    private val scamWords = Regex(
        "\\b(kyc|pan|blocked|block|suspended|deactivat\\w*|frozen|freeze|closed|expire\\w*|reward points?|redeem|refund|" +
            "by mistake|wrongly|credited|debited|a/c|account|upi|net ?banking|card|otp|cvv|pin)\\b",
        RegexOption.IGNORE_CASE,
    )
    private val fakeCredit = Regex("\\b(credited|debited|received|deposited)\\b", RegexOption.IGNORE_CASE)
    private val accountHint = Regex("\\b(a/c|acct|account|upi|ref|neft|imps)\\b", RegexOption.IGNORE_CASE)
    private val amount = Regex("(rs\\.?|inr|₹)\\s?[0-9][0-9,]*(\\.[0-9]{1,2})?", RegexOption.IGNORE_CASE)
    private val link = Regex(
        "(https?://|www\\.)\\S+|\\b[a-z0-9-]+(\\.[a-z0-9-]+)*\\.(com|in|ly|me|io|xyz|top|app|apk|link|co|net|org|info|site|online|live|cc|gl)(/\\S*)?\\b",
        RegexOption.IGNORE_CASE,
    )

    /**
     * [body] null judges the ID alone (a chat header); with a body, that message's OTP, link or bank wording count too.
     * [isContact]: a saved number writing about a bank is a friend forwarding one, not a warning.
     * A message from before [MoneySenders.SUFFIX_CUTOFF] (1 July 2025) is not judged at all (Harsh, 29 Oct 2026): the
     * rules hold from the day every registered ID carried its suffix.
     */
    fun assess(address: String, body: String? = null, date: Long? = null, isContact: Boolean = false): Verdict {
        if (date != null && date < MoneySenders.SUFFIX_CUTOFF) return NONE
        val sender = SenderNormalizer.normalize(address)
        return when (sender.kind) {
            Kind.GROUP, Kind.SHORT_CODE -> NONE
            Kind.PHONE -> if (isContact || body == null) NONE else numberVerdict(body)
            Kind.REGISTERED -> registeredVerdict(sender, date)
            Kind.MALFORMED, Kind.UNPREFIXED, Kind.NON_ASCII -> unregisteredVerdict(core(address.trim(), sender.kind), body)
        }
    }

    private fun registeredVerdict(sender: SenderNormalizer.Sender, date: Long?): Verdict {
        val header = sender.header ?: return NONE
        if (MoneySenders.entry(header) != null) {
            val late = sender.headerSuffix == null && date != null && date >= MoneySenders.SUFFIX_CUTOFF
            return if (sender.headerSuffix == 'G' || late) Verdict(Level.AMBER, Reason.UNUSUAL_SUFFIX, header) else NONE
        }
        if (header in MoneySenders.knownEntities || header.all { it.isDigit() }) return NONE
        val (target, rule) = lookAlike(header, sameFormCounts = false) ?: return NONE
        // A digit standing in for a bank's letter ("SB1INB") is refused at registration (R1): red even with a prefix.
        return if (rule == "L2" && header.any { it.isDigit() }) Verdict(Level.RED, Reason.IMITATES, target, rule) else Verdict(Level.AMBER, Reason.LOOKS_LIKE, target, rule)
    }

    private fun unregisteredVerdict(core: String, body: String?): Verdict {
        lookAlike(core, sameFormCounts = true)?.let { (target, rule) -> return Verdict(Level.RED, Reason.IMITATES, target, rule) }
        if (body != null) {
            if (Otp.find(body) != null) return Verdict(Level.RED, Reason.OTP)
            if (bankNames.containsMatchIn(body) || Classifier.financeWord(body) != null || bankWording(body)) return Verdict(Level.RED, Reason.BANK_WORDING, rule = "L5")
            if (link.containsMatchIn(body)) return Verdict(Level.RED, Reason.LINK)
        }
        return Verdict(Level.GREY, Reason.NO_OPERATOR_CODE)
    }

    private fun numberVerdict(body: String): Verdict = when {
        Otp.find(body) != null -> Verdict(Level.RED, Reason.OTP)
        bankWording(body) -> Verdict(Level.RED, Reason.BANK_WORDING, rule = "L5")
        else -> NONE
    }

    /** L5: names a bank and talks accounts, KYC or codes; or the "money credited to you, please return it" shape. */
    private fun bankWording(body: String): Boolean =
        (bankNames.containsMatchIn(body) && scamWords.containsMatchIn(body)) ||
            (fakeCredit.containsMatchIn(body) && amount.containsMatchIn(body) && accountHint.containsMatchIn(body))

    /** The bank header [core] copies and the rule, or null. [sameFormCounts]: an exact copy is L1 (only off-register). */
    private fun lookAlike(core: String, sameFormCounts: Boolean): Pair<String, String>? {
        if (core.length < 3) return null
        if (sameFormCounts && core in targets) return core to "L1"
        val mapped = swap(core)
        targets.firstOrNull { it != core && swap(it) == mapped }?.let { return it to "L2" }
        for ((stem, header) in stems) {
            if (!mapped.startsWith(stem)) continue
            val rest = mapped.removePrefix(stem)
            if (rest.isNotEmpty() && bankWords.matches(rest)) return header to "L3"
        }
        return null
    }

    private fun swap(s: String): String = s.map { digitSwaps[it] ?: it }.joinToString("")

    /** What an off-register ID calls itself, for comparing with headers: "AX-ICICIBNK" -> ICICIBNK, "HDFCBK-S" -> HDFCBK. */
    internal fun core(address: String, kind: Kind): String {
        var s = if (kind == Kind.NON_ASCII) fold(address) else address
        s = s.uppercase()
        if (kind == Kind.MALFORMED || (kind == Kind.NON_ASCII && Regex("^[A-Z]{2}-.+").matches(s))) s = s.substring(3)
        s = s.replace(Regex("-[PSTG]$"), "")
        return s.filter { it in 'A'..'Z' || it in '0'..'9' }
    }

    /** Homoglyphs to ASCII: Cyrillic and Greek capitals that look Latin, full-width forms; invisible characters dropped. */
    internal fun fold(s: String): String = buildString {
        for (ch in s) {
            when {
                ch.code in 0xFF01..0xFF5E -> append((ch.code - 0xFEE0).toChar())
                ch in homoglyphs -> append(homoglyphs.getValue(ch))
                ch.code in 0x20..0x7E -> append(ch)
            }
        }
    }

    private val homoglyphs: Map<Char, Char> = mapOf(
        'А' to 'A', 'В' to 'B', 'Е' to 'E', 'К' to 'K', 'М' to 'M', 'Н' to 'H', 'О' to 'O', 'Р' to 'P', 'С' to 'C', 'Т' to 'T',
        'Х' to 'X', 'І' to 'I', 'Ѕ' to 'S', 'а' to 'a', 'е' to 'e', 'о' to 'o', 'р' to 'p', 'с' to 'c', 'х' to 'x', 'і' to 'i',
        'Α' to 'A', 'Β' to 'B', 'Ε' to 'E', 'Ζ' to 'Z', 'Η' to 'H', 'Ι' to 'I', 'Κ' to 'K', 'Μ' to 'M', 'Ν' to 'N', 'Ο' to 'O',
        'Ρ' to 'P', 'Τ' to 'T', 'Υ' to 'Y', 'Χ' to 'X',
    )
}
