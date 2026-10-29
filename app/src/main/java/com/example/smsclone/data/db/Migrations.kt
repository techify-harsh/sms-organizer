package com.example.smsclone.data.db

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.example.smsclone.data.sms.LegacyFamily
import com.example.smsclone.data.sms.SenderNormalizer

/**
 * Room's own history, one step per version. Every step only adds (v8 rewrites sender keys in place), so pins, moves, stars, archive and block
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

    /**
     * v8, one chat per exact sender ID (Harsh, 29 Oct 2026). No table changes: every row that names a sender family gets
     * the new key, computed from its own address. Pins, mutes, archive, block and moves live on the thread rows and stay
     * on them, so a 0.2 chat "HDFCBK" that was pinned becomes several pinned chats (JM-HDFCBK-S, VM-HDFCBK-T…). Two
     * things are deliberately not carried: a move to Transactions on a chat without an operator code (it goes back to
     * the app's own sorting), and 0.2 rules on a header family, which become "header" rules for registered IDs only.
     */
    val M7_8 = object : Migration(7, 8) {
        override fun migrate(db: SupportSQLiteDatabase) {
            val splitInto = HashMap<String, MutableSet<String>>()
            val threads = mutableListOf<Rekeyed>()
            db.query("select threadId, senderFamily, address, displayName, category, categorySource from threads_meta").use { c ->
                while (c.moveToNext()) {
                    val address = c.getString(2)
                    val sender = SenderNormalizer.normalize(address)
                    splitInto.getOrPut(c.getString(1)) { linkedSetOf() } += sender.family
                    val name = if (sender.isPhone || SenderNormalizer.isGroup(sender.family)) c.getString(3) else address.trim()
                    val unmove = c.getString(4) == Category.FINANCE && c.getString(5) == CategorySource.USER && !sender.registered
                    threads += Rekeyed(c.getLong(0), sender.family, name, unmove)
                }
            }
            for ((id, family, name, unmove) in threads) {
                db.execSQL("update threads_meta set senderFamily = ?, displayName = ? where threadId = ?", arrayOf(family, name, id))
                if (unmove) {
                    db.execSQL(
                        "update threads_meta set category = ?, categorySource = ?, categoryReason = null where threadId = ?",
                        arrayOf(Category.TRANSACTIONS, CategorySource.DEFAULT, id),
                    )
                }
            }

            val rules = mutableListOf<SenderRule>()
            db.query("select id, pattern, matchType, category, moveFuture, createdBy, createdAt from sender_rules where createdBy = 'user' and matchType = 'family'").use { c ->
                while (c.moveToNext()) {
                    rules += SenderRule(c.getLong(0), c.getString(1), c.getString(2), c.getString(3), c.getInt(4) != 0, c.getString(5), c.getLong(6))
                }
            }
            for (rule in rules) {
                val upgraded = LegacyFamily.upgradeRule(rule, splitInto[rule.pattern].orEmpty())
                if (upgraded == listOf(rule)) continue
                db.execSQL("delete from sender_rules where id = ?", arrayOf(rule.id))
                for (r in upgraded) {
                    db.execSQL(
                        "insert or replace into sender_rules (pattern, matchType, category, moveFuture, createdBy, createdAt) values (?, ?, ?, ?, ?, ?)",
                        arrayOf(r.pattern, r.matchType, r.category, if (r.moveFuture) 1 else 0, r.createdBy, r.createdAt),
                    )
                }
            }

            rekey(db, "select f.smsId, m.address from finance_events f join messages_meta m on m.smsId = f.smsId", "update finance_events set senderFamily = ? where smsId = ?")
            rekey(db, "select r.id, m.address from reminders r join messages_meta m on m.smsId = r.sourceSmsId", "update reminders set sourceFamily = ? where id = ?")
            rekey(db, "select id, address from scheduled_sms", "update scheduled_sms set senderFamily = ? where id = ?")
            val bin = mutableListOf<Triple<Long, String, Boolean>>()
            db.query("select id, address from bin").use { c ->
                while (c.moveToNext()) bin += Triple(c.getLong(0), c.getString(1), SenderNormalizer.normalize(c.getString(1)).isPhone)
            }
            for ((id, address, phone) in bin) {
                val family = SenderNormalizer.normalize(address).family
                if (phone) db.execSQL("update bin set senderFamily = ? where id = ?", arrayOf(family, id))
                else db.execSQL("update bin set senderFamily = ?, displayName = ? where id = ?", arrayOf(family, address.trim(), id))
            }
        }

        /** [select] yields (row id, address); each row gets the key of its address. */
        private fun rekey(db: SupportSQLiteDatabase, select: String, update: String) {
            val rows = mutableListOf<Pair<Long, String>>()
            db.query(select).use { c -> while (c.moveToNext()) rows += c.getLong(0) to SenderNormalizer.normalize(c.getString(1)).family }
            for ((id, family) in rows) db.execSQL(update, arrayOf(family, id))
        }
    }

    /** [unmove]: a move to Transactions that a chat without an operator code may no longer keep. */
    private data class Rekeyed(val threadId: Long, val family: String, val displayName: String, val unmove: Boolean)

    val ALL = arrayOf(M1_2, M2_3, M3_4, M4_5, M5_6, M6_7, M7_8)
}
