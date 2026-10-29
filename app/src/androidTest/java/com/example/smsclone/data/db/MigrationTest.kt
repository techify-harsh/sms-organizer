package com.example.smsclone.data.db

import androidx.room.Room
import androidx.room.testing.MigrationTestHelper
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Each exported schema (app/schemas, v1 to v7) is opened as it was, given a pinned, muted, moved thread with a
 * starred message and a user rule, then migrated to the latest version. Room validates the result against v8,
 * and the flags must come through, read both as raw rows and through the real DAOs. [from7Rekeys] checks the v8
 * step itself: 0.2's header families split into exact sender IDs with every flag, rule and link carried.
 */
@RunWith(AndroidJUnit4::class)
class MigrationTest {
    private val latest = 8

    @get:Rule
    val helper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        AppDatabase::class.java,
        emptyList(),
        FrameworkSQLiteOpenHelperFactory(),
    )

    @Test fun from1() = migrateFrom(1)
    @Test fun from2() = migrateFrom(2)
    @Test fun from3() = migrateFrom(3)
    @Test fun from4() = migrateFrom(4)
    @Test fun from5() = migrateFrom(5)
    @Test fun from6() = migrateFrom(6)
    @Test fun from7() = migrateFrom(7)

    @Test
    fun from7Rekeys() {
        val name = "migration-rekey.db"
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        context.deleteDatabase(name)
        val now = 1_790_000_000_000L
        helper.createDatabase(name, 7).apply {
            fun thread(id: Long, family: String, name: String, address: String, category: String, source: String, pinned: Int, archived: Int, blocked: Int) = execSQL(
                "insert into threads_meta (threadId, senderFamily, displayName, address, category, categorySource, categoryReason, pinned, muted, blocked, " +
                    "archived, lastMessageAt, unreadCount, snippet, createdAt, updatedAt) values ($id, '$family', '$name', '$address', '$category', '$source', " +
                    "'${if (source == CategorySource.USER) now else "S"}', $pinned, 0, $blocked, $archived, $now, 0, 's', $now, $now)",
            )
            // 0.2: one family "HDFCBK" for three provider threads, one of them a spoof without an operator code, all pinned
            // and moved to Transactions by the user. A shop family moved to Offers, an unprefixed sender blocked.
            thread(1, "HDFCBK", "HDFCBK", "JM-HDFCBK-S", Category.FINANCE, CategorySource.USER, 1, 0, 0)
            thread(2, "HDFCBK", "HDFCBK", "VM-HDFCBK-T", Category.FINANCE, CategorySource.USER, 1, 0, 0)
            thread(3, "HDFCBK", "HDFCBK", "HDFCBK-S", Category.FINANCE, CategorySource.USER, 1, 0, 0)
            thread(4, "SHOPZY", "SHOPZY", "AD-SHOPZY", Category.PROMOTIONS, CategorySource.USER, 0, 1, 0)
            thread(5, "SHOPZY", "SHOPZY", "SHOPZY", Category.PROMOTIONS, CategorySource.USER, 0, 1, 0)
            thread(6, "LOTTRY", "LOTTRY", "LOTTRY", Category.TRANSACTIONS, CategorySource.DEFAULT, 0, 0, 1)
            thread(7, "+919800000041", "Ravi", "+919800000041", Category.PERSONAL, CategorySource.DEFAULT, 1, 0, 0)
            for ((sms, threadId, address) in listOf(Triple(11L, 1L, "JM-HDFCBK-S"), Triple(12L, 2L, "VM-HDFCBK-T"), Triple(13L, 3L, "HDFCBK-S"), Triple(14L, 4L, "AD-SHOPZY"))) {
                execSQL(
                    "insert into messages_meta (smsId, threadId, address, receivedAt, direction, starred, isOtp, parserVersion, bodyHash, createdAt, subId) " +
                        "values ($sms, $threadId, '$address', $now, 'in', ${if (sms == 11L) 1 else 0}, 0, 1, 'h$sms', $now, -1)",
                )
            }
            fun rule(pattern: String, category: String) = execSQL(
                "insert into sender_rules (pattern, matchType, category, moveFuture, createdBy, createdAt) values ('$pattern', 'family', '$category', 1, 'user', $now)",
            )
            rule("HDFCBK", Category.FINANCE)
            rule("SHOPZY", Category.PROMOTIONS)
            rule("+919800000041", Category.PERSONAL)
            execSQL(
                "insert into finance_events (smsId, senderFamily, kind, confirmation, eventDate, smsDate, ruleId, rulesVersion) values " +
                    "(11, 'HDFCBK', 'txn', 0, $now, $now, 'r', 2)",
            )
            execSQL(
                "insert into reminders (id, type, title, currency, status, sourceSmsId, sourceFamily, parserVersion, dedupeKey, createdAt, updatedAt) values " +
                    "(8, 'bill', 'Card due', 'INR', 'active', 11, 'HDFCBK', 4, 'bill:x', $now, $now)",
            )
            execSQL(
                "insert into bin (address, senderFamily, displayName, body, date, type, read, subId, starred, deletedAt) values " +
                    "('AD-SHOPZY', 'SHOPZY', 'SHOPZY', 'b', $now, 1, 1, -1, 0, $now)",
            )
            execSQL(
                "insert into scheduled_sms (address, senderFamily, body, sendAt, status, attempts, createdAt, updatedAt) values " +
                    "('98000 00041', '+919800000041', 'hi', $now, 'pending', 0, $now, $now)",
            )
            close()
        }

        helper.runMigrationsAndValidate(name, latest, true, *Migrations.ALL).close()

        val db = Room.databaseBuilder(context, AppDatabase::class.java, name).addMigrations(*Migrations.ALL).build()
        try {
            runBlocking {
                val t = db.threads().all().associateBy { it.threadId }
                assertEquals("JM-HDFCBK-S", t.getValue(1).senderFamily)
                assertEquals("the chat shows the full ID", "JM-HDFCBK-S", t.getValue(1).displayName)
                assertEquals("VM-HDFCBK-T", t.getValue(2).senderFamily)
                assertEquals("HDFCBK-S", t.getValue(3).senderFamily)
                assertTrue("pins carried to every new chat", listOf(1L, 2L, 3L, 7L).all { t.getValue(it).pinned })
                assertEquals("the real bank keeps the user's move", CategorySource.USER, t.getValue(1).categorySource)
                assertEquals(Category.FINANCE, t.getValue(2).category)
                assertEquals("a spoof loses a move to Transactions", Category.TRANSACTIONS, t.getValue(3).category)
                assertEquals(CategorySource.DEFAULT, t.getValue(3).categorySource)
                assertTrue("archive carried", t.getValue(4).archived && t.getValue(5).archived)
                assertEquals("a move to Offers stays on an unprefixed chat", Category.PROMOTIONS, t.getValue(5).category)
                assertTrue("block carried", t.getValue(6).blocked)
                assertEquals("LOTTRY", t.getValue(6).senderFamily)
                assertEquals("numbers keep their key and name", "+919800000041", t.getValue(7).senderFamily)
                assertEquals("Ravi", t.getValue(7).displayName)
                assertTrue("stars carried", db.messages().get(11)!!.starred)

                val rules = db.rules().all().filter { it.createdBy == "user" }.map { "${it.matchType}:${it.pattern}:${it.category}" }.toSet()
                assertEquals(
                    setOf(
                        "header:HDFCBK:${Category.FINANCE}", // registered HDFCBK only; HDFCBK-S gets no Transactions rule
                        "header:SHOPZY:${Category.PROMOTIONS}",
                        "family:SHOPZY:${Category.PROMOTIONS}", // the unprefixed SHOPZY chat keeps its move
                        "family:+919800000041:${Category.PERSONAL}",
                    ),
                    rules,
                )
                assertEquals("JM-HDFCBK-S", db.finance().all().single().senderFamily)
                assertEquals("JM-HDFCBK-S", db.reminders().get(8)!!.sourceFamily)
                val raw = db.openHelper.readableDatabase
                raw.query("select senderFamily, displayName from bin").use { c ->
                    assertTrue(c.moveToFirst()); assertEquals("AD-SHOPZY", c.getString(0)); assertEquals("AD-SHOPZY", c.getString(1))
                }
                raw.query("select senderFamily from scheduled_sms").use { c -> assertTrue(c.moveToFirst()); assertEquals("+919800000041", c.getString(0)) }
            }
        } finally {
            db.close()
            context.deleteDatabase(name)
        }
    }

    private fun migrateFrom(version: Int) {
        val name = "migration-from-$version.db"
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        context.deleteDatabase(name)

        helper.createDatabase(name, version).apply {
            seed(this, version)
            close()
        }

        helper.runMigrationsAndValidate(name, latest, true, *Migrations.ALL).apply {
            query("select pinned, muted, archived, category, categorySource, categoryReason from threads_meta where threadId = 41").use { c ->
                assertTrue("thread row survives from v$version", c.moveToFirst())
                assertEquals(1, c.getInt(0))
                assertEquals(1, c.getInt(1))
                assertEquals(0, c.getInt(2))
                assertEquals(Category.TRANSACTIONS, c.getString(3))
                assertEquals(CategorySource.USER, c.getString(4))
                assertTrue("no reason for rows older than v5", c.isNull(5))
            }
            query("select starred, delivery from messages_meta where smsId = 901").use { c ->
                assertTrue(c.moveToFirst())
                assertEquals(1, c.getInt(0))
                if (version < 4) assertTrue(c.isNull(1)) else assertEquals(DeliveryStatus.DELIVERED, c.getString(1))
            }
            query("select subId from messages_meta where smsId = 901").use { c ->
                assertTrue(c.moveToFirst()); assertEquals("old rows read as SIM unknown", -1, c.getInt(0))
            }
            query("select count(*) from bin").use { c -> c.moveToFirst(); assertEquals("the bin starts empty", 0, c.getInt(0)) }
            query("select count(*) from finance_events").use { c -> c.moveToFirst(); assertEquals("finance starts empty, the first sync fills it", 0, c.getInt(0)) }
            query("select count(*) from sender_rules where pattern = '+919800000041' and createdBy = 'user' and moveFuture = 1").use { c ->
                c.moveToFirst(); assertEquals(1, c.getInt(0))
            }
            close()
        }

        // And the app's own builder opens it without a destructive fallback.
        val db = Room.databaseBuilder(context, AppDatabase::class.java, name).addMigrations(*Migrations.ALL).build()
        try {
            runBlocking {
                val t = db.threads().get(41)
                assertNotNull(t)
                assertTrue(t!!.pinned && t.muted)
                assertEquals(Category.TRANSACTIONS, t.category)
                assertNull(t.categoryReason)
                assertTrue(db.messages().get(901)!!.starred)
                if (version >= 2) assertEquals("Airtel", db.reminders().get(7)!!.vendor)
                assertEquals(0, db.finance().count())
            }
        } finally {
            db.close()
            context.deleteDatabase(name)
        }
    }

    private fun seed(db: SupportSQLiteDatabase, version: Int) {
        val now = 1_790_000_000_000L
        db.execSQL(
            "insert into threads_meta (threadId, senderFamily, displayName, address, category, categorySource, pinned, muted, blocked, " +
                "archived, lastMessageAt, unreadCount, snippet, createdAt, updatedAt) values " +
                "(41, '+919800000041', 'Ravi', '+919800000041', '${Category.TRANSACTIONS}', '${CategorySource.USER}', 1, 1, 0, 0, $now, 2, 'see you', $now, $now)",
        )
        val delivery = if (version >= 4) ", delivery" to ", '${DeliveryStatus.DELIVERED}'" else "" to ""
        db.execSQL(
            "insert into messages_meta (smsId, threadId, address, receivedAt, direction, starred, isOtp, otpCode, parserVersion, bodyHash, createdAt${delivery.first}) " +
                "values (901, 41, '+919800000041', $now, 'in', 1, 0, null, 1, 'h901', $now${delivery.second})",
        )
        db.execSQL(
            "insert into sender_rules (pattern, matchType, category, moveFuture, createdBy, createdAt) values " +
                "('+919800000041', 'family', '${Category.TRANSACTIONS}', 1, 'user', $now)",
        )
        if (version >= 2) {
            db.execSQL(
                "insert into reminders (id, type, title, vendor, currency, status, parserVersion, dedupeKey, createdAt, updatedAt) values " +
                    "(7, 'bill', 'Airtel postpaid', 'Airtel', 'INR', 'upcoming', 1, 'bill:airtel:41', $now, $now)",
            )
        }
    }
}
