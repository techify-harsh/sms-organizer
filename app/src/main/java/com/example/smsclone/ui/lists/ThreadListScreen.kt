package com.example.smsclone.ui.lists

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material.icons.filled.Unarchive
import androidx.compose.material.icons.filled.Undo
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.smsclone.Graph
import com.example.smsclone.R
import com.example.smsclone.ui.TimeText
import com.example.smsclone.ui.components.EmptyState
import com.example.smsclone.ui.components.HeaderIcon
import com.example.smsclone.ui.components.SelectableThreadRow
import com.example.smsclone.ui.components.SelectionHeader
import com.example.smsclone.ui.components.SubHeader
import com.example.smsclone.ui.inbox.ConfirmDialog
import com.example.smsclone.ui.inbox.InboxViewModel
import com.example.smsclone.ui.inbox.ThreadRowUi
import com.example.smsclone.ui.theme.AppTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class ListKind { ARCHIVE, BLOCKED }

class ThreadListViewModel(val kind: ListKind) : ViewModel() {
    private val db = Graph.db
    val selected = MutableStateFlow<Set<String>>(emptySet())
    val rows: StateFlow<List<ThreadRowUi>> =
        (if (kind == ListKind.ARCHIVE) db.threads().observeArchived() else db.threads().observeBlocked())
            .map { InboxViewModel.groupByFamily(it) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun toggle(family: String) { selected.value = selected.value.let { if (family in it) it - family else it + family } }
    fun selectAll() { selected.value = rows.value.map { it.family }.toSet() }
    fun clear() { selected.value = emptySet() }

    /** Unarchive or unblock, depending on the list. */
    fun restoreSelected() {
        val f = selected.value.toList()
        viewModelScope.launch(Dispatchers.IO) {
            if (kind == ListKind.ARCHIVE) Graph.threadActions.archive(f, false) else Graph.threadActions.block(f, false)
        }
        clear()
    }

    fun deleteSelected() {
        val f = selected.value.toList()
        viewModelScope.launch(Dispatchers.IO) { Graph.threadActions.delete(f) }
        clear()
    }

    class Factory(private val kind: ListKind) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T = ThreadListViewModel(kind) as T
    }
}

/** S05 Archived and S06 Blocked: the inbox list with its own empty copy and restore action. */
@Composable
fun ThreadListScreen(vm: ThreadListViewModel, onBack: () -> Unit, onOpenThread: (String) -> Unit) {
    val c = AppTheme.colors
    val rows by vm.rows.collectAsStateWithLifecycle()
    val selected by vm.selected.collectAsStateWithLifecycle()
    val selecting = selected.isNotEmpty()
    var confirmDelete by remember { mutableStateOf(false) }
    val archive = vm.kind == ListKind.ARCHIVE

    BackHandler(enabled = selecting) { vm.clear() }

    Scaffold(
        containerColor = c.bg,
        topBar = {
            if (selecting) {
                SelectionHeader(count = selected.size, onClose = { vm.clear() }) {
                    HeaderIcon(Icons.Default.SelectAll, stringResource(R.string.action_select_all)) { vm.selectAll() }
                    HeaderIcon(
                        if (archive) Icons.Default.Unarchive else Icons.Default.Undo,
                        stringResource(if (archive) R.string.action_unarchive else R.string.action_unblock),
                    ) { vm.restoreSelected() }
                    HeaderIcon(Icons.Default.Delete, stringResource(R.string.action_delete)) { confirmDelete = true }
                }
            } else {
                SubHeader(stringResource(if (archive) R.string.title_archive else R.string.title_blocked), onBack = onBack)
            }
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).background(c.bg)) {
            if (rows.isEmpty()) {
                EmptyState(stringResource(if (archive) R.string.empty_archive else R.string.empty_blocked), Modifier.fillMaxSize())
            } else {
                LazyColumn(Modifier.fillMaxSize()) {
                    items(rows, key = { it.family }) { row ->
                        SelectableThreadRow(
                            name = row.displayName, family = row.family, snippet = row.snippet,
                            stamp = TimeText.rowStamp(row.lastMessageAt), unread = row.unread, pinned = row.pinned, muted = row.muted, lastMessageAt = row.lastMessageAt,
                            selected = row.family in selected, selectionMode = selecting,
                            onClick = { if (selecting) vm.toggle(row.family) else onOpenThread(row.family) },
                            onLongClick = { vm.toggle(row.family) },
                        )
                    }
                    item { Box(Modifier.fillMaxWidth().padding(bottom = 24.dp)) }
                }
            }
        }
    }
    if (confirmDelete) {
        ConfirmDialog(
            text = stringResource(R.string.confirm_delete_threads).format(selected.size),
            confirmLabel = stringResource(R.string.action_delete),
            onConfirm = { confirmDelete = false; vm.deleteSelected() },
            onDismiss = { confirmDelete = false },
        )
    }
}
