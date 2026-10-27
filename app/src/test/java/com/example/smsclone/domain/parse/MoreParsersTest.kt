package com.example.smsclone.domain.parse

import com.example.smsclone.data.db.ReminderType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

/** Orders, appointments, events and travel. Received 20 Oct 2026 10:00 IST. Fixtures are written fresh, in the shape Indian senders use. */
class MoreParsersTest {
    private val ist: TimeZone = TimeZone.getTimeZone("Asia/Kolkata")
    private val receivedAt: Long = Calendar.getInstance(ist).apply { clear(); set(2026, Calendar.OCTOBER, 20, 10, 0, 0) }.timeInMillis
    private fun stamp(ms: Long): String { val c = Calendar.getInstance(ist).apply { timeInMillis = ms }; return "%04d-%02d-%02d %02d:%02d".format(c.get(Calendar.YEAR), c.get(Calendar.MONTH) + 1, c.get(Calendar.DAY_OF_MONTH), c.get(Calendar.HOUR_OF_DAY), c.get(Calendar.MINUTE)) }
    private fun run(family: String, body: String) = ParserRegistry.run(body, family, receivedAt)

    data class Case(val family: String, val body: String, val type: String, val parser: String, val vendor: String?, val at: String?, val titleHas: String)

    private val orders = listOf(
        Case("AMAZON", "Your Amazon order 403-1234567-7654321 has shipped and is arriving by 26 Oct. Track: amzn.in/track/abc", ReminderType.ORDER, "order_ecom", "Amazon", "2026-10-26 23:59", "Amazon order"),
        Case("FLPKRT", "Flipkart: Your order OD123456789012345 is out for delivery and will be delivered today. Keep Rs 0 ready.", ReminderType.ORDER, "order_ecom", "Flipkart", null, "Flipkart order"),
        Case("MYNTRA", "Myntra order MYN9876543 has been shipped. Expected by 24 Oct 2026. Track at myntra.com/orders", ReminderType.ORDER, "order_ecom", "Myntra", "2026-10-24 23:59", "Myntra order"),
        Case("AJIOIN", "Thank you for your order! AJIO order FN1234567890 is placed and will arrive by 28-10-2026.", ReminderType.ORDER, "order_ecom", "Ajio", "2026-10-28 23:59", "Ajio order"),
        Case("DELHIV", "Delhivery: Your package from Nykaa (order NYK5566778) is in transit, arriving on 23 Oct.", ReminderType.ORDER, "order_ecom", "Delhivery", "2026-10-23 23:59", "Delhivery order"),
        Case("EKARTL", "Ekart: Shipment for order OD998877665544 dispatched. Expected delivery by 25 Oct 2026.", ReminderType.ORDER, "order_ecom", "Ekart", "2026-10-25 23:59", "Ekart order"),
        Case("BLUDRT", "Blue Dart consignment 12345678901 for your order has been shipped and is arriving by 22-Oct-26.", ReminderType.ORDER, "order_ecom", "Blue Dart", "2026-10-22 23:59", "Blue Dart order"),
        Case("MEESHO", "Meesho: Your order 112233445566 is on its way and arriving by 27 Oct.", ReminderType.ORDER, "order_ecom", "Meesho", "2026-10-27 23:59", "Meesho order"),
        Case("AMZNIN", "Amazon: Your package with order 171-7654321-1234567 has been delivered. Rate your experience.", ReminderType.ORDER, "order_ecom", "Amazon", null, "Amazon order"),
        Case("BIGBSK", "bigbasket order BB20261020123 confirmed. Delivery slot 21 Oct, 7:00 AM - 9:00 AM.", ReminderType.ORDER, "order_ecom", "bigbasket", "2026-10-21 23:59", "bigbasket order"),
    )

    private val appointments = listOf(
        Case("APOLLO", "Your appointment with Dr. Sen at Apollo Hospitals is confirmed for 28 Oct 2026, 11:30 AM. Reach 15 min early.", ReminderType.APPOINTMENT, "appointment_health", "Apollo", "2026-10-28 11:30", "Dr. Sen"),
        Case("PRACTO", "Practo: Consultation with Dr. Anjali Mehta booked on 22-10-2026 at 5:00 PM at Skin Clinic, Andheri.", ReminderType.APPOINTMENT, "appointment_health", "Practo", "2026-10-22 17:00", "Dr. Anjali Mehta"),
        Case("FORTIS", "Fortis: Your appointment is scheduled on 24 Oct at 10:15 AM with Dr. R. Iyer, Cardiology.", ReminderType.APPOINTMENT, "appointment_health", "Fortis", "2026-10-24 10:15", "Dr. R. Iyer"),
        Case("MAXHLT", "Max Healthcare: Appointment confirmed for 30/10/2026 09:00 AM. Dr. Kapoor, OPD Block B.", ReminderType.APPOINTMENT, "appointment_health", "Max Healthcare", "2026-10-30 09:00", "Dr. Kapoor"),
        Case("MANIPL", "Manipal Hospitals: Lab test sample collection scheduled on 21 Oct 2026 at 7:30 AM at your home.", ReminderType.APPOINTMENT, "appointment_health", "Manipal", "2026-10-21 07:30", "Manipal appointment"),
        Case("MEDANT", "Medanta: Your consultation with Dr. Verma has been fixed for 2nd Nov, 4 PM. Bring previous reports.", ReminderType.APPOINTMENT, "appointment_health", "Medanta", "2026-11-02 16:00", "Dr. Verma"),
        Case("NARAYN", "Narayana Health: Reminder, your appointment is on 23-Oct-2026 at 12:00 PM with Dr. S. Rao.", ReminderType.APPOINTMENT, "appointment_health", "Narayana", "2026-10-23 12:00", "Dr. S. Rao"),
        Case("VM-CLINIC", "Dental clinic: Your appointment is confirmed on 25 Oct 2026 at 6:30 PM with Dr. Nair.", ReminderType.APPOINTMENT, "appointment_health", null, "2026-10-25 18:30", "Dr. Nair"),
        Case("APOLLO", "Apollo 24|7: Health check booked for 29 Oct 2026, 8:00 AM at Apollo Jubilee Hills.", ReminderType.APPOINTMENT, "appointment_health", "Apollo", "2026-10-29 08:00", "Apollo appointment"),
        Case("PRACTO", "Practo: Doctor consultation with Dr. Bose is confirmed for 26-10-2026, 3:45 PM.", ReminderType.APPOINTMENT, "appointment_health", "Practo", "2026-10-26 15:45", "Dr. Bose"),
    )

    private val events = listOf(
        Case("BKMYSH", "BookMyShow: Your tickets for 'Dune Part Three' at PVR Phoenix are confirmed. Sat 01 Nov 2026, 7:00 PM. Seats G12, G13. Booking ID WXYZ1234.", ReminderType.EVENT, "event_ticket", "BookMyShow", "2026-11-01 19:00", "Dune Part Three"),
        Case("DISTRC", "District: Booking confirmed for \"Arijit Singh Live\" at Jio Garden on 15 Nov 2026 at 6:30 PM. Booking ID DST556677.", ReminderType.EVENT, "event_ticket", "District", "2026-11-15 18:30", "Arijit Singh Live"),
        Case("BMSHOW", "Your booking is confirmed! Movie: 'Pushpa 3', INOX Garuda, Screen 2, Seats D5, D6, 24 Oct 2026 9:15 PM.", ReminderType.EVENT, "event_ticket", "BookMyShow", "2026-10-24 21:15", "Pushpa 3"),
        Case("PAYTMM", "Paytm Insider: Tickets booked for 'Comedy Night with Zakir' at Phoenix Marketcity on 31-10-2026, 8:00 PM. Enjoy the show!", ReminderType.EVENT, "event_ticket", "Paytm Insider", "2026-10-31 20:00", "Comedy Night with Zakir"),
        Case("BKMYSH", "BookMyShow: Seats A1, A2 confirmed for 'IPL Final' at Wankhede Stadium on 29 Oct at 7:30 PM. Booking ID IPL998877.", ReminderType.EVENT, "event_ticket", "BookMyShow", "2026-10-29 19:30", "IPL Final"),
        Case("DISTRC", "District: Your concert tickets for \"Coldplay Mumbai\" on 20 Nov 2026 7:00 PM at DY Patil Stadium are confirmed.", ReminderType.EVENT, "event_ticket", "District", "2026-11-20 19:00", "Coldplay Mumbai"),
        Case("BKMYSH", "Booking confirmed: 'Stand-up Night' at Canvas Laugh Club, Screen 1, Seats B7 on 22 Oct 2026, 8:30 PM. Enjoy!", ReminderType.EVENT, "event_ticket", "BookMyShow", "2026-10-22 20:30", "Stand-up Night"),
        Case("BMSHOW", "BookMyShow: Tickets for 'Kantara 2' confirmed. Cinepolis Nexus, Screen 4, Seats H10, H11. 26 Oct 2026, 10:00 PM.", ReminderType.EVENT, "event_ticket", "BookMyShow", "2026-10-26 22:00", "Kantara 2"),
        Case("PAYTMM", "Paytm Insider: Your tickets for 'Sunburn Arena' are booked. 05 Dec 2026, 4:00 PM, Mahalaxmi Race Course. Booking ID SUN123456.", ReminderType.EVENT, "event_ticket", "Paytm Insider", "2026-12-05 16:00", "Sunburn Arena"),
        Case("DISTRC", "District: Booking ID DST112233 confirmed for \"Mumbai vs Chennai\" match at Wankhede on 03 Nov 2026, 7:30 PM. See you there!", ReminderType.EVENT, "event_ticket", "District", "2026-11-03 19:30", "Mumbai vs Chennai"),
    )

    private val rail = listOf(
        Case("IRCTCI", "PNR:4512345678,TRN:12951,DOJ:05-11-26,SL,HWH-NDLS,Dep:16:55,S4 23,S4 25,Fare:1250. IRCTC", ReminderType.TRAVEL, "travel_rail", "IRCTC", "2026-11-05 16:55", "HWH → NDLS"),
        Case("IRCTC", "Your ticket is confirmed. PNR 2345678901, Train 12002 Shatabdi, from New Delhi to Bhopal, DOJ 28-10-2026, Dep 06:00, Coach C3 Seat 45.", ReminderType.TRAVEL, "travel_rail", "IRCTC", "2026-10-28 06:00", "New Delhi → Bhopal"),
        Case("IRCTCI", "PNR 8899001122 CNF. Train 22691 Rajdhani Exp, SBC to NZM, Date of journey 30-10-2026, Departure 20:00, B2 14.", ReminderType.TRAVEL, "travel_rail", "IRCTC", "2026-10-30 20:00", "SBC → NZM"),
        Case("MKMYTR", "MakeMyTrip: Train booking confirmed. PNR: 6677889900, Train 12627, Bangalore to Chennai, DOJ 24 Oct 2026, Dep 08:30, Coach A1 Berth 12.", ReminderType.TRAVEL, "travel_rail", "MakeMyTrip", "2026-10-24 08:30", "Bangalore → Chennai"),
        Case("IXIGOO", "ixigo: PNR 1122334455 confirmed. TRN 12309, PNBE-NDLS, DOJ 02-11-2026, Dep 19:30, Coach B1 Berth 33.", ReminderType.TRAVEL, "travel_rail", "ixigo", "2026-11-02 19:30", "PNBE → NDLS"),
        Case("IRCTCI", "PNR:9988776655,TRN:12723,DOJ:26-10-26,3A,HYB-NDLS,Dep:06:25,B3 41. Boarding at Secunderabad. IRCTC", ReminderType.TRAVEL, "travel_rail", "IRCTC", "2026-10-26 06:25", "HYB → NDLS"),
        Case("GOIBIB", "Goibibo: Your train ticket PNR 4433221100 is confirmed. Train 12430, Lucknow to New Delhi, DOJ 27 Oct 2026, departs 22:50.", ReminderType.TRAVEL, "travel_rail", "Goibibo", "2026-10-27 22:50", "Lucknow → New Delhi"),
        Case("IRCTC", "Booking confirmed PNR No 5566778899, Train no 12259 Duronto, from Sealdah to Delhi, DOJ 03/11/2026, Dep 07:10, Coach A2 Seat 7.", ReminderType.TRAVEL, "travel_rail", "IRCTC", "2026-11-03 07:10", "Sealdah → Delhi"),
        Case("CLRTRP", "Cleartrip: Train booked. PNR 2233445566, TRN 12621 Tamil Nadu Exp, MAS-NDLS, DOJ 29-10-2026, Dep 22:10, S9 12.", ReminderType.TRAVEL, "travel_rail", "Cleartrip", "2026-10-29 22:10", "MAS → NDLS"),
        Case("IRCTCI", "PNR:3344556677,TRN:12301,DOJ:31-10-26,2A,HWH-NDLS,Dep:16:50,A1 21,Fare:3200. Have a safe journey. IRCTC", ReminderType.TRAVEL, "travel_rail", "IRCTC", "2026-10-31 16:50", "HWH → NDLS"),
    )

    private val air = listOf(
        Case("INDIGO", "IndiGo: PNR ABC123 confirmed. Flight 6E 2345, BLR to DEL, departs 28 Oct 2026 at 07:15. Web check-in at goindigo.in/checkin", ReminderType.TRAVEL, "travel_air", "IndiGo", "2026-10-28 07:15", "BLR → DEL"),
        Case("AIRIND", "Air India: Booking ref XYZ789 confirmed for AI 101, Mumbai to Delhi, departure 30-10-2026 18:40, Terminal 2.", ReminderType.TRAVEL, "travel_air", "Air India", "2026-10-30 18:40", "Mumbai → Delhi"),
        Case("VISTAR", "Vistara: Your flight UK 955 from DEL to BOM on 25 Oct 2026 departs at 09:00. PNR Q1W2E3.", ReminderType.TRAVEL, "travel_air", "Vistara", "2026-10-25 09:00", "DEL → BOM"),
        Case("AKASAA", "Akasa Air: PNR K9L8M7 confirmed. QP 1403 BOM-GOI, departs 02 Nov 2026, 12:30. Boarding gate opens 45 min before.", ReminderType.TRAVEL, "travel_air", "Akasa", "2026-11-02 12:30", "BOM → GOI"),
        Case("SPICEJ", "SpiceJet: Booking confirmed, PNR SG4D5F. Flight SG 8163 from Hyderabad to Pune departs 27/10/2026 at 6:50 AM.", ReminderType.TRAVEL, "travel_air", "SpiceJet", "2026-10-27 06:50", "Hyderabad → Pune"),
        Case("MKMYTR", "MakeMyTrip: Flight booked. PNR R4T5Y6, IndiGo 6E 6114, CCU to BLR, departure 29 Oct 2026 21:05.", ReminderType.TRAVEL, "travel_air", "MakeMyTrip", "2026-10-29 21:05", "CCU → BLR"),
        Case("AIXPRS", "Air India Express: Confirmation no IX7H8J for IX 1312, Kochi to Dubai, departs 05-11-2026 at 03:20. Terminal 3.", ReminderType.TRAVEL, "travel_air", "Air India Express", "2026-11-05 03:20", "Kochi → Dubai"),
        Case("INDIGO", "IndiGo: Reminder, your flight 6E 455 DEL-PNQ departs on 22 Oct 2026 at 20:15. PNR ZX9C8V. Reach the airport 2 hrs prior.", ReminderType.TRAVEL, "travel_air", "IndiGo", "2026-10-22 20:15", "DEL → PNQ"),
        Case("GOIBIB", "Goibibo: Your Vistara flight UK 811 from Delhi to Goa on 01 Nov 2026 departs 10:25. Booking ID V5B6N7.", ReminderType.TRAVEL, "travel_air", "Goibibo", "2026-11-01 10:25", "Delhi → Goa"),
        Case("CLRTRP", "Cleartrip: PNR H2J3K4 confirmed. Air India AI 640, BOM to MAA, departs 24 Oct 2026 at 15:55.", ReminderType.TRAVEL, "travel_air", "Cleartrip", "2026-10-24 15:55", "BOM → MAA"),
    )

    private val bus = listOf(
        Case("REDBUS", "redBus: Ticket TIN RB1234567890 confirmed. Bangalore to Hyderabad on 25 Oct 2026, departure 10:30 PM. Seat 12A. Boarding point Silk Board at 10:15 PM.", ReminderType.TRAVEL, "travel_bus", "redBus", "2026-10-25 22:30", "Bangalore → Hyderabad"),
        Case("ABHIBS", "AbhiBus: Your bus ticket AB998877 is confirmed. Hyderabad to Vijayawada, DOJ 23-10-2026, Dep 11:00 PM, Seats 5, 6.", ReminderType.TRAVEL, "travel_bus", "AbhiBus", "2026-10-23 23:00", "Hyderabad → Vijayawada"),
        Case("KSRTCB", "KSRTC: Ticket No K1122334 booked. Bangalore to Mysore on 21 Oct 2026, departure 07:00 AM, Seat 21.", ReminderType.TRAVEL, "travel_bus", "KSRTC", "2026-10-21 07:00", "Bangalore → Mysore"),
        Case("MSRTCB", "MSRTC: Bus ticket confirmed, TIN MS5566778. Mumbai to Pune, DOJ 22/10/2026 at 6:30 AM, Seat 14.", ReminderType.TRAVEL, "travel_bus", "MSRTC", "2026-10-22 06:30", "Mumbai → Pune"),
        Case("REDBUS", "redBus: Booked! Ticket RB5544332211, Chennai to Coimbatore, 28 Oct 2026 9:45 PM, Seat L3. Boarding point Koyambedu.", ReminderType.TRAVEL, "travel_bus", "redBus", "2026-10-28 21:45", "Chennai → Coimbatore"),
        Case("VRLTRV", "VRL Travels: Your bus ticket is confirmed. Ticket no VRL778899, Hubli to Bangalore, 24-10-2026, Dep 09:30 PM, Seat 8.", ReminderType.TRAVEL, "travel_bus", "VRL", "2026-10-24 21:30", "Hubli → Bangalore"),
        Case("INTRCT", "IntrCity SmartBus: Ticket IC123456 confirmed. Delhi to Jaipur on 26 Oct 2026, departure 11:30 PM. Seat 3B. Boarding point Kashmere Gate.", ReminderType.TRAVEL, "travel_bus", "IntrCity", "2026-10-26 23:30", "Delhi → Jaipur"),
        Case("ZINGBS", "zingbus: Your ticket ZB556677 is confirmed. Chandigarh to Delhi, DOJ 30 Oct 2026, Dep 05:00 AM, Seat 17.", ReminderType.TRAVEL, "travel_bus", "zingbus", "2026-10-30 05:00", "Chandigarh → Delhi"),
        Case("APSRTC", "APSRTC: Ticket TIN AP112233 booked. Vijayawada to Tirupati on 27-10-2026 at 10:00 PM, Seats 11, 12.", ReminderType.TRAVEL, "travel_bus", "APSRTC", "2026-10-27 22:00", "Vijayawada → Tirupati"),
        Case("ABHIBS", "AbhiBus: Bus ticket AB445566 confirmed for Pune to Goa, DOJ 01-11-2026, departure 08:00 PM, Seat 19.", ReminderType.TRAVEL, "travel_bus", "AbhiBus", "2026-11-01 20:00", "Pune → Goa"),
    )

    private fun check(cases: List<Case>) {
        for (c in cases) {
            val e = run(c.family, c.body)
            assertNotNull("no card for: ${c.body}", e); e!!
            assertEquals("type for: ${c.body}", c.type, e.type)
            assertTrue("parser for: ${c.body} -> ${e.dedupeKey}", e.dedupeKey.startsWith(c.parser + ":"))
            if (c.vendor != null) assertEquals("vendor for: ${c.body}", c.vendor, e.vendor)
            if (c.at != null) assertEquals("time for: ${c.body}", c.at, stamp(e.dueAt!!)) else assertNull("no date for: ${c.body}", e.dueAt)
            assertTrue("title '${e.title}' should contain '${c.titleHas}' for: ${c.body}", e.title.contains(c.titleHas))
        }
    }

    @Test fun orders() = check(orders)
    @Test fun appointments() = check(appointments)
    @Test fun events() = check(events)
    @Test fun rail() = check(rail)
    @Test fun air() = check(air)
    @Test fun bus() = check(bus)

    @Test
    fun eventVenueStopsBeforeTheVerb() {
        val e = run("BKMYSH", "BookMyShow: Your tickets for 'Dune Part Three' at PVR Phoenix are confirmed. Sat 01 Nov 2026, 7:00 PM. Seats G12, G13.")!!
        assertEquals("PVR Phoenix · Seats G12, G13 · BookMyShow", e.subtitle)
    }

    @Test
    fun deliveredOrdersAreClosed() {
        assertTrue(OrderParser.isClosed("Your package has been delivered."))
        assertTrue(!OrderParser.isClosed("Your package is out for delivery."))
    }

    @Test
    fun noiseMakesNoCard() {
        val none = listOf(
            "AMAZON" to "Amazon Great Indian Festival is live! Up to 80% off. Shop now. T&C apply.",
            "IRCTCI" to "Your IRCTC OTP is 445566. Do not share.",
            "INDIGO" to "IndiGo: Fares starting Rs 1,499. Book now at goindigo.in. T&C apply.",
            "APOLLO" to "Apollo Pharmacy: Flat 20% off on medicines this week. Order now.",
            "REDBUS" to "redBus: Your ticket RB123 has been cancelled and refund of Rs 850 initiated.",
        )
        for ((f, b) in none) assertNull("unexpected card for: $b", run(f, b))
    }

    @Test
    fun extractorsReadTimesAndRoutes() {
        assertEquals(19 to 0, Extractors.timeOfDay("show at 7:00 PM"))
        assertEquals(0 to 30, Extractors.timeOfDay("at 12:30 am"))
        assertEquals(16 to 55, Extractors.timeOfDay("Dep:16:55"))
        assertEquals("Mumbai → Delhi", Extractors.route("from Mumbai to Delhi on"))
        assertEquals("HWH → NDLS", Extractors.route("SL,HWH-NDLS,Dep"))
        assertEquals("4512345678", Extractors.railPnr("PNR:4512345678,TRN"))
        assertEquals("ABC123", Extractors.airPnr("PNR ABC123 confirmed"))
    }
}
