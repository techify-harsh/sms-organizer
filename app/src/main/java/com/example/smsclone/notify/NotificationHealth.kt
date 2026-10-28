package com.example.smsclone.notify

import android.Manifest
import android.app.ActivityManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.app.NotificationManagerCompat
import com.example.smsclone.R
import com.example.smsclone.data.settings.Settings as AppSettings
import kotlinx.coroutines.flow.first

/**
 * Fix #1 (fixes.md): a third of the original's reviews say alerts stopped arriving. After every message that should
 * alert, read the switches that can stop or silence it and name the first one that is off. The order runs from
 * "nothing can show" to "it showed, but quietly", so the banner names the switch that matters most.
 */
object NotificationHealth {

    enum class Problem { PERMISSION, APP_BLOCKED, CHANNEL_OFF, CHANNEL_SILENT, BACKGROUND_RESTRICTED, NOT_SHOWN, DND }

    /** Raw readings, kept apart from [diagnose] so the ordering is testable on the JVM. */
    data class Signals(
        val permissionGranted: Boolean,
        val appEnabled: Boolean,
        val channelImportance: Int?, // null until the channel exists
        val channelShouldAlert: Boolean, // false for Offers, which are quiet on purpose
        val backgroundRestricted: Boolean,
        val posted: Boolean?, // null when not checked (the Settings self-check has no notification to look for)
        val dndSilences: Boolean,
    )

    fun diagnose(s: Signals): Problem? = when {
        !s.permissionGranted -> Problem.PERMISSION
        !s.appEnabled -> Problem.APP_BLOCKED
        s.channelImportance == NotificationManager.IMPORTANCE_NONE -> Problem.CHANNEL_OFF
        s.channelShouldAlert && s.channelImportance != null && s.channelImportance < NotificationManager.IMPORTANCE_DEFAULT -> Problem.CHANNEL_SILENT
        s.backgroundRestricted -> Problem.BACKGROUND_RESTRICTED
        s.posted == false -> Problem.NOT_SHOWN
        s.channelShouldAlert && s.dndSilences -> Problem.DND
        else -> null
    }

    fun read(context: Context, channel: String, notificationId: Int? = null): Signals {
        val nm = NotificationManagerCompat.from(context)
        val sys = context.getSystemService(NotificationManager::class.java)
        val ch = nm.getNotificationChannel(channel)
        return Signals(
            permissionGranted = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED,
            appEnabled = nm.areNotificationsEnabled(),
            channelImportance = ch?.importance,
            channelShouldAlert = channel != Notifier.CHANNEL_PROMOTIONS,
            backgroundRestricted = Build.VERSION.SDK_INT >= Build.VERSION_CODES.P &&
                context.getSystemService(ActivityManager::class.java).isBackgroundRestricted,
            posted = notificationId?.let { id -> sys.activeNotifications.any { it.id == id } },
            dndSilences = dndSilences(sys, ch),
        )
    }

    /** Priority-only DND lets messages through when the user allowed message senders at all; give it the benefit of the doubt. */
    private fun dndSilences(sys: NotificationManager, ch: NotificationChannel?): Boolean = when (sys.currentInterruptionFilter) {
        NotificationManager.INTERRUPTION_FILTER_ALL, NotificationManager.INTERRUPTION_FILTER_UNKNOWN -> false
        NotificationManager.INTERRUPTION_FILTER_PRIORITY -> ch?.canBypassDnd() != true && runCatching {
            sys.notificationPolicy.priorityCategories and NotificationManager.Policy.PRIORITY_CATEGORY_MESSAGES == 0
        }.getOrDefault(true)
        else -> true
    }

    fun channelName(context: Context, channel: String): String = context.getString(
        when (channel) {
            Notifier.CHANNEL_PERSONAL -> R.string.channel_personal
            Notifier.CHANNEL_PROMOTIONS -> R.string.channel_promotions
            Notifier.CHANNEL_REMINDERS -> R.string.channel_reminders
            else -> R.string.channel_transactions
        },
    )

    /** One sentence naming the switch. */
    fun reason(context: Context, problem: Problem, channel: String): String = when (problem) {
        Problem.PERMISSION -> context.getString(R.string.health_permission)
        Problem.APP_BLOCKED -> context.getString(R.string.health_app_blocked)
        Problem.CHANNEL_OFF -> context.getString(R.string.health_channel_off, channelName(context, channel))
        Problem.CHANNEL_SILENT -> context.getString(R.string.health_channel_silent, channelName(context, channel))
        Problem.BACKGROUND_RESTRICTED -> context.getString(R.string.health_background)
        Problem.NOT_SHOWN -> context.getString(R.string.health_not_shown)
        Problem.DND -> context.getString(R.string.health_dnd)
    }

    /** The system screen that holds the switch; null for [Problem.NOT_SHOWN], which goes to the in-app phone guide. */
    fun fixIntent(context: Context, problem: Problem, channel: String): Intent? {
        val pkg = context.packageName
        return when (problem) {
            Problem.PERMISSION, Problem.APP_BLOCKED ->
                Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, pkg)
            Problem.CHANNEL_OFF, Problem.CHANNEL_SILENT ->
                Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, pkg).putExtra(Settings.EXTRA_CHANNEL_ID, channel)
            Problem.BACKGROUND_RESTRICTED -> appDetails(pkg)
            Problem.DND -> Intent(Settings.ACTION_ZEN_MODE_PRIORITY_SETTINGS)
            Problem.NOT_SHOWN -> null
        }
    }

    /** Some phones drop a settings screen; fall back to the app's own page, which every phone has. */
    fun open(context: Context, intent: Intent) {
        try {
            context.startActivity(intent)
        } catch (e: ActivityNotFoundException) {
            context.startActivity(appDetails(context.packageName))
        }
    }

    fun appDetails(pkg: String): Intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", pkg, null))

    fun parse(name: String): Problem? = Problem.entries.firstOrNull { it.name == name }

    /** Back in the app: drop the banner once the named switch is on again. "Not shown" waits for the next clean arrival or the user. */
    suspend fun recheck(context: Context, settings: AppSettings) {
        val missed = settings.missedAlert.first() ?: return
        val problem = parse(missed.problem) ?: return settings.clearMissedAlert()
        if (problem == Problem.NOT_SHOWN) return
        if (diagnose(read(context, missed.channel)) == null) settings.clearMissedAlert()
    }

    /** Phone makers whose battery or notification extras the guide covers. */
    enum class Maker { SAMSUNG, XIAOMI, ONEPLUS_OPPO, VIVO, OTHER }

    fun maker(manufacturer: String = Build.MANUFACTURER): Maker = when (manufacturer.lowercase()) {
        "samsung" -> Maker.SAMSUNG
        "xiaomi", "redmi", "poco" -> Maker.XIAOMI
        "oneplus", "oppo", "realme" -> Maker.ONEPLUS_OPPO
        "vivo", "iqoo" -> Maker.VIVO
        else -> Maker.OTHER
    }
}
