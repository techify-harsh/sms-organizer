package com.example.smsclone.e2e

import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.smsclone.data.db.Category
import com.example.smsclone.data.db.CategorySource
import com.example.smsclone.data.sms.SenderNormalizer
import com.example.smsclone.ui.MainActivity
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** F07 via the suggestion: a number that keeps sending offers gets a "Move to Offers" banner on its chat. */
@RunWith(AndroidJUnit4::class)
class F07PromoSuggestionTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()
    private lateinit var h: Harness

    @Before fun setUp() { h = Harness(rule) }
    @After fun tearDown() { h.cleanup() }

    private val promos = listOf(
        "Earn Rs 50000 a month from home! Reply YES. T&C apply",
        "Flat 60% off on all kurtas today only. Shop now",
        "Use code SAVE20 for 20% cashback on your next order",
    )

    @Test
    fun f07_h3_threePromosOfferAMoveThatSticks() {
        val number = h.number("3301")
        promos.take(2).forEach { h.receive(number, it) }
        h.openThread(SenderNormalizer.displayPhone(number))
        h.waitForText(promos[1])
        h.waitGone("read like offers", substring = true, timeoutMs = 2_000)

        h.receive(number, promos[2])
        h.waitForText("3 messages from this number read like offers", substring = true)
        h.assertClickablesLabelled("conversation with suggestion")
        h.text("Move to Offers").performClick()
        h.waitGone("read like offers", substring = true)

        val family = h.family(number)
        h.waitFor(5_000, "moved") { h.thread(family)?.category == Category.PROMOTIONS }
        assertEquals(CategorySource.USER, h.thread(family)?.categorySource)
        assertNotNull("future rule written", h.userRule(family))
        assertEquals(Category.PROMOTIONS, h.receive(number, "Thanks for chatting, talk soon").thread.category)
    }

    @Test
    fun f07_e3_keepInPeopleSilencesTheBanner() {
        val number = h.number("3302")
        promos.forEach { h.receive(number, it) }
        h.openThread(SenderNormalizer.displayPhone(number))
        h.waitForText("read like offers", substring = true)
        h.text("Keep in People").performClick()
        h.waitGone("read like offers", substring = true)
        h.receive(number, "Mega sale, 70% off, shop now")
        h.waitForText("Mega sale, 70% off, shop now")
        h.waitGone("read like offers", substring = true, timeoutMs = 2_000)
        assertEquals(Category.PERSONAL, h.thread(h.family(number))?.category)
    }
}
