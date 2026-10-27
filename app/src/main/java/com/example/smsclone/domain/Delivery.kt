package com.example.smsclone.domain

import android.provider.Telephony.Sms
import com.example.smsclone.data.db.DeliveryStatus

/** Turns a delivery report into a [DeliveryStatus]. Pure, so the JVM tests can pin the thresholds. */
object Delivery {
    private const val RESULT_OK = -1 // Activity.RESULT_OK

    /**
     * [status] is the TP-Status of the report PDU, when there is one. 0x00–0x1F means the handset took it,
     * 0x20–0x3F the network is still trying (no change), 0x40 and up it gave up. No PDU with RESULT_OK counts as delivered.
     */
    fun state(resultCode: Int, status: Int?): String? = when {
        resultCode != RESULT_OK -> DeliveryStatus.FAILED
        status == null -> DeliveryStatus.DELIVERED
        status < 0x20 -> DeliveryStatus.DELIVERED
        status >= 0x40 -> DeliveryStatus.FAILED
        else -> null
    }

    /** The provider's status column, for rows Room learns about after the report (a re-sync). */
    fun fromProviderStatus(status: Int): String? = when (status) {
        Sms.STATUS_COMPLETE -> DeliveryStatus.DELIVERED
        Sms.STATUS_FAILED -> DeliveryStatus.FAILED
        else -> null
    }

    fun providerStatus(state: String): Int = if (state == DeliveryStatus.DELIVERED) Sms.STATUS_COMPLETE else Sms.STATUS_FAILED
}
