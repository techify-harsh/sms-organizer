package net.smsdesk.ui.lists

import androidx.compose.material3.AlertDialogDefaults
import net.smsdesk.ui.theme.outlineIfBlack
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import net.smsdesk.Graph
import net.smsdesk.R
import net.smsdesk.data.db.BinnedSms
import net.smsdesk.domain.RecycleBin
import net.smsdesk.ui.TimeText
import net.smsdesk.ui.components.EmptyState
import net.smsdesk.ui.components.HeaderIcon
import net.smsdesk.ui.components.SubHeader
import net.smsdesk.ui.inbox.ConfirmDialog
import net.smsdesk.ui.theme.AppTheme
import net.smsdesk.ui.theme.AppType
import net.smsdesk.ui.theme.Size
import net.smsdesk.ui.theme.Space
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class BinViewModel : ViewModel() {
    val rows: StateFlow<List<BinnedSms>> = Graph.db.bin().observeAll().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    fun restore(id: Long) = viewModelScope.launch(Dispatchers.IO) { Graph.recycleBin.restore(listOf(id)) }
    fun deleteForever(id: Long) = viewModelScope.launch(Dispatchers.IO) { Graph.recycleBin.deleteForever(listOf(id)) }
    fun empty() = viewModelScope.launch(Dispatchers.IO) { Graph.recycleBin.empty() }
}

/** Fix #5: deleted messages, newest deletion first, each with the days it has left. Tap one to restore or delete it for good. */
@Composable
fun BinScreen(vm: BinViewModel, onBack: () -> Unit) {
    val c = AppTheme.colors
    val rows by vm.rows.collectAsStateWithLifecycle()
    var picked by remember { mutableStateOf<BinnedSms?>(null) }
    var confirmEmpty by remember { mutableStateOf(false) }
    val now = System.currentTimeMillis()
    Scaffold(
        containerColor = c.bg,
        topBar = {
            SubHeader(stringResource(R.string.title_bin), onBack = onBack, actions = {
                if (rows.isNotEmpty()) HeaderIcon(Icons.Default.DeleteForever, stringResource(R.string.action_empty_bin)) { confirmEmpty = true }
            })
        },
    ) { padding ->
        if (rows.isEmpty()) {
            EmptyState(stringResource(R.string.empty_bin), Modifier.fillMaxSize().padding(padding))
            return@Scaffold
        }
        LazyColumn(Modifier.fillMaxSize().padding(padding).background(c.bg).testTag("bin-list")) {
            item { Text(stringResource(R.string.bin_hint), style = AppType.sm, color = c.textMuted, modifier = Modifier.padding(Size.gutter)) }
            items(rows, key = { it.id }) { r ->
                Column(
                    Modifier.fillMaxWidth().clickable { picked = r }.semantics(mergeDescendants = true) {}
                        .padding(horizontal = Size.gutter, vertical = Space.md),
                ) {
                    Row {
                        Text(r.displayName, style = AppType.base, color = c.text, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(TimeText.rowStamp(r.date), style = AppType.sm, color = c.textMuted)
                    }
                    Text(r.body, style = AppType.sm, color = c.textSecondary, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(stringResource(R.string.bin_days_left, RecycleBin.daysLeft(r.deletedAt, now)), style = AppType.sm, color = c.textMuted)
                }
                HorizontalDivider(color = c.border, thickness = Size.hairline)
            }
        }
    }
    picked?.let { r ->
        AlertDialog(
            onDismissRequest = { picked = null },
            containerColor = c.bg, modifier = Modifier.outlineIfBlack(AlertDialogDefaults.shape),
            title = { Text(r.displayName, style = AppType.md, color = c.text) },
            text = { Column(Modifier.verticalScroll(rememberScrollState())) { Text(r.body, style = AppType.base, color = c.text) } },
            confirmButton = { TextButton(onClick = { vm.restore(r.id); picked = null }) { Text(stringResource(R.string.action_restore), color = c.accent) } },
            dismissButton = { TextButton(onClick = { vm.deleteForever(r.id); picked = null }) { Text(stringResource(R.string.action_delete_forever), color = c.danger) } },
        )
    }
    if (confirmEmpty) {
        ConfirmDialog(
            stringResource(R.string.confirm_empty_bin, rows.size), stringResource(R.string.action_empty_bin),
            onConfirm = { vm.empty(); confirmEmpty = false }, onDismiss = { confirmEmpty = false },
        )
    }
}
