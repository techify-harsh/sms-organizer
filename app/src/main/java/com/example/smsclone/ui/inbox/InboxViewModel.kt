package com.example.smsclone.ui.inbox

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.smsclone.Graph
import com.example.smsclone.data.db.Category
import com.example.smsclone.data.db.ThreadMeta
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class ThreadRowUi(
    val family: String,
    val displayName: String,
    val snippet: String,
    val lastMessageAt: Long,
    val unread: Int,
    val pinned: Boolean,
)

@OptIn(ExperimentalCoroutinesApi::class)
class InboxViewModel : ViewModel() {
    private val db = Graph.db

    val category = MutableStateFlow(Category.PERSONAL)

    val rows: StateFlow<List<ThreadRowUi>> = category
        .flatMapLatest { db.threads().observeByCategory(it) }
        .map { groupByFamily(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val unreadByCategory: StateFlow<Map<String, Int>> = db.threads().observeUnreadByCategory()
        .map { list -> list.associate { it.category to it.unread } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    private val _syncing = MutableStateFlow(false)
    val syncing: StateFlow<Boolean> = _syncing

    fun select(cat: String) { category.value = cat }

    fun sync() {
        if (_syncing.value) return
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            _syncing.value = true
            try { Graph.ingest.fullSync() } finally { _syncing.value = false }
        }
    }

    fun markAllRead() {
        val cat = category.value
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            val threads = db.threads().all().filter { it.category == cat }
            Graph.store.markThreadsRead(threads.map { it.threadId })
            db.threads().markCategoryRead(cat, System.currentTimeMillis())
            threads.map { it.senderFamily }.distinct().forEach { Graph.notifier.cancel(it) }
        }
    }

    /** Several provider threads (VM-HDFCBK, AD-HDFCBK) show as one row per sender family. */
    private fun groupByFamily(threads: List<ThreadMeta>): List<ThreadRowUi> =
        threads.groupBy { it.senderFamily }.map { (family, group) ->
            val latest = group.maxBy { it.lastMessageAt }
            ThreadRowUi(
                family = family,
                displayName = latest.displayName,
                snippet = latest.snippet,
                lastMessageAt = latest.lastMessageAt,
                unread = group.sumOf { it.unreadCount },
                pinned = group.any { it.pinned },
            )
        }.sortedWith(compareByDescending<ThreadRowUi> { it.pinned }.thenByDescending { it.lastMessageAt })
}
