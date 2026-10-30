package net.smsdesk.ui.conversation

import androidx.compose.material3.AlertDialogDefaults
import net.smsdesk.ui.theme.outlineIfBlack
import net.smsdesk.ui.theme.blackOutline
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import net.smsdesk.Graph
import net.smsdesk.R
import net.smsdesk.data.db.QuickReply
import net.smsdesk.ui.components.EmptyState
import net.smsdesk.ui.components.HeaderIcon
import net.smsdesk.ui.components.SubHeader
import net.smsdesk.ui.theme.AppTheme
import net.smsdesk.ui.theme.AppType
import net.smsdesk.ui.theme.Size
import net.smsdesk.ui.theme.Space
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import androidx.compose.foundation.clickable

class QuickRepliesViewModel : ViewModel() {
    val replies: StateFlow<List<QuickReply>> = Graph.db.quickReplies().observeAll().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    fun add(text: String) = viewModelScope.launch(Dispatchers.IO) { if (text.isNotBlank()) Graph.quickReplies.add(text) }
    fun update(id: Long, text: String) = viewModelScope.launch(Dispatchers.IO) { if (text.isNotBlank()) Graph.quickReplies.update(id, text) }
    fun remove(id: Long) = viewModelScope.launch(Dispatchers.IO) { Graph.quickReplies.remove(id) }
    fun reset() = viewModelScope.launch(Dispatchers.IO) { Graph.quickReplies.resetToDefaults() }
}

/** The editable list behind "More" on the quick reply strip. */
@Composable
fun QuickRepliesScreen(vm: QuickRepliesViewModel, onBack: () -> Unit) {
    val c = AppTheme.colors
    val replies by vm.replies.collectAsStateWithLifecycle()
    var draft by rememberSaveable { mutableStateOf("") }
    var editing by remember { mutableStateOf<QuickReply?>(null) }
    var menu by remember { mutableStateOf(false) }

    Scaffold(
        containerColor = c.bg,
        topBar = {
            SubHeader(stringResource(R.string.title_quick_replies_edit), onBack = onBack) {
                androidx.compose.foundation.layout.Box {
                    HeaderIcon(Icons.Default.MoreVert, stringResource(R.string.action_more)) { menu = true }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }, containerColor = c.bg, border = blackOutline()) {
                        DropdownMenuItem(text = { Text(stringResource(R.string.action_reset_defaults)) }, onClick = { menu = false; vm.reset() })
                    }
                }
            }
        },
        bottomBar = {
            Row(Modifier.fillMaxWidth().background(c.surfaceComposer).navigationBarsPadding().imePadding().padding(Space.sm), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = draft, onValueChange = { draft = it }, modifier = Modifier.weight(1f).heightIn(min = Size.composer),
                    placeholder = { Text(stringResource(R.string.hint_quick_reply), color = c.textMuted) }, singleLine = true,
                    textStyle = AppType.base.copy(color = c.text), shape = androidx.compose.foundation.shape.RoundedCornerShape(50),
                    colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = c.accent, unfocusedBorderColor = c.borderInput, cursorColor = c.accent, focusedTextColor = c.text, unfocusedTextColor = c.text),
                )
                Spacer(Modifier.width(Space.sm))
                TextButton(onClick = { vm.add(draft); draft = "" }, enabled = draft.isNotBlank()) { Text(stringResource(R.string.action_add), style = AppType.base, color = c.accent) }
            }
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).background(c.bg)) {
            if (replies.isEmpty()) {
                EmptyState(stringResource(R.string.empty_quick_replies), Modifier.fillMaxSize())
            } else {
                LazyColumn(Modifier.fillMaxSize()) {
                    items(replies, key = { it.id }) { r ->
                        Row(
                            Modifier.fillMaxWidth().clickable { editing = r }.padding(start = Size.gutter, end = Space.xs).heightIn(min = Size.settingsRow),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(r.text, style = AppType.base, color = c.text, modifier = Modifier.weight(1f))
                            IconButton(onClick = { vm.remove(r.id) }, modifier = Modifier.size(Size.touch)) {
                                Icon(Icons.Default.Delete, contentDescription = "${stringResource(R.string.action_delete)} ${r.text}", tint = c.iconMuted)
                            }
                        }
                        HorizontalDivider(color = c.border, thickness = 1.dp, modifier = Modifier.padding(start = Size.gutter))
                    }
                }
            }
        }
    }
    editing?.let { r ->
        var text by remember(r.id) { mutableStateOf(r.text) }
        AlertDialog(
            onDismissRequest = { editing = null }, containerColor = c.bg, modifier = Modifier.outlineIfBlack(AlertDialogDefaults.shape),
            text = { OutlinedTextField(value = text, onValueChange = { text = it }, singleLine = true, textStyle = AppType.base.copy(color = c.text), colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = c.accent, cursorColor = c.accent, focusedTextColor = c.text, unfocusedTextColor = c.text)) },
            confirmButton = { TextButton(onClick = { vm.update(r.id, text); editing = null }) { Text(stringResource(R.string.action_save), color = c.accent) } },
            dismissButton = { TextButton(onClick = { editing = null }) { Text(stringResource(R.string.action_cancel), color = c.accent) } },
        )
    }
}
