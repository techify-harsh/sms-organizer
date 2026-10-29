package com.example.smsclone.domain

import com.example.smsclone.data.db.Category
import com.example.smsclone.data.db.CategorySource
import com.example.smsclone.data.db.SenderRule
import com.example.smsclone.data.sms.SenderNormalizer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The promo-from-a-number suggestion (architecture step 5) and the decisions it sits beside. */
class ClassifierTest {
    private val number = SenderNormalizer.normalize("9876543210")
    private val header = SenderNormalizer.normalize("VM-SHOPZY")

    private val promos = listOf(
        "Earn Rs 50000 a month from home! Reply YES. T&C apply",
        "Flat 60% off on all kurtas today only. Shop now: bit.ly/x",
        "Use code SAVE20 for 20% cashback on your next order",
        "Hurry! Limited time deal on smartphones, reply STOP to opt out",
    )
    private val chat = listOf("Reached home?", "Call me when free", "See you at 7")
    private val transactional = "Rs 1,250 debited from a/c XX1234 via UPI. Cashback of Rs 20 credited. Not you? Call 1800"

    private fun count(sender: SenderNormalizer.Sender, bodies: List<String>, category: String = Category.PERSONAL, source: String = CategorySource.DEFAULT) =
        Classifier.promoSuggestionCount(sender, category, source, bodies)

    @Test fun twoPromosAreBelowTheThreshold() = assertEquals(0, count(number, promos.take(2) + chat))
    @Test fun threePromosSuggest() = assertEquals(3, count(number, promos.take(3) + chat))
    @Test fun fourPromosReportFour() = assertEquals(4, count(number, promos + chat))
    @Test fun transactionalCashbackDoesNotCount() = assertEquals(0, count(number, promos.take(2) + transactional + transactional))
    @Test fun headersNeverGetTheBanner() = assertEquals(0, count(header, promos))
    @Test fun aUserChoiceSilencesIt() = assertEquals(0, count(number, promos, source = CategorySource.USER))
    @Test fun alreadyInOffersSilencesIt() = assertEquals(0, count(number, promos, category = Category.PROMOTIONS))
    @Test fun thresholdIsThree() = assertEquals(3, Classifier.PROMO_SUGGEST_THRESHOLD)

    @Test
    fun promoWordingIsDetected() {
        promos.forEach { assertTrue(it, Classifier.looksPromotional(it)) }
        chat.forEach { assertFalse(it, Classifier.looksPromotional(it)) }
        assertFalse(Classifier.looksPromotional(transactional))
    }

    @Test
    fun numbersStayInPeopleEvenWhenTheySendOffers() {
        val d = Classifier.classify(number, "9876543210", promos[0], emptyList())
        assertEquals(Category.PERSONAL, d.category)
    }

    // ----- reasons for "Why is this message here?" -----

    private fun decide(address: String, body: String, rules: List<SenderRule> = emptyList()) =
        Classifier.classify(SenderNormalizer.normalize(address), address, body, rules)

    @Test
    fun headerDecisionsCarryTheSuffix() {
        assertEquals(Classifier.Decision(Category.PROMOTIONS, CategorySource.HEADER, "P"), decide("AD-SHOPZY-P", "Hello"))
        assertEquals(Classifier.Decision(Category.TRANSACTIONS, CategorySource.HEADER, "S"), decide("VM-SWIGGY-S", "Your order is on the way"))
        assertEquals("T", decide("JD-AMAZON-T", "Your OTP is 123456").reason)
        assertEquals("G", decide("VK-UIDAI-G", "Aadhaar update").reason)
    }

    @Test
    fun keywordDecisionsNameThePhrase() {
        val promo = decide("VM-SHOPZY", "Flat 40% off this weekend only")
        assertEquals(CategorySource.KEYWORD, promo.source)
        assertEquals(Category.PROMOTIONS, promo.category)
        assertEquals("% off", promo.reason)
        val builtin = decide("VM-SHOPZY", "New arrivals. Reply STOP to opt out", listOf(rule("reply stop")))
        assertEquals("reply stop", builtin.reason)
        val pinned = decide("VM-SHOPZY", "Rs 499 debited for your order. Use code NEXT10 next time", listOf(rule("use code")))
        assertEquals("money that moved beats the offer wording, but a shop is not a bank", Category.TRANSACTIONS, pinned.category)
        assertEquals("debited", pinned.reason)
    }

    @Test
    fun userAndDefaultDecisions() {
        val userRule = SenderRule(pattern = "AD-SHOPZY-P", matchType = "family", category = Category.PERSONAL, createdBy = "user", createdAt = 1_700_000_000_000)
        assertEquals(Classifier.Decision(Category.PERSONAL, CategorySource.USER, "1700000000000"), decide("AD-SHOPZY-P", "Sale", listOf(userRule)))
        assertEquals("a rule on one exact ID leaves its sibling alone", Category.PROMOTIONS, decide("VM-SHOPZY-P", "Sale", listOf(userRule)).category)
        assertEquals(Classifier.Decision(Category.PERSONAL, CategorySource.DEFAULT, null), decide("9876543210", "Hi"))
        assertEquals(Classifier.Decision(Category.TRANSACTIONS, CategorySource.DEFAULT, null), decide("VM-IRCTCI", "PNR 1234567890 confirmed"))
    }

    private fun rule(pattern: String) = SenderRule(pattern = pattern, matchType = "keyword", category = Category.PROMOTIONS, createdBy = "builtin", createdAt = 0)

    // ----- Transactions: the money list only -----

    @Test
    fun listedBanksByTheirRegisteredIdGoToTransactions() {
        assertEquals(Classifier.Decision(Category.FINANCE, CategorySource.KEYWORD, "sender:VM-HDFCBK-S"), decide("VM-HDFCBK-S", "Your OTP for login is 123456"))
        assertEquals(Category.FINANCE, decide("JD-ICICIB-T", "OTP 445566 for txn of Rs 2,000").category)
        assertEquals(Category.FINANCE, decide("AX-AXISBK-S", "INR 500 spent on card XX1234").category)
        assertEquals(Category.FINANCE, decide("BZ-SBIINB-T", "Your a/c XX1234 is debited by Rs 100").category)
    }

    /** The list (resources/money_senders.tsv): banks' own words, third parties, and TRAI's 2020 register of bank, card and wallet headers. */
    @Test
    fun theListCoversBanksCardsAndWalletsByTheirSource() {
        assertEquals('C', MoneySenders.entry("ICICIT")!!.grade)
        assertEquals('A', MoneySenders.entry("BOBTXN")!!.grade)
        assertEquals('R', MoneySenders.entry("MAHABK")!!.grade)
        assertEquals(Category.FINANCE, decide("JX-ICICIT-S", "Card due Rs 5,000 on 5 Nov").category)
        assertEquals("a public bank from the register", Category.FINANCE, decide("AD-MAHABK-S", "Rs 100 debited").category)
        assertEquals("a co-operative bank from the register", Category.FINANCE, decide("VM-${MoneySenders.entries.first { "SAHKARI" in it.entity.uppercase() }.header}-S", "Rs 100 credited").category)
        assertEquals("an RBI-authorised wallet", Category.FINANCE, decide("VM-PHONPE-S", "Payment successful").category)
        assertEquals("Punjab National Bank", MoneySenders.displayName("PUNJAB NATIONAL BANK"))
        assertEquals("UCO Bank", MoneySenders.displayName("UCO BANK"))
        assertEquals("State Bank of India", MoneySenders.displayName("STATE BANK OF INDIA"))
        assertEquals("Kotak Mahindra Bank", MoneySenders.displayName("Kotak Mahindra Bank Ltd"))
        assertEquals("no non-bank that merely says BANK", null, MoneySenders.entries.firstOrNull { Regex("(?i)bankit|rackbank|school of banking|securities|insurance").containsMatchIn(it.entity) })
        assertTrue("every header has the TRAI shape", MoneySenders.entries.all { Regex("^[A-Z0-9]{3,6}$").matches(it.header) && it.source.isNotBlank() })
    }

    @Test
    fun noSuffixCountsOnlyBeforeJuly2025() {
        val before = MoneySenders.SUFFIX_CUTOFF - 86_400_000L
        val after = MoneySenders.SUFFIX_CUTOFF + 86_400_000L
        assertEquals(Category.FINANCE, decideAt("JM-HDFCBK", "Rs 100 debited", before).category)
        assertEquals(Category.TRANSACTIONS, decideAt("JM-HDFCBK", "Rs 100 debited", after).category)
    }

    @Test
    fun unlistedSendersStayOutWhateverTheirNameOrWords() {
        assertEquals("a bank-like name not on the list", Category.TRANSACTIONS, decide("AD-ZZBANK-S", "Statement ready").category)
        assertEquals("a BK ending is no longer enough", Category.TRANSACTIONS, decide("AD-QQQXBK-S", "Statement ready").category)
        assertEquals("broker", Category.TRANSACTIONS, decide("BP-ZERODH-S", "Contract note for 28-10-2026").category)
        assertEquals("money words from a shop", Category.TRANSACTIONS, decide("VM-AMAZON-S", "Refund of Rs 499 credited to your card").category)
        listOf("NSESMS", "CAMSGG", "MAXLIF", "HQLIFE", "PPFAMF").forEach {
            assertEquals(it, Category.TRANSACTIONS, decide("VM-$it-S", "Trade confirmed for 10 shares").category)
        }
    }

    @Test
    fun whatStaysOutOfFinance() {
        assertEquals("promo suffix wins", Category.PROMOTIONS, decide("AD-HDFCBK-P", "Pre-approved loan of Rs 5 lakh").category)
        assertEquals("a loan ad without a suffix", Category.PROMOTIONS, decide("VM-LOANZY", "Get a personal loan up to Rs 5 lakh, flat 10% off on fees").category)
        assertEquals("people stay people", Category.PERSONAL, decide("9876543210", "Sent you Rs 500 on UPI").category)
        assertEquals("an order, not money", Category.TRANSACTIONS, decide("VM-AMAZON-S", "Your order of Rs 499 has shipped").category)
        assertEquals("government", Category.TRANSACTIONS, decide("VK-HDFCBK-G", "Rs 100 debited").category)
    }

    @Test
    fun aUserMoveToTransactionsHoldsOnlyForRegisteredIds() {
        val kotak = SenderRule(pattern = "JM-KOTAKB-S", matchType = "family", category = Category.FINANCE, createdBy = "user", createdAt = 1)
        assertEquals(Category.FINANCE, decide("JM-KOTAKB-S", "Rs 10 debited", listOf(kotak)).category)
        val spoof = SenderRule(pattern = "KOTAKB-S", matchType = "family", category = Category.FINANCE, createdBy = "user", createdAt = 1)
        assertEquals(Category.TRANSACTIONS, decide("KOTAKB-S", "Rs 10 debited", listOf(spoof)).category)
    }

    @Test
    fun rulesOnABankNeverReachAnIdWithoutOperatorCode() {
        val header = SenderRule(pattern = "HDFCBK", matchType = "header", category = Category.PERSONAL, createdBy = "user", createdAt = 1)
        val contains = SenderRule(pattern = "HDFC", matchType = "contains", category = Category.PERSONAL, createdBy = "user", createdAt = 1)
        val prefix = SenderRule(pattern = "JM-HDFC", matchType = "prefix", category = Category.PERSONAL, createdBy = "user", createdAt = 1)
        for (r in listOf(header, contains, prefix)) {
            assertEquals(r.matchType, Category.PERSONAL, decide("JM-HDFCBK-S", "hi", listOf(r)).category)
        }
        for (addr in listOf("HDFCBK", "HDFCBK-S", "jm-hdfcbk-s", "AX-HDFCBANK")) {
            for (r in listOf(header, contains)) assertEquals("$addr ${r.matchType}", Category.TRANSACTIONS, decide(addr, "hi", listOf(r)).category)
        }
        val exact = SenderRule(pattern = "JM-HDFCBK-S", matchType = "family", category = Category.PERSONAL, createdBy = "user", createdAt = 1)
        assertEquals("case is part of the ID", Category.TRANSACTIONS, decide("jm-hdfcbk-s", "hi", listOf(exact)).category)
    }

    private fun decideAt(address: String, body: String, date: Long) =
        Classifier.classify(SenderNormalizer.normalize(address), address, body, emptyList(), date)
}
