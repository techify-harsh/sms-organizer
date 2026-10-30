package net.smsdesk.domain.reminders

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import net.smsdesk.data.db.Reminder
import net.smsdesk.data.db.ReminderType
import net.smsdesk.receivers.AlarmReceiver
import java.util.Calendar

/**
 * Exact alarms for reminder notifications: bills at 09:00 the day before and on the due day;
 * appointments, events and travel three hours before; custom reminders at their time.
 * Falls back to inexact alarms when exact ones are not allowed.
 */
class ReminderScheduler(private val context: Context) {

    private val alarms get() = context.getSystemService(AlarmManager::class.java)

    fun schedule(r: Reminder) {
        val now = System.currentTimeMillis()
        val times = firingTimes(r).filter { it > now }
        cancel(r.id)
        times.forEachIndexed { slot, at -> set(pending(r.id, slot), at, "reminder ${r.id} slot $slot") }
        againAt(r)?.takeIf { it > now }?.let { set(pendingAgain(r.id), it, "reminder ${r.id} again") }
    }

    fun cancel(id: Long) {
        for (slot in 0..1) alarms.cancel(pending(id, slot))
        alarms.cancel(pendingAgain(id))
    }

    /** A card's Remind again time (swipe left, 0.4.4); a typed-in reminder's own time is its [Reminder.scheduledAt]. */
    fun againAt(r: Reminder): Long? = if (r.type == ReminderType.CUSTOM) null else r.scheduledAt

    /** Scheduled SMS share the alarm plumbing; their request codes live in a separate range. */
    fun scheduleSms(id: Long, at: Long) {
        val pi = pendingSms(id)
        try {
            if (canScheduleExact()) alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi) else alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
        } catch (e: SecurityException) {
            alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
        }
        Log.i(TAG, "scheduled sms $id at ${java.util.Date(at)}")
    }

    fun cancelSms(id: Long) = alarms.cancel(pendingSms(id))

    private fun pendingSms(id: Long): PendingIntent = PendingIntent.getBroadcast(
        context,
        (0x10000000L + id % 0x0fffffff).toInt(),
        Intent(context, AlarmReceiver::class.java).setAction(AlarmReceiver.ACTION_SEND_SCHEDULED).putExtra(AlarmReceiver.EXTRA_SCHEDULED_ID, id),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    fun canScheduleExact(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarms.canScheduleExactAlarms()

    fun firingTimes(r: Reminder): List<Long> = when (r.type) {
        ReminderType.BILL -> {
            val due = r.dueAt ?: return emptyList()
            listOf(at(due - 86_400_000L, 9), at(due, 9))
        }
        ReminderType.CUSTOM -> listOfNotNull(r.scheduledAt)
        ReminderType.ORDER -> listOfNotNull(r.dueAt?.let { at(it, 9) })
        else -> listOfNotNull(r.dueAt?.let { it - 3 * 3_600_000L })
    }

    private fun at(dayMs: Long, hour: Int): Long = Calendar.getInstance().apply {
        timeInMillis = dayMs
        set(Calendar.HOUR_OF_DAY, hour); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
    }.timeInMillis

    private fun set(pi: PendingIntent, at: Long, what: String) {
        Log.i(TAG, "$what at ${java.util.Date(at)} exact=${canScheduleExact()}")
        try {
            if (canScheduleExact()) {
                alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
            } else {
                alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
            }
        } catch (e: SecurityException) {
            Log.w(TAG, "exact alarm refused, falling back to inexact", e)
            alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
        }
    }

    private companion object { const val TAG = "ReminderScheduler" }

    private fun pending(id: Long, slot: Int): PendingIntent = PendingIntent.getBroadcast(
        context,
        (id * 2 + slot).toInt(),
        Intent(context, AlarmReceiver::class.java).setAction(AlarmReceiver.ACTION_REMINDER).putExtra(AlarmReceiver.EXTRA_REMINDER_ID, id),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    /** Its own range of request codes, clear of id * 2 + slot and of the scheduled SMS. */
    private fun pendingAgain(id: Long): PendingIntent = PendingIntent.getBroadcast(
        context,
        (0x20000000L + id % 0x0fffffff).toInt(),
        Intent(context, AlarmReceiver::class.java).setAction(AlarmReceiver.ACTION_REMINDER).putExtra(AlarmReceiver.EXTRA_REMINDER_ID, id),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )
}
