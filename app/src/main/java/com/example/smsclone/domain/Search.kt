package com.example.smsclone.domain

import com.example.smsclone.data.db.AppDatabase
import com.example.smsclone.data.db.MessageHit
import com.example.smsclone.data.db.ThreadMeta

/** Name, number or keyword search. Names come from threads_meta, keywords from the FTS mirror. */
class Search(private val db: AppDatabase) {

    data class Result(val threads: List<ThreadMeta>, val messages: List<MessageHit>)

    suspend fun run(raw: String): Result {
        val q = raw.trim()
        if (q.length < 2) return Result(emptyList(), emptyList())
        val threads = db.threads().searchNames(q)
            .groupBy { it.senderFamily }.map { (_, g) -> g.maxBy { it.lastMessageAt } }
            .sortedByDescending { it.lastMessageAt }
        val messages = try {
            db.messages().search(ftsQuery(q))
        } catch (e: Exception) {
            emptyList()
        }
        return Result(threads, messages)
    }

    /** "hdfc 2450" -> "hdfc* 2450*": every term is a prefix, all terms must match. Quotes are dropped. */
    fun ftsQuery(q: String): String =
        q.split(Regex("\\s+"))
            .map { it.replace("\"", "").replace("*", "").replace("'", "") }
            .filter { it.isNotBlank() }
            .joinToString(" ") { "$it*" }
}
