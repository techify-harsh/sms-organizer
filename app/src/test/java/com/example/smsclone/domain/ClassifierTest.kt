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
        assertEquals("money that moved beats the offer wording", Category.FINANCE, pinned.category)
        assertEquals("debited", pinned.reason)
    }

    @Test
    fun userAndDefaultDecisions() {
        val userRule = SenderRule(pattern = "SHOPZY", matchType = "family", category = Category.PERSONAL, createdBy = "user", createdAt = 1_700_000_000_000)
        assertEquals(Classifier.Decision(Category.PERSONAL, CategorySource.USER, "1700000000000"), decide("AD-SHOPZY-P", "Sale", listOf(userRule)))
        assertEquals(Classifier.Decision(Category.PERSONAL, CategorySource.DEFAULT, null), decide("9876543210", "Hi"))
        assertEquals(Classifier.Decision(Category.TRANSACTIONS, CategorySource.DEFAULT, null), decide("VM-IRCTCI", "PNR 1234567890 confirmed"))
    }

    private fun rule(pattern: String) = SenderRule(pattern = pattern, matchType = "keyword", category = Category.PROMOTIONS, createdBy = "builtin", createdAt = 0)

    // ----- Finance -----

    @Test
    fun banksCardsAndPaymentAppsGoToFinance() {
        assertEquals(Classifier.Decision(Category.FINANCE, CategorySource.KEYWORD, "sender:HDFCBK"), decide("VM-HDFCBK-S", "Your OTP for login is 123456"))
        assertEquals(Category.FINANCE, decide("JD-ICICIT-T", "OTP 445566 for txn of Rs 2,000").category)
        assertEquals("an unlisted bank by its ID", Category.FINANCE, decide("AD-MAHABK-S", "Statement ready").category)
        assertEquals(Category.FINANCE, decide("VM-PHONPE", "Payment successful").category)
        assertEquals(Category.FINANCE, decide("BP-ZERODH-S", "Contract note for 28-10-2026").category)
    }

    @Test
    fun moneyWordsWithAnAmountGoToFinance() {
        val upi = decide("VM-PAYZAP-S", "Rs 250.00 debited from A/c XX1234 via UPI to swiggy@ybl")
        assertEquals(Category.FINANCE, upi.category)
        assertEquals("debited", upi.reason)
        assertEquals(Category.FINANCE, decide("VM-HATHWY-S", "Bill amount Rs 850 for account 7788 due on 20-12-2026").category)
        assertEquals("a refund on a shop's ID", Category.FINANCE, decide("VM-AMAZON-S", "Refund of Rs 499 credited to your card").category)
    }

    @Test
    fun whatStaysOutOfFinance() {
        assertEquals("promo suffix wins", Category.PROMOTIONS, decide("AD-HDFCBK-P", "Pre-approved loan of Rs 5 lakh").category)
        assertEquals("a loan ad without a suffix", Category.PROMOTIONS, decide("VM-LOANZY", "Get a personal loan up to Rs 5 lakh, flat 10% off on fees").category)
        assertEquals("people stay people", Category.PERSONAL, decide("9876543210", "Sent you Rs 500 on UPI").category)
        assertEquals("an order, not money", Category.TRANSACTIONS, decide("VM-AMAZON-S", "Your order of Rs 499 has shipped").category)
        assertEquals("no amount, no Finance", Category.TRANSACTIONS, decide("VM-IRCTCI", "Your account password was changed").category)
        assertEquals("'emi' inside a word", Category.TRANSACTIONS, decide("VM-CLINIC", "Reminder: appointment fee Rs 300 tomorrow").category)
    }

    @Test
    fun marketsFundsAndInsurersGoToFinanceBySender() {
        listOf("NSESMS", "NSEIPO", "BSELTD", "CDSLEV", "NSDLDP", "CAMSGG", "KFINTH", "PPFAMF", "QNTAMC", "MAXLIF", "HQLIFE")
            .forEach { assertEquals(it, Category.FINANCE, decide("VM-$it-S", "Trade confirmed for 10 shares").category) }
        assertEquals("a courier is not money", Category.TRANSACTIONS, decide("VM-BLUDRT-S", "Shipment out for delivery").category)
    }

    @Test
    fun aShopThatMostlySendsOrdersStaysInUpdates() {
        val refund = "Refund of Rs 249 debited back to your card for order 5521"
        val shop = Classifier.classify(SenderNormalizer.normalize("VM-SWIGGY-S"), "VM-SWIGGY-S", refund, emptyList()) { false }
        assertEquals(Category.TRANSACTIONS, shop.category)
        val payApp = Classifier.classify(SenderNormalizer.normalize("VM-PAYZAP-S"), "VM-PAYZAP-S", refund, emptyList()) { true }
        assertEquals(Category.FINANCE, payApp.category)
        var asked = false
        Classifier.classify(SenderNormalizer.normalize("VM-HDFCBK-S"), "VM-HDFCBK-S", refund, emptyList()) { asked = true; false }
        assertEquals("a bank is never asked", false, asked)
    }
}
