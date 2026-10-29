package com.example.smsclone.ui.search

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.smsclone.Graph
import com.example.smsclone.R
import com.example.smsclone.domain.Search
import com.example.smsclone.ui.TimeText
import com.example.smsclone.ui.components.EmptyState
import com.example.smsclone.ui.components.MessageHitRow
import com.example.smsclone.ui.components.SearchHeader
import com.example.smsclone.ui.components.SelectableThreadRow
import com.example.smsclone.ui.theme.AppTheme
import com.example.smsclone.ui.theme.AppType
import com.example.smsclone.ui.theme.Size
import com.example.smsclone.ui.theme.Space
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn

@OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
class SearchViewModel : ViewModel() {
    val query = MutableStateFlow("")
    val result: StateFlow<Search.Result?> = query
        .debounce(250)
        .mapLatest { q -> if (q.trim().length < 2) null else Graph.search.run(q) }
        .flowOn(Dispatchers.IO)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
}

/** S20: name, number or keyword, results across every category. */
@Composable
fun SearchScreen(vm: SearchViewModel, onBack: () -> Unit, onOpenThread: (String) -> Unit) {
    val c = AppTheme.colors
    val query by vm.query.collectAsStateWithLifecycle()
    val result by vm.result.collectAsStateWithLifecycle()
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }

    Scaffold(
        containerColor = c.bg,
        topBar = { SearchHeader(query = query, onQueryChange = { vm.query.value = it }, onBack = onBack, focusRequester = focus) },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).background(c.bg)) {
            val r = result
            when {
                query.trim().length < 2 -> EmptyState(stringResource(R.string.empty_search), Modifier.fillMaxSize())
                r == null -> Unit
                r.threads.isEmpty() && r.messages.isEmpty() -> EmptyState(stringResource(R.string.empty_search_none), Modifier.fillMaxSize())
                else -> LazyColumn(Modifier.fillMaxSize()) {
                    if (r.threads.isNotEmpty()) {
                        item { SectionLabel(stringResource(R.string.title_messages)) }
                        items(r.threads, key = { "t-" + it.senderFamily }) { t ->
                            SelectableThreadRow(
                                name = t.displayName, family = t.senderFamily, snippet = t.snippet,
                                stamp = TimeText.rowStamp(t.lastMessageAt), unread = t.unreadCount, pinned = t.pinned, muted = t.muted, lastMessageAt = t.lastMessageAt,
                                onClick = { onOpenThread(t.senderFamily) }, onLongClick = {},
                            )
                        }
                    }
                    if (r.messages.isNotEmpty()) {
                        item { SectionLabel("${r.messages.size} matching message(s)") }
                        items(r.messages, key = { "m-" + it.smsId }) { hit ->
                            MessageHitRow(
                                name = hit.displayName, family = hit.senderFamily, body = hit.body,
                                stamp = TimeText.rowStamp(hit.receivedAt), outgoing = hit.direction == "out",
                                onClick = { onOpenThread(hit.senderFamily) },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text, style = AppType.sm, color = AppTheme.colors.textMuted,
        modifier = Modifier.padding(horizontal = Size.gutter, vertical = Space.sm).semantics { heading() },
    )
}
