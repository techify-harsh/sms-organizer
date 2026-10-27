package com.example.smsclone.notify

import android.content.Context
import android.os.PowerManager
import com.example.smsclone.data.db.Category

/**
 * S10 "Wake the screen". A short screen wake lock, not a full-screen intent: Android 14 keeps
 * USE_FULL_SCREEN_INTENT for calling and alarm apps, and Play's policy says the same, so an SMS app that
 * asked for it would lose it. The lock lights the screen over the lock screen for a few seconds and lets go.
 */
object ScreenWake {
    const val HOLD_MS = 5_000L

    /** Only what a person would want to see at once: people and codes, never offers or updates, never when muted. */
    fun shouldWake(enabled: Boolean, category: String, isOtp: Boolean, muted: Boolean, screenOn: Boolean): Boolean =
        enabled && !muted && !screenOn && (isOtp || category == Category.PERSONAL)

    @Suppress("DEPRECATION") // SCREEN_BRIGHT_WAKE_LOCK + ACQUIRE_CAUSES_WAKEUP is still the only way to light the screen from a receiver.
    fun wake(context: Context) {
        val pm = context.getSystemService(PowerManager::class.java) ?: return
        pm.newWakeLock(
            PowerManager.SCREEN_BRIGHT_WAKE_LOCK or PowerManager.ACQUIRE_CAUSES_WAKEUP or PowerManager.ON_AFTER_RELEASE,
            "smsclone:new-message",
        ).acquire(HOLD_MS)
    }

    fun screenOn(context: Context): Boolean = context.getSystemService(PowerManager::class.java)?.isInteractive ?: true
}
