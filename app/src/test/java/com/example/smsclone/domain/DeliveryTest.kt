package com.example.smsclone.domain

import com.example.smsclone.data.db.DeliveryStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Delivery report thresholds: GSM TP-Status 0x00–0x1F delivered, 0x20–0x3F still trying, 0x40+ failed. */
class DeliveryTest {
    private val ok = -1 // Activity.RESULT_OK
    private val cancelled = 0

    @Test fun okWithoutAPduIsDelivered() = assertEquals(DeliveryStatus.DELIVERED, Delivery.state(ok, null))
    @Test fun completedStatusesAreDelivered() = listOf(0x00, 0x01, 0x02, 0x1F).forEach { assertEquals(DeliveryStatus.DELIVERED, Delivery.state(ok, it)) }
    @Test fun temporaryStatusesChangeNothing() = listOf(0x20, 0x30, 0x3F).forEach { assertNull(Delivery.state(ok, it)) }
    @Test fun permanentErrorsAreFailed() = listOf(0x40, 0x41, 0x60, 0x7F).forEach { assertEquals(DeliveryStatus.FAILED, Delivery.state(ok, it)) }
    @Test fun aNonOkResultIsFailed() = assertEquals(DeliveryStatus.FAILED, Delivery.state(cancelled, 0))
    @Test fun providerStatusRoundTrips() {
        assertEquals(DeliveryStatus.DELIVERED, Delivery.fromProviderStatus(Delivery.providerStatus(DeliveryStatus.DELIVERED)))
        assertEquals(DeliveryStatus.FAILED, Delivery.fromProviderStatus(Delivery.providerStatus(DeliveryStatus.FAILED)))
        assertNull(Delivery.fromProviderStatus(-1))
    }
}
