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
 * Each exported schema (app/schemas, v1 to v6) is opened as it was, given a pinned, muted, moved thread with a
 * starred message and a user rule, then migrated to the latest version. Room validates the result against v7,
 * and the flags must come through, read both as raw rows and through the real DAOs.
 */
@RunWith(AndroidJUnit4::class)
class MigrationTest {
    private val latest = 7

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
