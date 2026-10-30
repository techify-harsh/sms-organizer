package net.smsdesk.ui.inbox

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import net.smsdesk.Graph
import net.smsdesk.data.db.Category
import net.smsdesk.data.db.MessageHit
import net.smsdesk.data.db.ThreadMeta
import net.smsdesk.data.settings.DefaultFolder
import net.smsdesk.data.settings.Settings
import net.smsdesk.data.settings.SwipeAction
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOn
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
    val muted: Boolean,
    val category: String,
)

const val TAB_STARRED = "starred"

@OptIn(ExperimentalCoroutinesApi::class)
class InboxViewModel : ViewModel() {
    private val db = Graph.db
    private val actions = Graph.threadActions

    val category = MutableStateFlow(Category.PERSONAL)
    val unreadOnly: StateFlow<Boolean> = Graph.settings.unreadOnly.stateIn(viewModelScope, SharingStarted.Eagerly, false)
    val prefs: StateFlow<Settings.Prefs> = Graph.settings.prefs.stateIn(viewModelScope, SharingStarted.Eagerly, Settings.Prefs())
    private var userPicked = false
    val missedAlert: StateFlow<Settings.MissedAlert?> = Graph.settings.missedAlert.stateIn(viewModelScope, SharingStarted.Eagerly, null)
    fun dismissMissedAlert() = io { Graph.settings.clearMissedAlert() }

    init {
        // S26 "Open on": the last used tab or a fixed one, read once at start.
        viewModelScope.launch(Dispatchers.IO) {
            val p = Graph.settings.prefsNow()
            val start = if (p.defaultFolder == DefaultFolder.LAST) p.lastFolder else p.defaultFolder
            if (!userPicked && start in Category.ALL) category.value = start
        }
    }
    val selected = MutableStateFlow<Set<String>>(emptySet())

    /** Fix #6: -1 shows every SIM; otherwise only threads with a message on that subscription. */
    val simFilter = MutableStateFlow(-1)
    private val simThreads = simFilter.flatMapLatest { sub ->
        if (sub < 0) kotlinx.coroutines.flow.flowOf(null) else db.messages().observeThreadIdsForSim(sub).map { it.toSet() }
    }

    private val allRows: StateFlow<List<ThreadRowUi>> = category
        .flatMapLatest { cat -> if (cat == TAB_STARRED) kotlinx.coroutines.flow.flowOf(emptyList()) else db.threads().observeByCategory(cat) }
        .combine(simThreads) { threads, ids -> if (ids == null) threads else threads.filter { it.threadId in ids } }
        .map { groupByFamily(it) }
        // Off the main thread: with thousands of chats, grouping and sorting on every update dropped frames by the second.
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val rows: StateFlow<List<ThreadRowUi>> = combine(allRows, unreadOnly) { rows, unread ->
        if (unread) rows.filter { it.unread > 0 } else rows
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val starred: StateFlow<List<MessageHit>> = db.messages().observeStarred()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val unreadByCategory: StateFlow<Map<String, Int>> = db.threads().observeUnreadByCategory()
        .map { list -> list.associate { it.category to it.unread } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    fun select(cat: String) {
        userPicked = true; category.value = cat; clearSelection()
        if (cat in Category.ALL) io { Graph.settings.setLastFolder(cat) }
    }

    /** S11: swipe on a row. Move-to is handled by the screen (it needs the sheet). Returns true when it did something. */
    fun swipe(family: String, action: String): Boolean {
        when (action) {
            SwipeAction.MARK_READ -> io { actions.markRead(listOf(family)) }
            SwipeAction.MARK_UNREAD -> io { actions.markUnread(listOf(family)) }
            SwipeAction.ARCHIVE -> io { actions.archive(listOf(family), true) }
            else -> return false
        }
        return true
    }

    /** [then] gets the bin ids, on the IO thread, so the screen can offer Undo. */
    fun deleteFamily(family: String, then: (List<Long>) -> Unit = {}) = io { then(actions.delete(listOf(family))) }
    fun undoDelete(binIds: List<Long>) = io { Graph.recycleBin.restore(binIds) }
    fun unarchive(family: String) = io { actions.archive(listOf(family), false) }
    fun moveFamily(family: String, category: String, moveFuture: Boolean) = io { actions.move(listOf(family), category, moveFuture) }

    fun setUnreadOnly(on: Boolean) = io { Graph.settings.setUnreadOnly(on) }

    fun markAllRead() {
        val cat = category.value
        io {
            val threads = db.threads().all().filter { it.category == cat && !it.archived && !it.blocked }
            Graph.store.markThreadsRead(threads.map { it.threadId })
            db.threads().markCategoryRead(cat, System.currentTimeMillis())
            threads.map { it.senderFamily }.distinct().forEach { Graph.notifier.cancel(it) }
        }
    }

    // ----- selection (S17) -----
    fun toggle(family: String) {
        selected.value = selected.value.let { if (family in it) it - family else it + family }
    }
    fun selectAll() { selected.value = rows.value.map { it.family }.toSet() }
    fun clearSelection() { selected.value = emptySet() }

    private fun selectedFamilies(): List<String> = selected.value.toList()
    fun selectedRows(): List<ThreadRowUi> = rows.value.filter { it.family in selected.value }

    fun pinSelected() { val f = selectedFamilies(); val on = selectedRows().any { !it.pinned }; io { actions.pin(f, on) }; clearSelection() }
    fun muteSelected() { val f = selectedFamilies(); val on = selectedRows().any { !it.muted }; io { actions.mute(f, on) }; clearSelection() }
    fun archiveSelected() { val f = selectedFamilies(); io { actions.archive(f, true) }; clearSelection() }
    fun blockSelected() { val f = selectedFamilies(); io { actions.block(f, true) }; clearSelection() }
    fun markUnreadSelected() { val f = selectedFamilies(); io { actions.markUnread(f) }; clearSelection() }
    fun deleteSelected() { val f = selectedFamilies(); io { actions.delete(f) }; clearSelection() }
    fun moveSelected(category: String, moveFuture: Boolean) { val f = selectedFamilies(); io { actions.move(f, category, moveFuture) }; clearSelection() }

    private fun io(block: suspend () -> Unit) = viewModelScope.launch(Dispatchers.IO) { block() }

    /** One row per sender family: an exact sender ID, or one number however it was written (several provider threads). */
    companion object {
        fun groupByFamily(threads: List<ThreadMeta>): List<ThreadRowUi> =
            threads.groupBy { it.senderFamily }.map { (family, group) ->
                val latest = group.maxBy { it.lastMessageAt }
                ThreadRowUi(
                    family = family,
                    displayName = latest.displayName,
                    snippet = latest.snippet,
                    lastMessageAt = latest.lastMessageAt,
                    unread = group.sumOf { it.unreadCount },
                    pinned = group.any { it.pinned },
                    muted = group.any { it.muted },
                    category = latest.category,
                )
            }.sortedWith(compareByDescending<ThreadRowUi> { it.pinned }.thenByDescending { it.lastMessageAt })
    }
}
