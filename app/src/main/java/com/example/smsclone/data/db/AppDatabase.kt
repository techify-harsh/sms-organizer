package com.example.smsclone.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [ThreadMeta::class, MessageMeta::class, MessageFts::class, SenderRule::class, Reminder::class, ScheduledSms::class, QuickReply::class, BackupRecord::class],
    version = 3,
    exportSchema = true,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun threads(): ThreadDao
    abstract fun messages(): MessageDao
    abstract fun rules(): RuleDao
    abstract fun reminders(): ReminderDao
    abstract fun scheduled(): ScheduledSmsDao
    abstract fun quickReplies(): QuickReplyDao
    abstract fun backups(): BackupDao

    companion object {
        fun build(context: Context): AppDatabase =
            Room.databaseBuilder(context, AppDatabase::class.java, "smsclone.db")
                // Pre-release: Room metadata is a cache of the SMS provider and is rebuilt by fullSync.
                .fallbackToDestructiveMigration()
                .build()
    }
}
