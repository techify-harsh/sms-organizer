package com.example.smsclone.notify

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.Person
import androidx.core.app.RemoteInput
import com.example.smsclone.R
import com.example.smsclone.data.db.Category
import com.example.smsclone.domain.Ingest
import com.example.smsclone.receivers.NotificationActionReceiver
import com.example.smsclone.ui.MainActivity
import com.example.smsclone.ui.theme.LightTokens

class Notifier(private val context: Context) {

    fun notifyIncoming(result: Ingest.Result) {
        if (!canPost()) return
        val thread = result.thread
        val sms = result.sms
        val channel = channelFor(thread.category)
        val id = idFor(thread.senderFamily)

        val open = PendingIntent.getActivity(
            context, id,
            Intent(context, MainActivity::class.java)
                .setAction(MainActivity.ACTION_OPEN_THREAD)
                .putExtra(MainActivity.EXTRA_FAMILY, thread.senderFamily)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

        val builder = NotificationCompat.Builder(context, channel)
            .setSmallIcon(R.drawable.ic_notification)
            .setColor(LightTokens.accent.value.toLong().toInt())
            .setContentIntent(open)
            .setAutoCancel(true)
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setWhen(sms.date)
            .setShowWhen(true)
            .setOnlyAlertOnce(false)

        val otp = result.message.otpCode
        if (otp != null) {
            builder.setContentTitle(context.getString(R.string.action_copy_code).replace("Copy code", "Code $otp"))
                .setContentText("From ${thread.displayName}")
                .setStyle(NotificationCompat.BigTextStyle().bigText(sms.body))
                .addAction(0, context.getString(R.string.action_copy_code), action(NotificationActionReceiver.ACTION_COPY, thread, id) { putExtra(NotificationActionReceiver.EXTRA_CODE, otp) })
                .addAction(0, context.getString(R.string.action_mark_read), action(NotificationActionReceiver.ACTION_MARK_READ, thread, id))
                .setPriority(NotificationCompat.PRIORITY_HIGH)
        } else {
            val sender = Person.Builder().setName(thread.displayName).setKey(thread.senderFamily).build()
            val me = Person.Builder().setName("Me").setKey("me").build()
            val style = NotificationCompat.MessagingStyle(me).addMessage(sms.body, sms.date, sender)
            builder.setStyle(style).setContentTitle(thread.displayName).setContentText(sms.body)
            if (thread.category == Category.PERSONAL) {
                val remoteInput = RemoteInput.Builder(NotificationActionReceiver.KEY_REPLY)
                    .setLabel(context.getString(R.string.action_reply)).build()
                val reply = NotificationCompat.Action.Builder(0, context.getString(R.string.action_reply), action(NotificationActionReceiver.ACTION_REPLY, thread, id))
                    .addRemoteInput(remoteInput)
                    .setAllowGeneratedReplies(true)
                    .setSemanticAction(NotificationCompat.Action.SEMANTIC_ACTION_REPLY)
                    .build()
                builder.addAction(reply)
            }
            builder.addAction(
                NotificationCompat.Action.Builder(0, context.getString(R.string.action_mark_read), action(NotificationActionReceiver.ACTION_MARK_READ, thread, id))
                    .setSemanticAction(NotificationCompat.Action.SEMANTIC_ACTION_MARK_AS_READ).build(),
            )
            builder.setPriority(if (thread.category == Category.PROMOTIONS) NotificationCompat.PRIORITY_LOW else NotificationCompat.PRIORITY_HIGH)
        }
        NotificationManagerCompat.from(context).notify(id, builder.build())
    }

    fun cancel(family: String) {
        NotificationManagerCompat.from(context).cancel(idFor(family))
    }

    private fun action(
        action: String,
        thread: com.example.smsclone.data.db.ThreadMeta,
        notificationId: Int,
        extras: Intent.() -> Unit = {},
    ): PendingIntent {
        val intent = Intent(context, NotificationActionReceiver::class.java)
            .setAction(action)
            .putExtra(NotificationActionReceiver.EXTRA_FAMILY, thread.senderFamily)
            .putExtra(NotificationActionReceiver.EXTRA_ADDRESS, thread.address)
            .putExtra(NotificationActionReceiver.EXTRA_NOTIFICATION_ID, notificationId)
            .apply(extras)
        val flags = if (action == NotificationActionReceiver.ACTION_REPLY) {
            PendingIntent.FLAG_MUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        } else {
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        }
        return PendingIntent.getBroadcast(context, notificationId * 7 + action.hashCode() % 7, intent, flags)
    }

    private fun canPost(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    private fun idFor(family: String): Int = family.hashCode() and 0x7fffffff

    private fun channelFor(category: String) = when (category) {
        Category.PERSONAL -> CHANNEL_PERSONAL
        Category.PROMOTIONS -> CHANNEL_PROMOTIONS
        else -> CHANNEL_TRANSACTIONS
    }

    companion object {
        const val CHANNEL_PERSONAL = "personal"
        const val CHANNEL_TRANSACTIONS = "transactions"
        const val CHANNEL_PROMOTIONS = "promotions"

        fun createChannels(context: Context) {
            val nm = context.getSystemService(NotificationManager::class.java)
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL_PERSONAL, context.getString(R.string.channel_personal), NotificationManager.IMPORTANCE_HIGH)
                    .apply { description = context.getString(R.string.channel_personal_desc); enableVibration(true) },
            )
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL_TRANSACTIONS, context.getString(R.string.channel_transactions), NotificationManager.IMPORTANCE_HIGH)
                    .apply { description = context.getString(R.string.channel_transactions_desc) },
            )
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL_PROMOTIONS, context.getString(R.string.channel_promotions), NotificationManager.IMPORTANCE_LOW)
                    .apply { description = context.getString(R.string.channel_promotions_desc) },
            )
        }
    }
}
