package com.example.smsclone.domain.parse

import com.example.smsclone.data.db.Reminder
import com.example.smsclone.data.db.ReminderType
import java.util.Locale

/** Something a parser pulled out of one SMS. Becomes a reminders row; the dedupe key merges resends. */
data class Extracted(
    val type: String,
    val title: String,
    val subtitle: String?,
    val vendor: String?,
    val amountPaise: Long?,
    val dueAt: Long?,
    val actionLabel: String?,
    val actionUrl: String?,
    val dedupeKey: String,
)

interface Parser {
    val id: String
    val version: Int
    /** Sender families this parser owns; null means any sender. */
    val senderFamilies: Set<String>? get() = null
    fun matches(body: String): Boolean
    fun extract(body: String, family: String, receivedAt: Long): Extracted?
}

object ParserRegistry {
    /** Bump when any parser changes so ReparseWorker and Refresh cards re-run over old messages. */
    const val VERSION = 4

    val all: List<Parser> = listOf(BillTelecomParser, BillUtilityParser, CardDueParser, RailParser, AirParser, BusParser, OrderParser, AppointmentParser, EventParser)

    fun run(body: String, family: String, receivedAt: Long): Extracted? {
        for (p in all) {
            val families = p.senderFamilies
            if (families != null && family !in families) continue
            if (!p.matches(body)) continue
            p.extract(body, family, receivedAt)?.let { return it }
        }
        return null
    }

    fun toReminder(e: Extracted, smsId: Long, family: String, parserId: String, now: Long, existingId: Long = 0): Reminder = Reminder(
        id = existingId,
        type = e.type,
        title = e.title,
        subtitle = e.subtitle,
        vendor = e.vendor,
        amountPaise = e.amountPaise,
        dueAt = e.dueAt,
        sourceSmsId = smsId,
        sourceFamily = family,
        actionLabel = e.actionLabel,
        actionUrl = e.actionUrl,
        parserId = parserId,
        parserVersion = VERSION,
        dedupeKey = e.dedupeKey,
        createdAt = now,
        updatedAt = now,
    )
}

/** Vendor names from the sender header first, then from words in the body. */
object Vendors {
    private val byFamilyPart = linkedMapOf(
        "AIRTEL" to "Airtel", "ARTLBB" to "Airtel", "AIRTL" to "Airtel", "AIRMTA" to "Airtel",
        "JIO" to "Jio", "JIOINF" to "Jio", "JIOCAR" to "Jio", "JIOFBR" to "Jio",
        "VICARE" to "Vi", "VFCARE" to "Vi", "VODAFN" to "Vi", "IDEA" to "Vi",
        "BSNL" to "BSNL", "MTNL" to "MTNL", "ACTFBR" to "ACT Fibernet", "HATHWY" to "Hathway", "TATAPL" to "Tata Play",
        "CESC" to "CESC", "BSES" to "BSES", "BSESRP" to "BSES Rajdhani", "BSESYP" to "BSES Yamuna",
        "TPDDL" to "Tata Power", "TATAPW" to "Tata Power", "TPOWER" to "Tata Power", "BESCOM" to "BESCOM",
        "MSEDCL" to "MSEDCL", "MAHADS" to "MSEDCL", "TNEB" to "TNEB", "TANGED" to "TANGEDCO", "KSEB" to "KSEB",
        "TSSPDC" to "TSSPDCL", "APSPDC" to "APSPDCL", "UPPCL" to "UPPCL", "PSPCL" to "PSPCL", "DHBVN" to "DHBVN", "UHBVN" to "UHBVN",
        "ADANIE" to "Adani Electricity", "ADANIG" to "Adani Gas", "IGL" to "IGL", "MGL" to "MGL", "GUJGAS" to "Gujarat Gas",
        "TORRNT" to "Torrent Power", "DJB" to "Delhi Jal Board", "BWSSB" to "BWSSB",
        "HDFCBK" to "HDFC Bank", "ICICIB" to "ICICI Bank", "SBICRD" to "SBI Card", "AXISBK" to "Axis Bank", "KOTAKB" to "Kotak",
        "AMEXIN" to "American Express", "RBLBNK" to "RBL Bank", "INDUSB" to "IndusInd Bank", "YESBNK" to "Yes Bank", "IDFCFB" to "IDFC First",
        "ONECRD" to "OneCard", "SCBANK" to "Standard Chartered", "HSBCIN" to "HSBC", "CITIBK" to "Citi", "AUBANK" to "AU Bank", "BOBCRD" to "BOB Card",
    )
    private val byBodyWord = linkedMapOf(
        "airtel" to "Airtel", "jio" to "Jio", "vodafone" to "Vi", " vi " to "Vi", "idea" to "Vi", "bsnl" to "BSNL", "mtnl" to "MTNL",
        "act fibernet" to "ACT Fibernet", "hathway" to "Hathway", "tata play" to "Tata Play", "tata sky" to "Tata Play", "dish tv" to "Dish TV", "d2h" to "d2h", "excitel" to "Excitel", "you broadband" to "YOU Broadband",
        "cesc" to "CESC", "bses rajdhani" to "BSES Rajdhani", "bses yamuna" to "BSES Yamuna", "bses" to "BSES",
        "tata power" to "Tata Power", "tpddl" to "Tata Power", "bescom" to "BESCOM", "msedcl" to "MSEDCL", "mahadiscom" to "MSEDCL",
        "tneb" to "TNEB", "tangedco" to "TANGEDCO", "kseb" to "KSEB", "uppcl" to "UPPCL", "adani electricity" to "Adani Electricity",
        "adani gas" to "Adani Gas", "indraprastha gas" to "IGL", "igl" to "IGL", "mahanagar gas" to "MGL", "mgl" to "MGL",
        "torrent power" to "Torrent Power", "jal board" to "Delhi Jal Board",
        "hdfc" to "HDFC Bank", "icici" to "ICICI Bank", "sbi card" to "SBI Card", "sbi" to "SBI", "axis" to "Axis Bank", "kotak" to "Kotak",
        "amex" to "American Express", "american express" to "American Express", "rbl" to "RBL Bank", "indusind" to "IndusInd Bank",
        "yes bank" to "Yes Bank", "idfc" to "IDFC First", "onecard" to "OneCard", "standard chartered" to "Standard Chartered", "hsbc" to "HSBC", "citi" to "Citi",
    )

    fun name(family: String, body: String): String? {
        val fam = family.uppercase(Locale.ROOT)
        // Longest key wins, so BSESRP beats BSES and "bses rajdhani" beats "bses".
        byFamilyPart.entries.sortedByDescending { it.key.length }.firstOrNull { fam.contains(it.key) }?.let { return it.value }
        val lower = " ${body.lowercase(Locale.ROOT)} "
        byBodyWord.entries.sortedByDescending { it.key.length }.firstOrNull { lower.contains(it.key) }?.let { return it.value }
        return null
    }
}

private val billWord = Regex("\\b(bill|due|outstanding|payable|payment)\\b", RegexOption.IGNORE_CASE)
private val paidAlready = Regex("\\b(payment (?:of .{0,30})?received|has been paid|successfully paid|thank you for (?:your )?payment|paid successfully|received your payment)\\b", RegexOption.IGNORE_CASE)

/** Mobile postpaid, broadband, fibre and DTH bills. */
object BillTelecomParser : Parser {
    override val id = "bill_telecom"
    override val version = 2
    private val telecomWord = Regex("\\b(postpaid|broadband|fiber|fibre|dth|landline|wifi|wi-fi|mobile bill|data plan|airtel black|jiofiber|jio fiber|xstream)\\b", RegexOption.IGNORE_CASE)

    override fun matches(body: String): Boolean =
        billWord.containsMatchIn(body) && telecomWord.containsMatchIn(body) && !paidAlready.containsMatchIn(body)

    override fun extract(body: String, family: String, receivedAt: Long): Extracted? {
        val amount = Extractors.amountPaise(body, listOf("bill of", "bill amount", "amount of", "bill for", "amount", "bill")) ?: return null
        val due = Extractors.dueDate(body, now = receivedAt) ?: return null
        val vendor = Vendors.name(family, body) ?: "Phone"
        val plan = when {
            Regex("broadband|fiber|fibre|wifi|wi-fi", RegexOption.IGNORE_CASE).containsMatchIn(body) -> "broadband"
            Regex("\\bdth\\b", RegexOption.IGNORE_CASE).containsMatchIn(body) -> "DTH"
            Regex("landline", RegexOption.IGNORE_CASE).containsMatchIn(body) -> "landline"
            else -> "postpaid"
        }
        val ref = Extractors.reference(body)
        return Extracted(
            type = ReminderType.BILL,
            title = "$vendor $plan",
            subtitle = ref?.let { "For ${mask(it)}" },
            vendor = vendor,
            amountPaise = amount,
            dueAt = due,
            actionLabel = "Pay",
            actionUrl = Extractors.link(body),
            dedupeKey = "$id:${vendor.lowercase(Locale.ROOT)}:${ref ?: due / 86_400_000L}",
        )
    }
}

/** Electricity, gas and water bills: the format the original missed for CESC. */
object BillUtilityParser : Parser {
    override val id = "bill_utility"
    override val version = 2
    private val utilityWord = Regex(
        "\\b(electricity|power bill|energy bill|consumer (?:no|number|id)|ca (?:no|number)|rr (?:no|number)|k (?:no|number)|bp (?:no|number)|" +
            "units? consumed|meter|piped gas|png bill|gas bill|water bill|cesc|bses|tata power|tpddl|bescom|msedcl|mahadiscom|tneb|tangedco|kseb|uppcl|pspcl|dhbvn|uhbvn|" +
            "tsspdcl|apspdcl|adani electricity|adani gas|igl|mgl|gujarat gas|torrent power|jal board|bwssb)\\b",
        RegexOption.IGNORE_CASE,
    )

    override fun matches(body: String): Boolean =
        billWord.containsMatchIn(body) && utilityWord.containsMatchIn(body) && !paidAlready.containsMatchIn(body)

    override fun extract(body: String, family: String, receivedAt: Long): Extracted? {
        val amount = Extractors.amountPaise(body, listOf("bill amount", "amount of", "bill of", "amount payable", "net payable", "payable", "amount", "bill for", "bill is", "bill")) ?: return null
        val due = Extractors.dueDate(body, now = receivedAt) ?: return null
        val vendor = Vendors.name(family, body) ?: "Utility"
        val kind = when {
            Regex("gas|png", RegexOption.IGNORE_CASE).containsMatchIn(body) -> "gas"
            Regex("water|jal", RegexOption.IGNORE_CASE).containsMatchIn(body) -> "water"
            else -> "electricity"
        }
        val ref = Extractors.reference(body)
        return Extracted(
            type = ReminderType.BILL,
            title = "$vendor $kind",
            subtitle = ref?.let { "Account $it" },
            vendor = vendor,
            amountPaise = amount,
            dueAt = due,
            actionLabel = "Pay",
            actionUrl = Extractors.link(body),
            dedupeKey = "$id:${vendor.lowercase(Locale.ROOT)}:${ref ?: due / 86_400_000L}",
        )
    }
}

/** Credit card statements: total due, minimum due, due date. */
object CardDueParser : Parser {
    override val id = "payment_due_card"
    override val version = 1
    private val cardWord = Regex("\\b(credit card|card statement|statement (?:is|has been) generated|total (?:amount )?due|min(?:imum)?(?: amount)? due|tad|mad)\\b", RegexOption.IGNORE_CASE)
    private val last4 = Regex("(?:card|ending|xx|\\*\\*)\\s*[xX*]*(\\d{4})\\b", RegexOption.IGNORE_CASE)

    override fun matches(body: String): Boolean =
        cardWord.containsMatchIn(body) && Regex("\\bdue\\b", RegexOption.IGNORE_CASE).containsMatchIn(body) && !paidAlready.containsMatchIn(body)

    override fun extract(body: String, family: String, receivedAt: Long): Extracted? {
        val total = Extractors.amountPaise(body, listOf("total amount due", "total due", "tad", "amount due", "outstanding", "due")) ?: return null
        val minimum = Extractors.amountPaise(body, listOf("minimum amount due", "min amount due", "minimum due", "min due", "mad"))
        val due = Extractors.dueDate(body, now = receivedAt) ?: return null
        val vendor = Vendors.name(family, body) ?: "Card"
        val tail = last4.find(body)?.groupValues?.get(1)
        val subtitle = buildString {
            if (tail != null) append("Card ending $tail")
            if (minimum != null && minimum != total) { if (isNotEmpty()) append(" · "); append("Min due ${Extractors.rupees(minimum)}") }
        }.ifBlank { null }
        return Extracted(
            type = ReminderType.BILL,
            title = "$vendor credit card",
            subtitle = subtitle,
            vendor = vendor,
            amountPaise = total,
            dueAt = due,
            actionLabel = "Pay",
            actionUrl = Extractors.link(body),
            dedupeKey = "$id:${vendor.lowercase(Locale.ROOT)}:${tail ?: due / 86_400_000L}",
        )
    }
}

private fun mask(ref: String): String =
    if (ref.length == 10 && ref.all { it.isDigit() }) "${ref.take(2)}xxxxxx${ref.takeLast(2)}" else ref
