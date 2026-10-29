package com.example.smsclone.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [ThreadMeta::class, MessageMeta::class, MessageFts::class, SenderRule::class, Reminder::class, ScheduledSms::class, QuickReply::class, BackupRecord::class, BinnedSms::class, FinanceEvent::class],
    version = 8,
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
    abstract fun bin(): BinDao
    abstract fun finance(): FinanceDao

    companion object {
        fun build(context: Context): AppDatabase =
            Room.databaseBuilder(context, AppDatabase::class.java, "smsclone.db")
                // Pins, moves, stars, archive and block flags live only here, so every version bump needs a real
                // step in Migrations (no destructive fallback: a missing step fails loudly in MigrationTest instead).
                .addMigrations(*Migrations.ALL)
                .build()
    }
}
