package com.example.smsclone.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [ThreadMeta::class, MessageMeta::class, MessageFts::class, SenderRule::class, Reminder::class],
    version = 2,
    exportSchema = true,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun threads(): ThreadDao
    abstract fun messages(): MessageDao
    abstract fun rules(): RuleDao
    abstract fun reminders(): ReminderDao

    companion object {
        fun build(context: Context): AppDatabase =
            Room.databaseBuilder(context, AppDatabase::class.java, "smsclone.db")
                // Pre-release: Room metadata is a cache of the SMS provider and is rebuilt by fullSync.
                .fallbackToDestructiveMigration()
                .build()
    }
}
