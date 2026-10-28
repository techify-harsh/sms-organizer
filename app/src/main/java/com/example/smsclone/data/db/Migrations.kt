package com.example.smsclone.data.db

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * Room's own history, one step per version. Every step only adds, so pins, moves, stars, archive and block
 * flags (which live only here, not in the SMS provider) survive an update. The SQL is copied from the
 * exported schemas in app/schemas; MigrationTest checks each step against them.
 */
object Migrations {
    /** v2, milestone 2: extracted reminder cards. */
    val M1_2 = object : Migration(1, 2) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `reminders` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `type` TEXT NOT NULL, " +
                    "`title` TEXT NOT NULL, `subtitle` TEXT, `vendor` TEXT, `amountPaise` INTEGER, `currency` TEXT NOT NULL, `dueAt` INTEGER, " +
                    "`scheduledAt` INTEGER, `status` TEXT NOT NULL, `sourceSmsId` INTEGER, `sourceFamily` TEXT, `actionLabel` TEXT, " +
                    "`actionUrl` TEXT, `parserId` TEXT, `parserVersion` INTEGER NOT NULL, `dedupeKey` TEXT NOT NULL, `notifiedAt` INTEGER, " +
                    "`createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL)",
            )
            db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_reminders_dedupeKey` ON `reminders` (`dedupeKey`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_reminders_status_dueAt_scheduledAt` ON `reminders` (`status`, `dueAt`, `scheduledAt`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_reminders_sourceSmsId` ON `reminders` (`sourceSmsId`)")
        }
    }

    /** v3, milestone 3: send later, quick replies, backup history. */
    val M2_3 = object : Migration(2, 3) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `scheduled_sms` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `address` TEXT NOT NULL, " +
                    "`senderFamily` TEXT NOT NULL, `body` TEXT NOT NULL, `sendAt` INTEGER NOT NULL, `status` TEXT NOT NULL, `sentSmsId` INTEGER, " +
                    "`attempts` INTEGER NOT NULL, `lastError` TEXT, `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL)",
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_scheduled_sms_status_sendAt` ON `scheduled_sms` (`status`, `sendAt`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_scheduled_sms_senderFamily` ON `scheduled_sms` (`senderFamily`)")
            db.execSQL("CREATE TABLE IF NOT EXISTS `quick_replies` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `text` TEXT NOT NULL, `position` INTEGER NOT NULL)")
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `backups` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `location` TEXT NOT NULL, `uri` TEXT, " +
                    "`messageCount` INTEGER NOT NULL, `sizeBytes` INTEGER NOT NULL, `status` TEXT NOT NULL, `createdAt` INTEGER NOT NULL)",
            )
        }
    }

    /** v4, milestone 4a: delivery receipts. Old rows have no report, which reads as "sent". */
    val M3_4 = object : Migration(3, 4) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE `messages_meta` ADD COLUMN `delivery` TEXT")
        }
    }

    /** v5, milestone 4a: why a thread is in its category. Old rows get no reason; the dialog falls back to the source. */
    val M4_5 = object : Migration(4, 5) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE `threads_meta` ADD COLUMN `categoryReason` TEXT")
        }
    }

    /** v6, fixes #5 and #6: the recycle bin, and the SIM each message used. Old rows read as "SIM unknown". */
    val M5_6 = object : Migration(5, 6) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE `messages_meta` ADD COLUMN `subId` INTEGER NOT NULL DEFAULT -1")
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `bin` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `address` TEXT NOT NULL, " +
                    "`senderFamily` TEXT NOT NULL, `displayName` TEXT NOT NULL, `body` TEXT NOT NULL, `date` INTEGER NOT NULL, " +
                    "`type` INTEGER NOT NULL, `read` INTEGER NOT NULL, `subId` INTEGER NOT NULL, `starred` INTEGER NOT NULL, `deletedAt` INTEGER NOT NULL)",
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_bin_deletedAt` ON `bin` (`deletedAt`)")
        }
    }

    /** v7, Finance: parsed money SMS. Starts empty; the first sync parses every bank SMS already on the phone. */
    val M6_7 = object : Migration(6, 7) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `finance_events` (`smsId` INTEGER NOT NULL, `senderFamily` TEXT NOT NULL, `kind` TEXT NOT NULL, " +
                    "`direction` TEXT, `amountPaise` INTEGER, `issuer` TEXT, `accountKind` TEXT, `last4` TEXT, `label` TEXT, `accountKey` TEXT, " +
                    "`merchant` TEXT, `balancePaise` INTEGER, `balanceKind` TEXT, `outstandingPaise` INTEGER, `totalDuePaise` INTEGER, " +
                    "`minDuePaise` INTEGER, `dueDate` INTEGER, `confirmation` INTEGER NOT NULL, `eventDate` INTEGER NOT NULL, " +
                    "`smsDate` INTEGER NOT NULL, `ruleId` TEXT NOT NULL, `rulesVersion` INTEGER NOT NULL, PRIMARY KEY(`smsId`))",
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_finance_events_accountKey_eventDate` ON `finance_events` (`accountKey`, `eventDate`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_finance_events_smsDate` ON `finance_events` (`smsDate`)")
        }
    }

    val ALL = arrayOf(M1_2, M2_3, M3_4, M4_5, M5_6, M6_7)
}
