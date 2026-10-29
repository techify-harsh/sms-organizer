package com.example.smsclone.domain

import com.example.smsclone.data.db.Category
import com.example.smsclone.data.db.SenderRule
import com.example.smsclone.data.sms.LegacyFamily
import com.example.smsclone.data.sms.SenderNormalizer
import com.example.smsclone.data.sms.SenderNormalizer.Kind
import com.example.smsclone.domain.finance.Finance
import com.example.smsclone.domain.finance.FinanceRulesTest
import org.json.JSONObject
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File

/**
 * The sender-ID change measured on a real inbox. Runs only when SENDER_SMS_DUMP points at a local dump (JSON lines:
 * id, address, date, body; see FinanceCoverageTest for how to make one, outside Dropbox, deleted afterwards).
 * Prints sender IDs and counts only, never message text:
 *  - every exact ID that moves into or out of Transactions, with the 0.2 and the 0.3 tab (chats active since 1 July 2025;
 *    older ones keep their tab);
 *  - full IDs per header (how many chats one bank becomes), IDs without an operator code, unlisted -T headers,
 *    listed headers without a suffix after May 2025, headers longer than 6 letters;
 *  - amber and red warnings by reason and sender, and which ones fall on listed senders (target: none);
 *  - senders Finance stops reading.
 */
class SenderInboxReportTest {

    private data class Sms(val address: String, val date: Long, val body: String)

    @Test fun report() {
        val path = System.getenv("SENDER_SMS_DUMP")
        assumeTrue("SENDER_SMS_DUMP not set", !path.isNullOrBlank() && File(path).exists())
        val all = File(path!!).readLines().filter { it.isNotBlank() }.map { JSONObject(it) }
            .map { Sms(it.getString("address"), it.getLong("date"), it.getString("body")) }
        val byAddress = all.groupBy { it.address.trim() }
        val builtin = listOf("reply stop", "unsubscribe", "% off", "use code", "shop now", "flat ", "cashback")
            .map { SenderRule(pattern = it, matchType = "keyword", category = Category.PROMOTIONS, createdBy = "builtin", createdAt = 0) }
        println("SMS ${all.size}, exact sender IDs ${byAddress.size}")

        // 1. Into or out of Transactions, per exact ID (a chat is sorted by its latest message, as in the app).
        val moves = sortedMapOf<String, String>()
        for ((address, list) in byAddress) {
            val latest = list.maxBy { it.date }
            if (latest.date < MoneySenders.SUFFIX_CUTOFF) continue // quiet since before July 2025: the app leaves it where it was
            val old = Legacy.classify(address, latest.body, list.map { it.body })
            val new = Classifier.classify(SenderNormalizer.normalize(address), address, latest.body, builtin, latest.date).category
            if ((old == Category.FINANCE) != (new == Category.FINANCE)) moves[address] = "${tab(old)} -> ${tab(new)}  (${list.size} SMS)"
        }
        println("\n== Moves into or out of Transactions: ${moves.size} ==")
        moves.forEach { (a, m) -> println("%-16s %s".format(a, m)) }

        // 2. The shape of the inbox.
        val senders = byAddress.keys.map { it to SenderNormalizer.normalize(it) }
        val registered = senders.filter { it.second.registered }
        println("\n== Kinds ==")
        senders.groupingBy { it.second.kind }.eachCount().forEach { (k, n) -> println("%-11s %d".format(k, n)) }
        println("\n== Listed headers: full IDs per header ==")
        registered.filter { MoneySenders.entry(it.second.header) != null }.groupBy { it.second.header!! }.toSortedMap()
            .forEach { (h, ids) -> println("%-7s %d  %s".format(h, ids.size, ids.joinToString(" ") { it.first })) }
        println("\n== Unlisted headers the old app put in Transactions (candidates; 1909 to verify) ==")
        registered.filter { MoneySenders.entry(it.second.header) == null && Legacy.isFinanceSender(it.second.header!!) }
            .groupBy { it.second.header!! }.toSortedMap().forEach { (h, ids) -> println("%-7s %s".format(h, ids.joinToString(" ") { it.first })) }
        println("\n== Unlisted -T headers ==")
        registered.filter { it.second.headerSuffix == 'T' && MoneySenders.entry(it.second.header) == null }.map { it.first }.sorted().forEach(::println)
        println("\n== Listed headers without a suffix after the cutoff ==")
        registered.filter { MoneySenders.entry(it.second.header) != null && it.second.headerSuffix == null }
            .forEach { (a, _) -> println("%-16s %d after".format(a, byAddress.getValue(a).count { it.date >= MoneySenders.SUFFIX_CUTOFF })) }
        println("\n== IDs without an operator code, malformed or non-ASCII ==")
        senders.filter { it.second.kind in setOf(Kind.UNPREFIXED, Kind.MALFORMED, Kind.NON_ASCII) }
            .forEach { (a, s) -> println("%-16s %-10s %d SMS".format(a, s.kind, byAddress.getValue(a).size)) }
        println("\n== Prefixed with a header of 7+ letters (would read as malformed) ==")
        senders.filter { it.second.kind == Kind.MALFORMED && Regex("^[A-Z]{2}-[A-Z]{7,}(-[PSTG])?$").matches(it.first) }.forEach { println(it.first) }

        // 3. Warnings.
        println("\n== Amber and red, per message ==")
        val warn = sortedMapOf<String, Int>()
        var onListed = 0
        for (sms in all) {
            val v = SenderTrust.assess(sms.address, sms.body, sms.date)
            if (v.level == SenderTrust.Level.NONE || v.level == SenderTrust.Level.GREY) continue
            val s = SenderNormalizer.normalize(sms.address)
            if (s.registered && MoneySenders.entry(s.header) != null) onListed++
            val k = "${v.level} ${v.reason} ${v.rule ?: ""} ${sms.address.trim()}${v.imitates?.let { " ~$it" } ?: ""}"
            warn[k] = (warn[k] ?: 0) + 1
        }
        warn.forEach { (k, n) -> println("%5d  %s".format(n, k)) }
        println("Warnings on listed senders: $onListed (target 0)")

        // 4. Finance.
        val parser = FinanceRulesTest.parser
        val lost = sortedMapOf<String, Int>()
        for (sms in all) {
            val oldFamily = LegacyFamily.of(sms.address)
            val oldEvent = parser.parse(0, oldFamily, sms.body, sms.date).event
            val header = Finance.headerFor(sms.address, sms.date)
            val newEvent = header?.let { parser.parse(0, it, sms.body, sms.date).event }
            if (oldEvent != null && newEvent == null) lost[sms.address.trim()] = (lost[sms.address.trim()] ?: 0) + 1
        }
        println("\n== Finance stops reading (money SMS per sender) ==")
        lost.forEach { (a, n) -> println("%5d  %s".format(n, a)) }
    }

    private fun tab(category: String) = when (category) {
        Category.FINANCE -> "Transactions"
        Category.TRANSACTIONS -> "Updates"
        Category.PROMOTIONS -> "Offers"
        else -> "People"
    }

    /** 0.2's sorting, frozen here so the report can compare: name patterns and money wording admitted to Transactions. */
    private object Legacy {
        private val senders = setOf(
            "SBIINB", "SBIPSG", "SBMSMS", "CBSSBI", "SBICRD", "SBIUPI", "ICICIB", "ICICIT", "AXISBN", "KOTAKB", "KOTAKM",
            "YESBNK", "IDFCFB", "INDUSB", "INDUSL", "PNBSMS", "BOBTXN", "BOBSMS", "CANBNK", "UNIONB", "IOBCHN", "FEDBNK",
            "RBLBNK", "AUBANK", "BANDHN", "CITIBK", "SCBANK", "HSBCIN", "AMEXIN", "DBSBNK", "PAYTMB", "AIRBNK", "JIOPBK",
            "SLCEIT", "HDFCCC", "ONECRD", "PHONPE", "GPAYIN", "PAYTM", "MOBIKW", "CREDIN", "CREDCL", "BHIMUP", "NPCIUP",
            "CAMSMF", "KFINTK", "NSDLCA", "CDSLIN", "CDSLTX", "ZERODH", "GROWWS", "UPSTOX", "ANGELB", "LICIND", "HDFCLI",
            "ICICIP", "SBILIF", "BAJAJF", "BFLFIN", "TATACP", "HDFCMF", "SBIMFD",
        )
        private val promo = listOf(
            "% off", "%off", "offer", "sale", "cashback", "t&c", "tnc", "reply stop", "unsubscribe", "hurry", "discount", "coupon",
            "flat ", "deal", "free delivery", "limited time", "shop now", "exclusive", "buy now", "use code",
        )
        private val moneyMoved = Regex(
            "\\b(debited|credited|spent|withdrawn|deposited|txn|transaction|refunded|refund|amount due|bill amount|minimum due)\\b",
            RegexOption.IGNORE_CASE,
        )
        private val suffix = Regex("^(?:[A-Z]{2}-)?[A-Z0-9]{3,11}-([PSTG])$", RegexOption.IGNORE_CASE)

        fun isFinanceSender(f: String) = f in senders || listOf("NSE", "BSE", "CDSL", "NSDL", "CAMS", "KFIN").any { f.startsWith(it) } ||
            listOf("BK", "BNK", "MF", "AMC", "LIF").any { f.endsWith(it) } || f.contains("BANK") || f.contains("LIFE")

        fun classify(address: String, body: String, thread: List<String>): String {
            val s = suffix.matchEntire(address.trim())?.groupValues?.get(1)?.uppercase()?.first()
            if (s == 'P') return Category.PROMOTIONS
            if (Regex("^[+]?[0-9 ()\\-]{5,20}$").matches(address.trim())) return Category.PERSONAL
            val family = LegacyFamily.of(address)
            if (isFinanceSender(family)) return Category.FINANCE
            val lower = body.lowercase()
            if (Classifier.financeWord(body) != null) {
                val offer = promo.any { lower.contains(it) }
                val mostly = thread.count { Classifier.financeWord(it) != null } * 2 >= thread.size
                if ((s != null || !offer || moneyMoved.containsMatchIn(body)) && mostly) return Category.FINANCE
            }
            if (s != null) return Category.TRANSACTIONS
            return if (Classifier.looksPromotional(body)) Category.PROMOTIONS else Category.TRANSACTIONS
        }
    }
}
