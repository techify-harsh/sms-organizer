package net.smsdesk.notify

import net.smsdesk.Graph
import androidx.core.graphics.drawable.IconCompat
import android.graphics.Bitmap
import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Typeface
import android.net.Uri
import android.os.Build
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.text.style.StyleSpan
import android.view.View
import android.widget.RemoteViews
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.Person
import androidx.core.app.RemoteInput
import net.smsdesk.R
import net.smsdesk.data.db.Category
import net.smsdesk.data.db.FinanceEvent
import net.smsdesk.data.db.FinanceKind
import net.smsdesk.data.db.Reminder
import net.smsdesk.data.db.ReminderType
import net.smsdesk.data.db.ThreadMeta
import net.smsdesk.domain.Ingest
import net.smsdesk.domain.parse.Extractors
import net.smsdesk.receivers.NotificationActionReceiver
import net.smsdesk.ui.HomeActivity
import net.smsdesk.ui.TimeText
import net.smsdesk.ui.components.TrustText
import net.smsdesk.ui.theme.LightTokens

class Notifier(private val context: Context) {

    /** Posts the alert for a new message and returns its notification id, or null when the app may not post. */
    fun notifyIncoming(result: Ingest.Result): Int? {
        if (!canPost()) return null
        val thread = result.thread
        val sms = result.sms
        val otp = result.message.otpCode
        // An OTP keeps its own slot, as in the original: the bank's debit SMS that follows seconds later must not replace it.
        val id = if (otp != null) otpIdFor(thread.senderFamily) else idFor(thread.senderFamily)
        val trust = result.trust
        // A red sender never gets a bank's summary: no amount, no bill card, no Pay.
        val card = result.reminder?.takeIf { it.status == net.smsdesk.data.db.ReminderStatus.ACTIVE && !trust.red }
        val bill = card?.takeIf { it.type == ReminderType.BILL }
        val other = card?.takeIf { it.type != ReminderType.BILL }
        val warning = TrustText.long(context.resources, trust, sms.address)
        // Photo or initial for a contact, the logo for an OTP or a stranger, a warning for a flagged sender.
        val image = SenderImage.choose(thread.senderFamily, thread.displayName, trust.level, otp != null, Graph.contacts)
        val picture = SenderImage.bitmap(context, image, context.resources.getDimensionPixelSize(R.dimen.notif_avatar) * 2)
        val pictureLabel = imageLabel(image, thread.displayName)

        val builder = base(channelFor(thread.category), openThread(thread.senderFamily, id, sms.id))
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setWhen(sms.date)
            .setShowWhen(true)
        // Grey and amber ride in the header line; red gets its own lines below.
        if (!trust.red) TrustText.tag(context.resources, trust)?.let { builder.setSubText(it) }

        when {
            otp != null -> {
                // One row like the original: the code, "OTP from JM-HDFCBK-S" (the full sender id) under it, Copy and Delete inside the view.
                // No expanded form and no system actions, which would only repeat the two buttons.
                val from = context.getString(R.string.notif_otp_from, sms.address)
                val tag = TrustText.tag(context.resources, trust)?.takeIf { trust.red }
                val row = RemoteViews(context.packageName, R.layout.notification_otp).apply {
                    setTextViewText(R.id.otp_code, otp)
                    setContentDescription(R.id.otp_code, context.getString(R.string.notif_otp_a11y, otp.toCharArray().joinToString(" ")))
                    setTextViewText(R.id.otp_from, if (tag != null) red("$tag · ").append(from) else from)
                    setImageViewBitmap(R.id.otp_avatar, picture)
                    setContentDescription(R.id.otp_avatar, pictureLabel)
                    setOnClickPendingIntent(R.id.otp_copy, broadcast(NotificationActionReceiver.ACTION_COPY, thread, id, 1) { putExtra(NotificationActionReceiver.EXTRA_CODE, otp) })
                    setOnClickPendingIntent(R.id.otp_delete, broadcast(NotificationActionReceiver.ACTION_DELETE, thread, id, 2) { putExtra(NotificationActionReceiver.EXTRA_SMS_ID, sms.id) })
                }
                builder.setStyle(NotificationCompat.DecoratedCustomViewStyle())
                    .setCustomContentView(row)
                    .setContentTitle(context.getString(R.string.notif_otp_title, otp))
                    .setContentText(if (trust.red && warning != null) "$from. $warning" else from)
                    .setPriority(NotificationCompat.PRIORITY_HIGH)
                    .setChannelId(CHANNEL_TRANSACTIONS)
            }
            trust.red && warning != null -> {
                // One look tells: the exact ID, then why it is not what it seems, then the SMS.
                builder.setStyle(NotificationCompat.BigTextStyle().bigText(red(warning).append("\n").append(sms.body)))
                    .setContentTitle(sms.address.trim())
                    .setContentText(red(warning))
                    .setLargeIcon(picture)
                    .setPriority(NotificationCompat.PRIORITY_HIGH)
                addMessageActions(builder, thread, sms, id)
            }
            bill != null -> {
                billContent(builder, bill, sms.address, sms.body, thread, id)
            }
            other != null -> {
                reminderContent(builder, other, sms.body, thread, id, sms.address)
            }
            else -> {
                val sender = Person.Builder().setName(thread.displayName).setKey(thread.senderFamily).setIcon(IconCompat.createWithBitmap(picture)).build()
                val me = Person.Builder().setName(context.getString(R.string.me)).setKey("me").build()
                val money = result.finance?.takeIf { it.kind == FinanceKind.TXN && it.amountPaise != null && it.direction != null }
                if (money != null) {
                    moneyContent(builder, money, sms.address, result.financeAccount, sms.body)
                } else if (thread.category == Category.PERSONAL) {
                    personContent(builder, thread, sms.address, sms.body, id, picture, pictureLabel)
                } else {
                    val style = NotificationCompat.MessagingStyle(me).addMessage(sms.body, sms.date, sender)
                    builder.setStyle(style).setContentTitle(thread.displayName).setContentText(sms.body).setLargeIcon(picture)
                }
                if (thread.category == Category.PERSONAL) {
                    val remoteInput = RemoteInput.Builder(NotificationActionReceiver.KEY_REPLY)
                        .setLabel(context.getString(R.string.action_reply)).build()
                    val reply = NotificationCompat.Action.Builder(0, context.getString(R.string.action_reply), broadcast(NotificationActionReceiver.ACTION_REPLY, thread, id, 3))
                        .addRemoteInput(remoteInput)
                        .setAllowGeneratedReplies(true)
                        .setSemanticAction(NotificationCompat.Action.SEMANTIC_ACTION_REPLY)
                        .build()
                    builder.addAction(reply)
                }
                addMessageActions(builder, thread, sms, id)
                builder.setPriority(if (thread.category == Category.PROMOTIONS) NotificationCompat.PRIORITY_LOW else NotificationCompat.PRIORITY_HIGH)
            }
        }
        post(id, builder.build())
        return id
    }

    private fun addMessageActions(builder: NotificationCompat.Builder, thread: ThreadMeta, sms: net.smsdesk.data.sms.ProviderSms, id: Int) {
        builder.addAction(
            NotificationCompat.Action.Builder(0, context.getString(R.string.action_delete), broadcast(NotificationActionReceiver.ACTION_DELETE, thread, id, 2) { putExtra(NotificationActionReceiver.EXTRA_SMS_ID, sms.id) })
                .setSemanticAction(NotificationCompat.Action.SEMANTIC_ACTION_DELETE).build(),
        )
        builder.addAction(
            NotificationCompat.Action.Builder(0, context.getString(R.string.action_mark_read), broadcast(NotificationActionReceiver.ACTION_MARK_READ, thread, id, 4))
                .setSemanticAction(NotificationCompat.Action.SEMANTIC_ACTION_MARK_AS_READ).build(),
        )
    }

    /** Red, bold text for a fraud warning, in a notification that otherwise follows the shade's colours. */
    private fun red(text: String) = SpannableStringBuilder(text).apply {
        setSpan(ForegroundColorSpan(MONEY_OUT), 0, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        setSpan(StyleSpan(Typeface.BOLD), 0, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
    }

    /** The channel [notifyIncoming] posts on, for the health check. */
    fun incomingChannel(result: Ingest.Result): String {
        val card = result.reminder?.takeIf { it.status == net.smsdesk.data.db.ReminderStatus.ACTIVE }
        return when {
            result.message.otpCode != null -> CHANNEL_TRANSACTIONS
            card != null -> CHANNEL_REMINDERS
            else -> channelFor(result.thread.category)
        }
    }

    /** A reminder's alarm fired (bill due tomorrow / today). */
    fun notifyReminder(r: Reminder, sourceBody: String?) {
        if (!canPost()) return
        val id = reminderIdFor(r.id)
        val family = r.sourceFamily
        val builder = base(CHANNEL_REMINDERS, if (family != null) openThread(family, id) else openReminders(id))
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
        val thread = ThreadMeta(0, family ?: "", r.vendor ?: r.title, family ?: "", Category.TRANSACTIONS, "default", lastMessageAt = 0, snippet = "", createdAt = 0, updatedAt = 0)
        if (r.type == ReminderType.BILL) billContent(builder, r, null, sourceBody ?: "", thread, id) else reminderContent(builder, r, sourceBody ?: "", thread, id)
        post(id, builder.build())
    }

    /** Orders (S30c "Arriving"), appointments, events, travel and custom reminders. */
    /** On arrival ([address] set) the title is the sender ID and the card's summary goes under it; an alarm has only the card. */
    private fun reminderContent(builder: NotificationCompat.Builder, r: Reminder, body: String, thread: ThreadMeta, id: Int, address: String? = null) {
        val whenLine = r.dueAt?.let { if (r.type == ReminderType.ORDER) context.getString(R.string.reminder_arriving, TimeText.dateLabel(context, it)) else TimeText.dateTime(it) }
        val title = if (r.type == ReminderType.CUSTOM) context.getString(R.string.notif_custom_title, r.title) else r.title
        val line2 = listOfNotNull(whenLine, r.subtitle).joinToString(" · ")
        val summary = if (address != null) listOf(title, line2).filter { it.isNotBlank() }.joinToString(" · ") else line2
        builder.setContentTitle(address?.trim() ?: title)
            .setContentText(summary)
            .setStyle(NotificationCompat.BigTextStyle().bigText(if (body.isBlank()) summary else "$summary\n$body"))
            .setChannelId(CHANNEL_REMINDERS)
        val url = r.actionUrl
        if (url != null) {
            val label = r.actionLabel ?: context.getString(R.string.action_open)
            val view = PendingIntent.getActivity(context, id * 11 + 7, Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            builder.addAction(0, label, view)
        }
        val done = Intent(context, NotificationActionReceiver::class.java)
            .setAction(NotificationActionReceiver.ACTION_REMINDER_DONE)
            .putExtra(NotificationActionReceiver.EXTRA_REMINDER_ID, r.id)
            .putExtra(NotificationActionReceiver.EXTRA_NOTIFICATION_ID, id)
        builder.addAction(0, context.getString(R.string.action_done), PendingIntent.getBroadcast(context, id * 11 + 8, done, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
    }

    /**
     * A money SMS: the full sender ID on top (Harsh, 0.3), then "- ₹30,300.90 TATAPAYMENTS" with the amount bold, red for
     * money out and green for money in, and the account "HDFC XX8045"; expanded, the full SMS under it. Custom views, because Android 16+
     * drops colour and bold from a standard title; the plain title and text still go on the builder for the lock screen,
     * the group summary and accessibility.
     */
    /**
     * A message from a person: one row with Call (only when there is a number) and Text inside the view, as Harsh asked:
     * Samsung shows system actions only once a notification is expanded. The expanded copy has the whole message,
     * with Reply, Delete and Mark read under it. Costs MessagingStyle's avatar and the shade's Conversations section.
     */
    private fun personContent(builder: NotificationCompat.Builder, thread: ThreadMeta, address: String, body: String, id: Int, picture: Bitmap, pictureLabel: String) {
        val number = callNumber(address, body)
        fun row(lines: Int) = RemoteViews(context.packageName, R.layout.notification_sms).apply {
            setTextViewText(R.id.sms_from, thread.displayName)
            setTextViewText(R.id.sms_body, body)
            setInt(R.id.sms_body, "setMaxLines", lines)
            setImageViewBitmap(R.id.sms_avatar, picture)
            setContentDescription(R.id.sms_avatar, pictureLabel)
            if (number != null) {
                setViewVisibility(R.id.sms_call, View.VISIBLE)
                setContentDescription(R.id.sms_call, context.getString(R.string.action_call_number, number))
                setOnClickPendingIntent(R.id.sms_call, dial(number, id))
            }
            setOnClickPendingIntent(R.id.sms_text, openThread(thread.senderFamily, id, typeNow = true))
        }
        builder.setStyle(NotificationCompat.DecoratedCustomViewStyle())
            .setCustomContentView(row(1))
            .setCustomBigContentView(row(12))
            .setContentTitle(thread.displayName)
            .setContentText(body)
    }

    private fun imageLabel(image: SenderImage.Choice, name: String): String = when (image.kind) {
        SenderImage.Kind.PHOTO, SenderImage.Kind.INITIAL -> context.getString(R.string.sender_image_photo, name)
        SenderImage.Kind.LOGO -> context.getString(R.string.sender_image_logo)
        else -> context.getString(R.string.sender_image_warning)
    }

    private fun dial(number: String, id: Int): PendingIntent = PendingIntent.getActivity(
        context, id * 11 + 10,
        Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", number, null)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private fun moneyContent(builder: NotificationCompat.Builder, e: FinanceEvent, address: String, account: String?, body: String) {
        val debit = e.direction == "debit"
        val amount = (if (debit) "- " else "+ ") + Extractors.rupees(e.amountPaise ?: 0)
        val merchant = e.merchant?.takeIf { it.isNotBlank() }
        val title = SpannableStringBuilder(amount).apply {
            setSpan(ForegroundColorSpan(if (debit) MONEY_OUT else MONEY_IN), 0, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            setSpan(StyleSpan(Typeface.BOLD), 0, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            merchant?.let { append(" ").append(it) }
        }
        val plainTitle = listOfNotNull(amount, merchant).joinToString(" ")
        val sender = address.trim()
        val from = account?.let { context.getString(R.string.notif_money_from, it) }
        val collapsed = RemoteViews(context.packageName, R.layout.notification_money).apply {
            setTextViewText(R.id.money_sender, sender)
            setTextViewText(R.id.money_title, if (account != null) SpannableStringBuilder(title).append(" · ").append(account) else title)
        }
        val expanded = RemoteViews(context.packageName, R.layout.notification_money_big).apply {
            setTextViewText(R.id.money_sender, sender)
            setTextViewText(R.id.money_title, title)
            if (from != null) setTextViewText(R.id.money_from, from) else setViewVisibility(R.id.money_from, View.GONE)
            setTextViewText(R.id.money_body, body)
        }
        builder.setStyle(NotificationCompat.DecoratedCustomViewStyle())
            .setCustomContentView(collapsed)
            .setCustomBigContentView(expanded)
            .setContentTitle(sender)
            .setContentText(listOfNotNull(plainTitle, account).joinToString(" · "))
    }

    /**
     * Harsh (0.2.2): on arrival the title is the sender exactly as received, like the original, and our summary is the
     * text, the full SMS under it. The due-date reminder later has no sender ([address] null): the summary is its title.
     */
    private fun billContent(builder: NotificationCompat.Builder, bill: Reminder, address: String?, body: String, thread: ThreadMeta, id: Int) {
        val due = bill.dueAt?.let { context.getString(R.string.reminder_due_on, TimeText.dateLabel(context, it)) }
        val summary = billSummary(bill.amountPaise?.let { Extractors.rupees(it) }, bill.title, due, bill.subtitle)
        if (address != null) builder.setContentTitle(address).setContentText(summary.joinToString(" · "))
        else builder.setContentTitle(summary.first()).setContentText(summary.drop(1).joinToString(" · "))
        builder
            .setStyle(NotificationCompat.BigTextStyle().bigText((summary + body).filter { it.isNotBlank() }.joinToString("\n")))
            .setChannelId(CHANNEL_REMINDERS)
            .addAction(0, context.getString(R.string.action_forward), forward(body, id))
            .addAction(0, context.getString(R.string.action_pay), pay(bill, thread, id))
    }

    /** Fix #3: one sentence on why a scheduled backup failed and what to do. */
    fun backupFailureReason(e: Throwable): String = when (e) {
        is net.smsdesk.domain.backup.Backup.FolderUnavailable, is SecurityException -> context.getString(R.string.backup_error_folder)
        else -> context.getString(R.string.backup_error_write, e.message ?: e.javaClass.simpleName)
    }

    fun notifyBackupFailed(reason: String) {
        if (!canPost()) return
        val open = PendingIntent.getActivity(
            context, BACKUP_ID,
            Intent(context, HomeActivity::class.java).setAction(HomeActivity.ACTION_OPEN_BACKUP).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val n = base(CHANNEL_APP, open)
            .setContentTitle(context.getString(R.string.backup_failed_title))
            .setContentText(reason)
            .setStyle(NotificationCompat.BigTextStyle().bigText(reason))
            .setCategory(NotificationCompat.CATEGORY_ERROR)
            .build()
        post(BACKUP_ID, n)
    }

    fun cancel(family: String) {
        val nm = NotificationManagerCompat.from(context)
        nm.cancel(idFor(family))
        nm.cancel(otpIdFor(family))
    }

    fun cancelReminder(reminderId: Long) {
        NotificationManagerCompat.from(context).cancel(reminderIdFor(reminderId))
    }

    private fun base(channel: String, contentIntent: PendingIntent): NotificationCompat.Builder =
        NotificationCompat.Builder(context, channel)
            .setSmallIcon(R.drawable.ic_notification)
            .setColor(LightTokens.accent.value.toLong().toInt())
            .setContentIntent(contentIntent)
            .setAutoCancel(true)
            .setOnlyAlertOnce(false)

    /** Fix #2: carries the message id, so a tap lands on that message rather than wherever the chat was. [typeNow]: the keyboard comes up. */
    private fun openThread(family: String, id: Int, smsId: Long = -1, typeNow: Boolean = false): PendingIntent = PendingIntent.getActivity(
        context, if (typeNow) id * 11 + 9 else id,
        Intent(context, HomeActivity::class.java)
            .setAction(HomeActivity.ACTION_OPEN_THREAD)
            .putExtra(HomeActivity.EXTRA_FAMILY, family)
            .putExtra(HomeActivity.EXTRA_SMS_ID, smsId)
            .putExtra(HomeActivity.EXTRA_TYPE, typeNow)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private fun openReminders(id: Int): PendingIntent = PendingIntent.getActivity(
        context, id,
        Intent(context, HomeActivity::class.java).setAction(HomeActivity.ACTION_OPEN_REMINDERS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    /** FWD: share the SMS text with any app. Launched straight from the shade, so it is an activity intent. */
    private fun forward(body: String, id: Int): PendingIntent {
        val share = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, body)
        val chooser = Intent.createChooser(share, context.getString(R.string.action_forward)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return PendingIntent.getActivity(context, id * 11 + 5, chooser, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    }

    /** PAY: the link in the SMS when there is one, else the conversation that holds the bill. */
    private fun pay(bill: Reminder, thread: ThreadMeta, id: Int): PendingIntent {
        val url = bill.actionUrl
        val intent = if (url != null) {
            Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        } else {
            Intent(context, HomeActivity::class.java).setAction(HomeActivity.ACTION_OPEN_THREAD)
                .putExtra(HomeActivity.EXTRA_FAMILY, thread.senderFamily).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        }
        return PendingIntent.getActivity(context, id * 11 + 6, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    }

    private fun broadcast(action: String, thread: ThreadMeta, notificationId: Int, slot: Int, extras: Intent.() -> Unit = {}): PendingIntent {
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
        return PendingIntent.getBroadcast(context, notificationId * 11 + slot, intent, flags)
    }

    /** Every post goes through here: notifications can be turned off between [canPost] and the post itself. */
    private fun post(id: Int, n: android.app.Notification) {
        try {
            NotificationManagerCompat.from(context).notify(id, n)
        } catch (e: SecurityException) {
            // Nothing to post to; the notification health check (fix #1) tells the user which switch is off.
        }
    }

    private fun canPost(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    private fun idFor(family: String): Int = family.hashCode() and 0x7fffffff
    private fun otpIdFor(family: String): Int = "otp:$family".hashCode() and 0x7fffffff
    private fun reminderIdFor(id: Long): Int = (0x40000000 + (id % 0x3fffffff)).toInt()

    private fun channelFor(category: String) = when (category) {
        Category.PERSONAL -> CHANNEL_PERSONAL
        Category.PROMOTIONS -> CHANNEL_PROMOTIONS
        else -> CHANNEL_TRANSACTIONS
    }

    companion object {
        /**
         * A bill notification's summary, two lines: "₹2,33,937.67 · ICICI Bank credit card" and "Due 5 Nov · Card ending 5000".
         * Harsh listed those four fields only, so the minimum due stays in the SMS below it (and in Reminders), not here.
         */
        fun billSummary(amount: String?, title: String, due: String?, subtitle: String?): List<String> {
            val rest = subtitle?.split(" · ")?.filterNot { it.startsWith("Min due") }.orEmpty()
            return listOf(listOfNotNull(amount, title).joinToString(" · "), (listOfNotNull(due) + rest).joinToString(" · ")).filter { it.isNotBlank() }
        }

        /** An Indian mobile number in running text: +91 or 0 optional, then 10 digits, spaces or a dash allowed after five. */
        private val PHONE_IN_TEXT = Regex("""(?<![\d+])(?:\+91[\s-]?|0)?[6-9]\d{4}[\s-]?\d{5}(?!\d)""")

        /** What the notification's Call dials: the sender when it is a phone number, else the first mobile number in the SMS. */
        fun callNumber(address: String, body: String): String? =
            if (net.smsdesk.data.sms.SenderNormalizer.normalize(address).isPhone) address
            else PHONE_IN_TEXT.find(body)?.value?.filter { it.isDigit() || it == '+' }

        const val CHANNEL_PERSONAL = "personal"
        const val CHANNEL_TRANSACTIONS = "transactions"
        const val CHANNEL_PROMOTIONS = "promotions"
        const val CHANNEL_REMINDERS = "reminders"
        const val CHANNEL_APP = "app"
        private const val BACKUP_ID = 0x3ffffff0
        // Money out / in on the notification title. Saturated enough to read on both the light and the dark shade.
        private const val MONEY_OUT = 0xFFE53935.toInt()
        private const val MONEY_IN = 0xFF2E9E5B.toInt()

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
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL_REMINDERS, context.getString(R.string.channel_reminders), NotificationManager.IMPORTANCE_HIGH)
                    .apply { description = context.getString(R.string.channel_reminders_desc) },
            )
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL_APP, context.getString(R.string.channel_app), NotificationManager.IMPORTANCE_DEFAULT)
                    .apply { description = context.getString(R.string.channel_app_desc) },
            )
        }

        /** True when the app may post and the channel is not muted by the user. */
        fun channelEnabled(context: Context, channel: String): Boolean {
            val nm = NotificationManagerCompat.from(context)
            if (!nm.areNotificationsEnabled()) return false
            val ch = nm.getNotificationChannel(channel) ?: return true
            return ch.importance != NotificationManager.IMPORTANCE_NONE
        }
    }
}
