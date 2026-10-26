package com.example.smsclone.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [ThreadMeta::class, MessageMeta::class, MessageFts::class, SenderRule::class],
    version = 1,
    exportSchema = true,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun threads(): ThreadDao
    abstract fun messages(): MessageDao
    abstract fun rules(): RuleDao

    companion object {
        fun build(context: Context): AppDatabase =
            Room.databaseBuilder(context, AppDatabase::class.java, "smsclone.db")
                .fallbackToDestructiveMigration()
                .build()
    }
}
