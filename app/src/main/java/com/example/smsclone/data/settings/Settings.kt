package com.example.smsclone.data.settings

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.prefs: DataStore<Preferences> by preferencesDataStore(name = "settings")

/** User preferences. Flags only for now; enums and strings arrive with General settings. */
class Settings(private val context: Context) {

    data class Notify(
        val personal: Boolean = true,
        val promotions: Boolean = true,
        val otp: Boolean = true,
        val reminders: Boolean = true,
    )

    val notify: Flow<Notify> = context.prefs.data.map { p ->
        Notify(
            personal = p[NOTIFY_PERSONAL] ?: true,
            promotions = p[NOTIFY_PROMOTIONS] ?: true,
            otp = p[NOTIFY_OTP] ?: true,
            reminders = p[NOTIFY_REMINDERS] ?: true,
        )
    }

    val unreadOnly: Flow<Boolean> = context.prefs.data.map { it[UNREAD_ONLY] ?: false }

    suspend fun notifyNow(): Notify = notify.first()

    suspend fun setNotifyPersonal(on: Boolean) = set(NOTIFY_PERSONAL, on)
    suspend fun setNotifyPromotions(on: Boolean) = set(NOTIFY_PROMOTIONS, on)
    suspend fun setNotifyOtp(on: Boolean) = set(NOTIFY_OTP, on)
    suspend fun setNotifyReminders(on: Boolean) = set(NOTIFY_REMINDERS, on)
    suspend fun setUnreadOnly(on: Boolean) = set(UNREAD_ONLY, on)

    private suspend fun set(key: Preferences.Key<Boolean>, value: Boolean) {
        context.prefs.edit { it[key] = value }
    }

    private companion object {
        val NOTIFY_PERSONAL = booleanPreferencesKey("notify_default")
        val NOTIFY_PROMOTIONS = booleanPreferencesKey("notify_promo")
        val NOTIFY_OTP = booleanPreferencesKey("notify_otp")
        val NOTIFY_REMINDERS = booleanPreferencesKey("notify_reminder")
        val UNREAD_ONLY = booleanPreferencesKey("unread_only")
    }
}
