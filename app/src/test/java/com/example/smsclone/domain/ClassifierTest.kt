package com.example.smsclone.domain

import com.example.smsclone.data.db.Category
import com.example.smsclone.data.db.CategorySource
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
}
