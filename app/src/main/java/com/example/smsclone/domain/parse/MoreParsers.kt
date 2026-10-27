package com.example.smsclone.domain.parse

import com.example.smsclone.data.db.ReminderType
import java.util.Locale

/** Vendors for shops, clinics, ticketing and travel, by header then by body words. */
object MoreVendors {
    private val byFamily = linkedMapOf(
        "AMAZON" to "Amazon", "AMZNIN" to "Amazon", "FLPKRT" to "Flipkart", "FLIPKT" to "Flipkart", "MYNTRA" to "Myntra", "AJIO" to "Ajio", "MEESHO" to "Meesho",
        "NYKAA" to "Nykaa", "BLINKT" to "Blinkit", "ZEPTO" to "Zepto", "BIGBSK" to "bigbasket", "SWIGGY" to "Swiggy", "ZOMATO" to "Zomato", "DELHIV" to "Delhivery",
        "BLUDRT" to "Blue Dart", "EKARTL" to "Ekart", "DTDC" to "DTDC", "XPRSBZ" to "Xpressbees", "APOLLO" to "Apollo", "PRACTO" to "Practo", "FORTIS" to "Fortis",
        "MAXHLT" to "Max Healthcare", "MANIPL" to "Manipal", "NARAYN" to "Narayana", "MEDANT" to "Medanta", "BKMYSH" to "BookMyShow", "BMSHOW" to "BookMyShow",
        "DISTRC" to "District", "IRCTCI" to "IRCTC", "IRCTC" to "IRCTC", "INDIGO" to "IndiGo", "AIRIND" to "Air India", "VISTAR" to "Vistara",
        "AKASAA" to "Akasa", "SPICEJ" to "SpiceJet", "AIXPRS" to "Air India Express", "REDBUS" to "redBus", "ABHIBS" to "AbhiBus", "MKMYTR" to "MakeMyTrip", "GOIBIB" to "Goibibo", "IXIGOO" to "ixigo", "CLRTRP" to "Cleartrip", "EASEMY" to "EaseMyTrip",
    )
    private val byBody = linkedMapOf(
        "amazon" to "Amazon", "flipkart" to "Flipkart", "myntra" to "Myntra", "ajio" to "Ajio", "meesho" to "Meesho", "nykaa" to "Nykaa", "blinkit" to "Blinkit", "zepto" to "Zepto", "bigbasket" to "bigbasket",
        "swiggy" to "Swiggy", "zomato" to "Zomato", "delhivery" to "Delhivery", "blue dart" to "Blue Dart", "bluedart" to "Blue Dart", "ekart" to "Ekart", "dtdc" to "DTDC", "xpressbees" to "Xpressbees",
        "apollo" to "Apollo", "practo" to "Practo", "fortis" to "Fortis", "max healthcare" to "Max Healthcare", "manipal" to "Manipal", "narayana" to "Narayana", "medanta" to "Medanta",
        "bookmyshow" to "BookMyShow", "district" to "District", "paytm insider" to "Paytm Insider", "irctc" to "IRCTC", "indigo" to "IndiGo", "air india express" to "Air India Express", "air india" to "Air India", "vistara" to "Vistara",
        "akasa" to "Akasa", "spicejet" to "SpiceJet", "redbus" to "redBus", "abhibus" to "AbhiBus", "makemytrip" to "MakeMyTrip", "goibibo" to "Goibibo", "ixigo" to "ixigo", "cleartrip" to "Cleartrip", "easemytrip" to "EaseMyTrip",
        "ksrtc" to "KSRTC", "msrtc" to "MSRTC", "apsrtc" to "APSRTC", "tsrtc" to "TSRTC", "vrl" to "VRL", "intrcity" to "IntrCity", "zingbus" to "zingbus",
    )

    fun name(family: String, body: String): String? {
        val fam = family.uppercase(Locale.ROOT)
        byFamily.entries.sortedByDescending { it.key.length }.firstOrNull { fam.contains(it.key) }?.let { return it.value }
        val lower = " ${body.lowercase(Locale.ROOT)} "
        byBody.entries.sortedByDescending { it.key.length }.firstOrNull { lower.contains(it.key) }?.let { return it.value }
        return null
    }
}

/** Shop orders: placed, shipped, out for delivery, delivered. The card follows the order; "delivered" closes it. */
object OrderParser : Parser {
    override val id = "order_ecom"
    override val version = 1
    private val orderWord = Regex("\\b(order|shipment|package|parcel|consignment|delivery)\\b", RegexOption.IGNORE_CASE)
    private val statusWords = listOf(
        "delivered" to Regex("\\b(has been delivered|was delivered|delivered successfully|is delivered|delivered today)\\b", RegexOption.IGNORE_CASE),
        "out for delivery" to Regex("\\b(out for delivery|arriving today|will be delivered today|reaching you today)\\b", RegexOption.IGNORE_CASE),
        "shipped" to Regex("\\b(has been shipped|has shipped|is shipped|shipped|dispatched|on its way|in transit|arriving)\\b", RegexOption.IGNORE_CASE),
        "placed" to Regex("\\b(order (?:is )?(?:placed|confirmed|received)|order\\s+\\S+\\s+(?:is\\s+)?(?:confirmed|placed)|thank you for your order|order confirmation|has been placed)\\b", RegexOption.IGNORE_CASE),
    )

    override fun matches(body: String): Boolean =
        orderWord.containsMatchIn(body) && statusWords.any { it.second.containsMatchIn(body) } && !Regex("\\b(bill|otp|due)\\b", RegexOption.IGNORE_CASE).containsMatchIn(body)

    override fun extract(body: String, family: String, receivedAt: Long): Extracted? {
        val vendor = MoreVendors.name(family, body) ?: "Order"
        val status = statusWords.first { it.second.containsMatchIn(body) }.first
        val orderId = Extractors.orderId(body)
        val eta = if (status == "delivered") null else Extractors.dueDate(body, hints = listOf("arriving by", "arriving on", "arriving", "expected by", "expected on", "delivery by", "by", "on"), now = receivedAt)
        val subtitle = listOfNotNull(status.replaceFirstChar { it.uppercase() }, orderId?.let { "Order $it" }).joinToString(" · ")
        return Extracted(
            type = ReminderType.ORDER,
            title = "$vendor order",
            subtitle = subtitle,
            vendor = vendor,
            amountPaise = null,
            dueAt = eta,
            actionLabel = "Track",
            actionUrl = Extractors.link(body),
            dedupeKey = "$id:${vendor.lowercase(Locale.ROOT)}:${orderId ?: receivedAt / 86_400_000L}",
        )
    }

    fun isClosed(body: String): Boolean = statusWords.first().second.containsMatchIn(body)
}

/** Doctor and clinic appointments. */
object AppointmentParser : Parser {
    override val id = "appointment_health"
    override val version = 1
    private val word = Regex("\\b(appointment|consultation|consult|doctor|dr\\.?|clinic|hospital|lab test|sample collection|health check)\\b", RegexOption.IGNORE_CASE)
    private val confirmed = Regex("\\b(confirmed|booked|scheduled|is at|is on|has been fixed|reminder)\\b", RegexOption.IGNORE_CASE)
    private val doctor = Regex("\\b(Dr\\.?\\s+[A-Z][A-Za-z.]+(?:\\s+[A-Z][A-Za-z.]+)?)")
    private val cancelled = Regex("\\b(cancelled|canceled|rescheduled)\\b", RegexOption.IGNORE_CASE)

    override fun matches(body: String): Boolean =
        word.containsMatchIn(body) && confirmed.containsMatchIn(body) && !cancelled.containsMatchIn(body) && !Regex("\\b(bill|otp|due|offer)\\b", RegexOption.IGNORE_CASE).containsMatchIn(body)

    override fun extract(body: String, family: String, receivedAt: Long): Extracted? {
        val at = Extractors.dateTime(body, receivedAt) ?: return null
        val vendor = MoreVendors.name(family, body)
        val doc = doctor.find(body)?.groupValues?.get(1)?.trimEnd('.')
        val title = doc ?: (vendor?.let { "$it appointment" } ?: "Appointment")
        val subtitle = listOfNotNull(vendor?.takeIf { doc != null }, if (doc == null && vendor == null) null else null).joinToString(" · ").ifBlank { null }
        return Extracted(
            type = ReminderType.APPOINTMENT,
            title = title,
            subtitle = subtitle ?: "Appointment",
            vendor = vendor,
            amountPaise = null,
            dueAt = at,
            actionLabel = null,
            actionUrl = Extractors.link(body),
            dedupeKey = "$id:${(doc ?: vendor ?: "appt").lowercase(Locale.ROOT)}:${at / 60_000L}",
        )
    }
}

/** Movie and event tickets. */
object EventParser : Parser {
    override val id = "event_ticket"
    override val version = 1
    private val word = Regex("\\b(ticket|tickets|booking|seats?|screen|show|movie|concert|match|event)\\b", RegexOption.IGNORE_CASE)
    private val confirmed = Regex("\\b(confirmed|booked|booking id|enjoy|see you)\\b", RegexOption.IGNORE_CASE)
    private val quoted = Regex("[\"“']([^\"”']{2,60})[\"”']")
    private val forTitle = Regex("\\b(?:for|to)\\s+([A-Z][A-Za-z0-9:&' -]{2,50}?)\\s+(?:at|on|is|are)\\b")

    override fun matches(body: String): Boolean =
        word.containsMatchIn(body) && confirmed.containsMatchIn(body) &&
            Regex("\\b(bookmyshow|district|insider|pvr|inox|cinepolis|screen|seats?|show|concert|match)\\b", RegexOption.IGNORE_CASE).containsMatchIn(body) &&
            !Regex("\\b(pnr|flight|train|bus|bill|otp)\\b", RegexOption.IGNORE_CASE).containsMatchIn(body)

    override fun extract(body: String, family: String, receivedAt: Long): Extracted? {
        val at = Extractors.dateTime(body, receivedAt) ?: return null
        val vendor = MoreVendors.name(family, body)
        val name = quoted.find(body)?.groupValues?.get(1)?.trim() ?: forTitle.find(body)?.groupValues?.get(1)?.trim() ?: "Your booking"
        val seats = Regex("\\bseats?\\s*[:#-]?\\s*([A-Z]{1,2}\\d{1,3}(?:\\s*,\\s*[A-Z]{1,2}\\d{1,3})*)", RegexOption.IGNORE_CASE).find(body)?.groupValues?.get(1)
        val venue = Regex("\\bat\\s+([A-Z][A-Za-z0-9&' .-]{3,40}?)(?=\\s+(?:on|are|is|for)\\b|,|\\.|$)").find(body)?.groupValues?.get(1)?.trim()
        val subtitle = listOfNotNull(venue, seats?.let { "Seats $it" }, vendor).joinToString(" · ").ifBlank { null }
        val ticket = Extractors.ticketId(body)
        return Extracted(
            type = ReminderType.EVENT,
            title = name,
            subtitle = subtitle,
            vendor = vendor,
            amountPaise = null,
            dueAt = at,
            actionLabel = "Directions",
            actionUrl = Extractors.link(body),
            dedupeKey = "$id:${(vendor ?: "event").lowercase(Locale.ROOT)}:${ticket ?: at / 60_000L}",
        )
    }
}

/** Indian Railways tickets: PNR, train, date of journey. */
object RailParser : Parser {
    override val id = "travel_rail"
    override val version = 1
    private val train = Regex("\\b(?:train|trn)\\s*(?:no\\.?|number|#)?\\s*[:#-]?\\s*(\\d{5})\\b", RegexOption.IGNORE_CASE)
    private val coach = Regex("\\b([A-Z]{1,2}\\d{1,2})\\s*[,/-]?\\s*(\\d{1,2})\\b")

    override fun matches(body: String): Boolean =
        Extractors.railPnr(body) != null && Regex("\\b(train|trn|irctc|doj|coach|berth|boarding|railway)\\b", RegexOption.IGNORE_CASE).containsMatchIn(body) &&
            !Regex("\\b(cancelled|canceled|refund)\\b", RegexOption.IGNORE_CASE).containsMatchIn(body)

    override fun extract(body: String, family: String, receivedAt: Long): Extracted? {
        val pnr = Extractors.railPnr(body) ?: return null
        val at = Extractors.dateTime(body, receivedAt, hints = listOf("doj", "dep", "departure", "on", "dt")) ?: return null
        val trainNo = train.find(body)?.groupValues?.get(1)
        val route = Extractors.route(body)
        val seat = coach.find(body.replace(pnr, ""))?.value
        return Extracted(
            type = ReminderType.TRAVEL,
            title = route ?: (trainNo?.let { "Train $it" } ?: "Train journey"),
            subtitle = listOfNotNull(trainNo?.takeIf { route != null }?.let { "Train $it" }, seat?.let { "Coach/berth $it" }, "PNR $pnr").joinToString(" · "),
            vendor = MoreVendors.name(family, body) ?: "IRCTC",
            amountPaise = null,
            dueAt = at,
            actionLabel = "PNR status",
            actionUrl = Extractors.link(body),
            dedupeKey = "$id:$pnr",
        )
    }
}

/** Flights: PNR, flight number, departure. */
object AirParser : Parser {
    override val id = "travel_air"
    override val version = 1
    private val flight = Regex("\\b(6E|AI|UK|QP|SG|IX|G8|I5)\\s?-?\\s?(\\d{2,4})\\b")

    override fun matches(body: String): Boolean =
        Regex("\\b(flight|airline|boarding|departs|departure|terminal|web check-in|pnr)\\b", RegexOption.IGNORE_CASE).containsMatchIn(body) &&
            (flight.containsMatchIn(body) || Regex("\\b(indigo|air india|vistara|akasa|spicejet|flight)\\b", RegexOption.IGNORE_CASE).containsMatchIn(body)) &&
            Extractors.airPnr(body) != null && !Regex("\\b(train|irctc|cancelled|canceled|refund)\\b", RegexOption.IGNORE_CASE).containsMatchIn(body)

    override fun extract(body: String, family: String, receivedAt: Long): Extracted? {
        val pnr = Extractors.airPnr(body) ?: return null
        val at = Extractors.dateTime(body, receivedAt, hints = listOf("departs", "departure", "dep", "on", "scheduled")) ?: return null
        val f = flight.find(body)?.let { "${it.groupValues[1]} ${it.groupValues[2]}" }
        val route = Extractors.route(body)
        val vendor = MoreVendors.name(family, body) ?: "Flight"
        return Extracted(
            type = ReminderType.TRAVEL,
            title = route ?: (f?.let { "Flight $it" } ?: "$vendor flight"),
            subtitle = listOfNotNull(f?.takeIf { route != null }?.let { "Flight $it" }, "PNR $pnr", vendor.takeIf { it != "Flight" }).joinToString(" · "),
            vendor = vendor,
            amountPaise = null,
            dueAt = at,
            actionLabel = "Check in",
            actionUrl = Extractors.link(body),
            dedupeKey = "$id:$pnr",
        )
    }
}

/** Bus tickets. */
object BusParser : Parser {
    override val id = "travel_bus"
    override val version = 1

    override fun matches(body: String): Boolean =
        Regex("\\b(bus|boarding point|seats?)\\b", RegexOption.IGNORE_CASE).containsMatchIn(body) &&
            Regex("\\b(redbus|abhibus|ksrtc|msrtc|apsrtc|tsrtc|vrl|intrcity|zingbus|bus ticket|ticket)\\b", RegexOption.IGNORE_CASE).containsMatchIn(body) &&
            Regex("\\b(confirmed|booked|ticket (?:no|id|number)|tin)\\b", RegexOption.IGNORE_CASE).containsMatchIn(body) &&
            !Regex("\\b(train|flight|pnr\\s*:?\\s*\\d{10}|cancelled|canceled)\\b", RegexOption.IGNORE_CASE).containsMatchIn(body)

    override fun extract(body: String, family: String, receivedAt: Long): Extracted? {
        val at = Extractors.dateTime(body, receivedAt, hints = listOf("doj", "departure", "dep", "on", "boarding")) ?: return null
        val ticket = Extractors.ticketId(body)
        val route = Extractors.route(body)
        val vendor = MoreVendors.name(family, body) ?: "Bus"
        val seat = Regex("\\bseat(?:s| no\\.?| number)?\\s*[:#-]?\\s*([A-Z]?\\d{1,2}[A-Z]?(?:\\s*,\\s*[A-Z]?\\d{1,2}[A-Z]?)*)", RegexOption.IGNORE_CASE).find(body)?.groupValues?.get(1)
        val boarding = Regex("\\bboarding(?: point)?\\s*[:#-]?\\s*([A-Z][A-Za-z0-9 .-]{3,40}?)(?=,|\\.|\\s+at\\b|$)", RegexOption.IGNORE_CASE).find(body)?.groupValues?.get(1)?.trim()
        return Extracted(
            type = ReminderType.TRAVEL,
            title = route ?: "$vendor bus",
            subtitle = listOfNotNull(seat?.let { "Seat $it" }, boarding?.let { "Boards at $it" }, ticket?.let { "Ticket $it" }).joinToString(" · ").ifBlank { vendor },
            vendor = vendor,
            amountPaise = null,
            dueAt = at,
            actionLabel = null,
            actionUrl = Extractors.link(body),
            dedupeKey = "$id:${vendor.lowercase(Locale.ROOT)}:${ticket ?: at / 60_000L}",
        )
    }
}
