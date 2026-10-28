package com.example.smsclone.domain.finance

import android.content.Context
import android.util.Log
import androidx.room.withTransaction
import com.example.smsclone.data.db.AccountKind
import com.example.smsclone.data.db.AppDatabase
import com.example.smsclone.data.db.FinanceEvent
import com.example.smsclone.data.sms.ProviderSms
import com.example.smsclone.data.sms.SenderNormalizer

/**
 * Keeps finance_events in step with the inbox: one row per bank SMS that the parser understood (or kept as unparsed).
 * Ingest calls [record] for each new message and [reparseIfNeeded] on every full sync; both run under Ingest's lock.
 */
class Finance(private val context: Context, private val db: AppDatabase) {

    val parser: FinanceParser by lazy {
        FinanceParser(FinanceRules.parse(context.assets.open(FinanceRules.ASSET).bufferedReader().use { it.readText() }))
    }

    /** A new (or replaced) message: keep, replace or drop its row, and return it. Never throws into Ingest. */
    suspend fun record(sms: ProviderSms, family: String): FinanceEvent? {
        if (!sms.incoming) return null
        return try {
            val out = parser.parse(sms.id, family, sms.body, sms.date)
            if (out.event != null) db.finance().upsert(out.event) else db.finance().delete(sms.id)
            out.event
        } catch (e: Exception) {
            Log.w(TAG, "finance parse failed for ${sms.id}", e)
            null
        }
    }

    /** "HDFC XX8045", "HDFC PayZapp" or "HDFC": the same name the Finance page gives the account. */
    fun accountName(e: FinanceEvent): String? {
        val issuer = e.issuer ?: return null
        val name = parser.rules.issuer(issuer)?.name ?: issuer
        return when {
            e.accountKind == AccountKind.WALLET -> listOfNotNull(name, e.label).joinToString(" ")
            e.last4.isNullOrEmpty() -> name
            else -> "$name XX${e.last4}"
        }
    }

    /**
     * Once per rules version (and on the first run after the v7 update): parse every incoming bank SMS again, so a
     * better rule fixes history too. [force] for the Refresh menu item.
     */
    suspend fun reparseIfNeeded(all: List<ProviderSms>, force: Boolean = false): Boolean {
        val prefs = context.getSharedPreferences(MIGRATIONS, Context.MODE_PRIVATE)
        val version = parser.rules.version
        if (!force && prefs.getInt(RULES_VERSION, -1) == version) return false
        val events = all.asSequence().filter { it.incoming }.mapNotNull { sms ->
            val family = SenderNormalizer.normalize(sms.address).family
            runCatching { parser.parse(sms.id, family, sms.body, sms.date).event }.getOrNull()
        }.toList()
        db.withTransaction {
            db.finance().deleteAll()
            db.finance().insertAll(events)
        }
        prefs.edit().putInt(RULES_VERSION, version).apply()
        Log.i(TAG, "re-parsed ${events.size} money SMS with rules v$version")
        return true
    }

    companion object {
        private const val TAG = "Finance"
        private const val MIGRATIONS = "migrations"
        private const val RULES_VERSION = "finance_rules_version"
    }
}
