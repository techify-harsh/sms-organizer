package com.example.smsclone.ui.inbox

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.smsclone.R
import com.example.smsclone.data.db.Category
import com.example.smsclone.ui.AppState
import com.example.smsclone.ui.TimeText
import com.example.smsclone.ui.components.Banner
import com.example.smsclone.ui.components.CategoryChipRow
import com.example.smsclone.ui.components.ChipItem
import com.example.smsclone.ui.components.EmptyState
import com.example.smsclone.ui.components.HeaderIcon
import com.example.smsclone.ui.components.HomeHeader
import com.example.smsclone.ui.components.ThreadRow
import com.example.smsclone.ui.theme.AppTheme
import com.example.smsclone.ui.theme.AppType

private const val TAB_STARRED = "starred"

@Composable
fun InboxScreen(
    vm: InboxViewModel,
    appState: AppState,
    onOpenThread: (String) -> Unit,
    onCompose: () -> Unit,
    onOpenDesign: () -> Unit,
    onRequestDefault: () -> Unit,
    onOpenNotificationSettings: () -> Unit,
) {
    val c = AppTheme.colors
    val category by vm.category.collectAsStateWithLifecycle()
    val rows by vm.rows.collectAsStateWithLifecycle()
    val unread by vm.unreadByCategory.collectAsStateWithLifecycle()
    var menuOpen by remember { mutableStateOf(false) }
    var bottomTab by remember { mutableStateOf(0) }

    val chips = listOf(
        ChipItem(Category.PERSONAL, stringResource(R.string.tab_personal), (unread[Category.PERSONAL] ?: 0) > 0),
        ChipItem(Category.TRANSACTIONS, stringResource(R.string.tab_transactions), (unread[Category.TRANSACTIONS] ?: 0) > 0),
        ChipItem(Category.PROMOTIONS, stringResource(R.string.tab_promotions), (unread[Category.PROMOTIONS] ?: 0) > 0),
        ChipItem(TAB_STARRED, stringResource(R.string.tab_starred)),
    )

    Scaffold(
        containerColor = c.bg,
        contentWindowInsets = androidx.compose.foundation.layout.WindowInsets(0, 0, 0, 0),
        floatingActionButton = {
            if (bottomTab == 0) {
                FloatingActionButton(onClick = onCompose, containerColor = c.accent, contentColor = c.onAccent) {
                    Icon(Icons.Default.Edit, contentDescription = stringResource(R.string.action_new_message))
                }
            }
        },
        bottomBar = {
            NavigationBar(containerColor = c.surfaceBar) {
                listOf(R.string.title_messages, R.string.title_reminders).forEachIndexed { i, label ->
                    NavigationBarItem(
                        selected = bottomTab == i,
                        onClick = { bottomTab = i },
                        icon = {},
                        label = { Text(stringResource(label), style = AppType.base) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedTextColor = c.accent, unselectedTextColor = c.textSecondary,
                            indicatorColor = c.surfaceBar,
                        ),
                    )
                }
            }
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).background(c.bg)) {
            if (bottomTab == 1) {
                HomeHeader(stringResource(R.string.title_reminders))
                EmptyState(stringResource(R.string.empty_reminders), Modifier.fillMaxSize())
                return@Column
            }
            HomeHeader(stringResource(R.string.title_messages)) {
                HeaderIcon(Icons.Default.Search, stringResource(R.string.action_search)) { /* milestone 2 */ }
                Box {
                    HeaderIcon(Icons.Default.MoreVert, stringResource(R.string.action_more)) { menuOpen = true }
                    DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                        DropdownMenuItem(text = { Text(stringResource(R.string.menu_mark_all_read)) }, onClick = { menuOpen = false; vm.markAllRead() })
                        DropdownMenuItem(text = { Text(stringResource(R.string.menu_design_preview)) }, onClick = { menuOpen = false; onOpenDesign() })
                    }
                }
            }
            if (!appState.isDefaultSmsApp) {
                Banner(stringResource(R.string.banner_not_default), stringResource(R.string.action_fix), danger = true, onAction = onRequestDefault)
            } else if (!appState.notificationsEnabled) {
                Banner(stringResource(R.string.banner_notifications_off), stringResource(R.string.action_fix), onAction = onOpenNotificationSettings)
            }
            CategoryChipRow(chips, selected = category, onSelect = { if (it != TAB_STARRED) vm.select(it) })

            val emptyText = when (category) {
                Category.PERSONAL -> R.string.empty_personal
                Category.TRANSACTIONS -> R.string.empty_transactions
                else -> R.string.empty_promotions
            }
            if (rows.isEmpty()) {
                EmptyState(stringResource(emptyText), Modifier.fillMaxSize())
            } else {
                LazyColumn(Modifier.fillMaxSize()) {
                    items(rows, key = { it.family }) { row ->
                        ThreadRow(
                            name = row.displayName,
                            family = row.family,
                            snippet = row.snippet,
                            stamp = TimeText.rowStamp(row.lastMessageAt),
                            unread = row.unread,
                            pinned = row.pinned,
                            onClick = { onOpenThread(row.family) },
                        )
                    }
                    item { Box(Modifier.fillMaxWidth().padding(bottom = 88.dp)) }
                }
            }
        }
    }
}
