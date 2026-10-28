package com.example.smsclone.domain

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.telephony.SubscriptionManager
import android.telephony.TelephonyManager

/**
 * Fix #6 (fixes.md): the SIMs in the phone, for the SIM label on messages, the send picker and the inbox filter.
 * Everything hides on a one-SIM phone. Listing SIMs needs READ_PHONE_STATE, which Android words as "phone calls", so
 * it is asked for only on phones with two SIM slots ([dualSlots] needs no permission).
 */
object Sims {
    data class Sim(val subId: Int, val slot: Int, val carrier: String)

    /** Test hook: the emulator has one SIM, so e2e specs fake a second. */
    @Volatile var fake: List<Sim>? = null

    fun dualSlots(context: Context): Boolean {
        if (fake != null) return true
        val tm = context.getSystemService(TelephonyManager::class.java) ?: return false
        @Suppress("DEPRECATION")
        return (if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) tm.activeModemCount else tm.phoneCount) >= 2
    }

    fun active(context: Context): List<Sim> {
        fake?.let { return it }
        if (context.checkSelfPermission(Manifest.permission.READ_PHONE_STATE) != PackageManager.PERMISSION_GRANTED) return emptyList()
        val sm = context.getSystemService(SubscriptionManager::class.java) ?: return emptyList()
        return runCatching {
            sm.activeSubscriptionInfoList.orEmpty()
                .map { Sim(it.subscriptionId, it.simSlotIndex, it.carrierName?.toString().orEmpty()) }
                .sortedBy { it.slot }
        }.getOrDefault(emptyList())
    }

    /** "SIM n" number for a message, or null when there is only one SIM or the message's SIM is unknown. */
    fun numberFor(sims: List<Sim>, subId: Int): Int? = if (sims.size < 2) null else sims.firstOrNull { it.subId == subId }?.let { it.slot + 1 }

    /** Replies go out on the SIM the chat last came in on; else the phone's default SMS SIM; null on a one-SIM phone. */
    fun pick(sims: List<Sim>, lastIncomingSubId: Int, systemDefault: Int): Int? = when {
        sims.size < 2 -> null
        sims.any { it.subId == lastIncomingSubId } -> lastIncomingSubId
        sims.any { it.subId == systemDefault } -> systemDefault
        else -> sims.first().subId
    }

    fun next(sims: List<Sim>, current: Int?): Int? {
        if (sims.size < 2) return null
        val i = sims.indexOfFirst { it.subId == current }
        return sims[(i + 1) % sims.size].subId
    }

    fun systemDefault(): Int = SubscriptionManager.getDefaultSmsSubscriptionId()
}
