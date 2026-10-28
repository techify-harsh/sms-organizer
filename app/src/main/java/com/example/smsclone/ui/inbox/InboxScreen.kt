package com.example.smsclone.ui.inbox

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import com.example.smsclone.data.settings.SwipeAction
import com.example.smsclone.ui.settings.swipeLabel
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DriveFileMove
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.smsclone.R
import com.example.smsclone.data.db.Category
import com.example.smsclone.ui.AppState
import com.example.smsclone.ui.TimeText
import com.example.smsclone.data.settings.Settings
import com.example.smsclone.notify.NotificationHealth
import androidx.compose.ui.platform.LocalContext
import com.example.smsclone.ui.components.Banner
import com.example.smsclone.ui.components.CategoryChipRow
import com.example.smsclone.ui.components.ClassicCategoryBar
import com.example.smsclone.ui.components.ClassicHomeHeader
import com.example.smsclone.ui.components.ChipItem
import com.example.smsclone.ui.components.EmptyState
import com.example.smsclone.ui.components.HeaderIcon
import com.example.smsclone.ui.components.HomeHeader
import com.example.smsclone.ui.components.MessageHitRow
import com.example.smsclone.ui.components.MoveToSheet
import com.example.smsclone.ui.components.SelectableThreadRow
import com.example.smsclone.ui.components.SelectionHeader
import com.example.smsclone.ui.reminders.RemindersTab
import com.example.smsclone.ui.reminders.RemindersViewModel
import com.example.smsclone.ui.theme.AppTheme
import com.example.smsclone.ui.theme.AppType

@Composable
fun InboxScreen(
    vm: InboxViewModel,
    appState: AppState,
    startOnReminders: Boolean = false,
    onNewReminder: () -> Unit = {},
    onOpenThread: (String) -> Unit,
    onCompose: () -> Unit,
    onOpenSearch: () -> Unit,
    onOpenArchive: () -> Unit,
    onOpenBlocked: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenDesign: () -> Unit,
    onRequestDefault: () -> Unit,
    onOpenNotificationSettings: () -> Unit,
    onOpenPhoneGuide: () -> Unit = {},
    onOpenBin: () -> Unit = {},
    onOpenFinanceAccount: (String) -> Unit = {},
    startOnFinance: Boolean = false,
) {
    val c = AppTheme.colors
    val category by vm.category.collectAsStateWithLifecycle()
    val rows by vm.rows.collectAsStateWithLifecycle()
    val starred by vm.starred.collectAsStateWithLifecycle()
    val unread by vm.unreadByCategory.collectAsStateWithLifecycle()
    val unreadOnly by vm.unreadOnly.collectAsStateWithLifecycle()
    val missed by vm.missedAlert.collectAsStateWithLifecycle()
    val simFilter by vm.simFilter.collectAsStateWithLifecycle()
    val inboxContext = LocalContext.current
    val sims = androidx.compose.runtime.remember { com.example.smsclone.domain.Sims.active(inboxContext) }
    var pickingSim by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    val selected by vm.selected.collectAsStateWithLifecycle()
    val prefs by vm.prefs.collectAsStateWithLifecycle()
    val classic = prefs.classicLayout
    var swipeMoveFamily by remember { mutableStateOf<String?>(null) }
    var swipeDeleteFamily by remember { mutableStateOf<String?>(null) }
    var menuOpen by remember { mutableStateOf(false) }
    var selMenuOpen by remember { mutableStateOf(false) }
    var bottomTab by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(if (startOnReminders) 1 else if (startOnFinance) 2 else 0) }
    var moveSheet by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var confirmBlock by remember { mutableStateOf(false) }
    val selecting = selected.isNotEmpty()

    BackHandler(enabled = selecting) { vm.clearSelection() }

    val chips = listOf(
        ChipItem(Category.PERSONAL, stringResource(R.string.tab_personal), (unread[Category.PERSONAL] ?: 0) > 0),
        ChipItem(Category.FINANCE, stringResource(R.string.tab_finance), (unread[Category.FINANCE] ?: 0) > 0),
        ChipItem(Category.TRANSACTIONS, stringResource(R.string.tab_transactions), (unread[Category.TRANSACTIONS] ?: 0) > 0),
        ChipItem(Category.PROMOTIONS, stringResource(R.string.tab_promotions), (unread[Category.PROMOTIONS] ?: 0) > 0),
        ChipItem(TAB_STARRED, stringResource(R.string.tab_starred)),
    )

    Scaffold(
        containerColor = c.bg,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        floatingActionButton = {
            if (bottomTab == 0 && !selecting) {
                FloatingActionButton(onClick = onCompose, containerColor = c.accent, contentColor = c.onAccent) {
                    Icon(Icons.Default.Edit, contentDescription = stringResource(R.string.action_new_message))
                }
            } else if (bottomTab == 1) {
                FloatingActionButton(onClick = onNewReminder, containerColor = c.accent, contentColor = c.onAccent) {
                    Icon(Icons.Default.Add, contentDescription = stringResource(R.string.reminders_fab))
                }
            }
        },
        bottomBar = {
            if (!selecting && classic) {
                if (bottomTab == 0) ClassicCategoryBar(chips, selected = category, onSelect = { vm.select(it) })
            } else if (!selecting) {
                NavigationBar(containerColor = c.surfaceBar) {
                    listOf(R.string.title_messages, R.string.title_reminders, R.string.title_finance).forEachIndexed { i, label ->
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
            }
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).background(c.bg)) {
            val tabTitles = listOf(stringResource(R.string.title_messages), stringResource(R.string.title_reminders), stringResource(R.string.title_finance))
            if (bottomTab == 1) {
                val rvm: RemindersViewModel = viewModel()
                if (classic) ClassicHomeHeader(stringResource(R.string.app_name), tabTitles, bottomTab, onSelectTab = { bottomTab = it })
                RemindersTab(rvm, onOpenThread = onOpenThread, onOpenSettings = onOpenSettings, showHeader = !classic)
                return@Column
            }
            if (bottomTab == 2) {
                val fvm: com.example.smsclone.ui.finance.FinanceViewModel = viewModel()
                if (classic) ClassicHomeHeader(stringResource(R.string.app_name), tabTitles, bottomTab, onSelectTab = { bottomTab = it })
                com.example.smsclone.ui.finance.FinanceTab(fvm, onOpenAccount = onOpenFinanceAccount, onOpenSettings = onOpenSettings, showHeader = !classic)
                return@Column
            }

            if (selecting) {
                SelectionHeader(count = selected.size, onClose = { vm.clearSelection() }) {
                    val anyUnpinned = vm.selectedRows().any { !it.pinned }
                    HeaderIcon(Icons.Default.PushPin, stringResource(if (anyUnpinned) R.string.action_pin else R.string.action_unpin)) { vm.pinSelected() }
                    HeaderIcon(Icons.Default.SelectAll, stringResource(R.string.action_select_all)) { vm.selectAll() }
                    HeaderIcon(Icons.Default.DriveFileMove, stringResource(R.string.action_move_to)) { moveSheet = true }
                    HeaderIcon(Icons.Default.Delete, stringResource(R.string.action_delete)) { confirmDelete = true }
                    Box {
                        HeaderIcon(Icons.Default.MoreVert, stringResource(R.string.action_more)) { selMenuOpen = true }
                        DropdownMenu(expanded = selMenuOpen, onDismissRequest = { selMenuOpen = false }) {
                            val anyUnmuted = vm.selectedRows().any { !it.muted }
                            DropdownMenuItem(text = { Text(stringResource(if (anyUnmuted) R.string.action_mute else R.string.action_unmute)) }, onClick = { selMenuOpen = false; vm.muteSelected() })
                            DropdownMenuItem(text = { Text(stringResource(R.string.action_block)) }, onClick = { selMenuOpen = false; confirmBlock = true })
                            DropdownMenuItem(text = { Text(stringResource(R.string.action_archive)) }, onClick = { selMenuOpen = false; vm.archiveSelected() })
                            DropdownMenuItem(text = { Text(stringResource(R.string.action_mark_unread)) }, onClick = { selMenuOpen = false; vm.markUnreadSelected() })
                        }
                    }
                }
            } else {
                val headerTint = if (classic) c.onAccent else null
                val headerActions: @Composable () -> Unit = {
                    HeaderIcon(Icons.Default.Search, stringResource(R.string.action_search), tint = headerTint, onClick = onOpenSearch)
                    Box {
                        HeaderIcon(Icons.Default.MoreVert, stringResource(R.string.action_more), tint = headerTint) { menuOpen = true }
                        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.menu_unread_only)) },
                                trailingIcon = { if (unreadOnly) Icon(Icons.Default.Check, contentDescription = "on", tint = c.accent) },
                                onClick = { menuOpen = false; vm.setUnreadOnly(!unreadOnly) },
                            )
                            DropdownMenuItem(text = { Text(stringResource(R.string.menu_mark_all_read)) }, onClick = { menuOpen = false; vm.markAllRead() })
                            DropdownMenuItem(text = { Text(stringResource(R.string.menu_archive)) }, onClick = { menuOpen = false; onOpenArchive() })
                            DropdownMenuItem(text = { Text(stringResource(R.string.menu_blocked)) }, onClick = { menuOpen = false; onOpenBlocked() })
                            DropdownMenuItem(text = { Text(stringResource(R.string.menu_bin)) }, onClick = { menuOpen = false; onOpenBin() })
                            if (sims.size >= 2) DropdownMenuItem(text = { Text(stringResource(R.string.menu_sim_filter)) }, onClick = { menuOpen = false; pickingSim = true })
                            DropdownMenuItem(text = { Text(stringResource(R.string.menu_settings)) }, onClick = { menuOpen = false; onOpenSettings() })
                            DropdownMenuItem(text = { Text(stringResource(R.string.menu_design_preview)) }, onClick = { menuOpen = false; onOpenDesign() })
                        }
                    }
                }
                // S29: Classic swaps only the chrome; the menu, banners and list are the same.
                if (classic) {
                    ClassicHomeHeader(stringResource(R.string.app_name), tabTitles, bottomTab, onSelectTab = { bottomTab = it }) { headerActions() }
                } else {
                    HomeHeader(stringResource(R.string.title_messages)) { headerActions() }
                }
                if (!appState.isDefaultSmsApp) {
                    Banner(stringResource(R.string.banner_not_default), stringResource(R.string.action_fix), danger = true, onAction = onRequestDefault)
                } else if (!appState.notificationsEnabled) {
                    Banner(stringResource(R.string.banner_notifications_off), stringResource(R.string.action_fix), onAction = onOpenNotificationSettings)
                } else if (missed != null) {
                    MissedAlertBanner(missed!!, onOpenPhoneGuide, onDismiss = vm::dismissMissedAlert)
                }
                com.example.smsclone.domain.Sims.numberFor(sims, simFilter)?.let { n ->
                    Banner(stringResource(R.string.sim_filter_on, n), stringResource(R.string.sim_show_all), onAction = { vm.simFilter.value = -1 })
                }
                val unreadHere = unread[category] ?: 0
                if (!classic) {
                    CategoryChipRow(chips, selected = category, onSelect = { vm.select(it) })
                } else if (unreadHere > 0 && !unreadOnly) {
                    val label = chips.firstOrNull { it.key == category }?.label.orEmpty()
                    Banner(stringResource(R.string.classic_unread, unreadHere, label), stringResource(R.string.classic_unread_only), onAction = { vm.setUnreadOnly(true) })
                }
            }

            if (category == TAB_STARRED) {
                if (starred.isEmpty()) {
                    EmptyState(stringResource(R.string.empty_starred), Modifier.fillMaxSize())
                } else {
                    LazyColumn(Modifier.fillMaxSize()) {
                        items(starred, key = { it.smsId }) { hit ->
                            MessageHitRow(
                                name = hit.displayName, family = hit.senderFamily, body = hit.body,
                                stamp = TimeText.rowStamp(hit.receivedAt), outgoing = hit.direction == "out",
                                onClick = { onOpenThread(hit.senderFamily) },
                            )
                        }
                        item { Box(Modifier.fillMaxWidth().padding(bottom = 88.dp)) }
                    }
                }
                return@Column
            }

            val emptyText = when {
                unreadOnly -> R.string.empty_unread
                category == Category.PERSONAL -> R.string.empty_personal
                category == Category.FINANCE -> R.string.empty_finance
                category == Category.TRANSACTIONS -> R.string.empty_transactions
                else -> R.string.empty_promotions
            }
            // S11: either the whole list swipes between tabs, or each row swipes for an action.
            val tabOrder = listOf(Category.PERSONAL, Category.FINANCE, Category.TRANSACTIONS, Category.PROMOTIONS, TAB_STARRED)
            val threshold = with(LocalDensity.current) { 96.dp.toPx() }
            val tabSwipe = if (prefs.changeTabsOnSwipe && !selecting) Modifier.pointerInput(category) {
                var total = 0f
                detectHorizontalDragGestures(
                    onDragStart = { total = 0f },
                    onDragEnd = {
                        val i = tabOrder.indexOf(category)
                        if (total < -threshold && i < tabOrder.lastIndex) vm.select(tabOrder[i + 1])
                        if (total > threshold && i > 0) vm.select(tabOrder[i - 1])
                    },
                    onHorizontalDrag = { _, dx -> total += dx },
                )
            } else Modifier
            // A keyed LazyColumn keeps the old first row in view when a pinned or brand-new chat lands above it;
            // when the user is at the top, follow the new first row.
            val listState = androidx.compose.foundation.lazy.rememberLazyListState()
            // BUG-008. A keyed LazyColumn keeps the old first row in view when rows land above it (a pin, a new chat,
            // one back from Archived). Follow the top from the list's own layout, not from composition keys: the
            // list measures every version of the data, while this screen can skip a short-lived one (archived, then
            // back a moment later) and see "same first row" while the list has re-anchored below it.
            // Only the user's own scrolling decides whether to follow; a re-anchor moves the index with no scroll.
            var followTop by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(true) }
            androidx.compose.runtime.LaunchedEffect(listState) {
                var wasScrolling = false
                androidx.compose.runtime.snapshotFlow { listState.isScrollInProgress to listState.firstVisibleItemIndex }
                    .collect { (scrolling, index) ->
                        when {
                            scrolling -> wasScrolling = true
                            wasScrolling -> { wasScrolling = false; followTop = index == 0 }
                            // The re-anchor is seen from inside the measure pass; requestScrollToItem is the call that
                            // is safe there (scrollToItem throws), and it lands on the next remeasure.
                            followTop && index != 0 -> listState.requestScrollToItem(0)
                        }
                    }
            }
            if (rows.isEmpty()) {
                EmptyState(stringResource(emptyText), Modifier.fillMaxSize().then(tabSwipe))
            } else {
                LazyColumn(state = listState, modifier = Modifier.fillMaxSize().then(tabSwipe).testTag("inbox-list")) {
                    items(rows, key = { it.family }) { row ->
                        val rowContent: @Composable () -> Unit = {
                            SelectableThreadRow(
                                name = row.displayName,
                                family = row.family,
                                snippet = row.snippet,
                                stamp = TimeText.rowStamp(row.lastMessageAt),
                                unread = row.unread,
                                pinned = row.pinned,
                                muted = row.muted,
                                selected = row.family in selected,
                                selectionMode = selecting,
                                onClick = { if (selecting) vm.toggle(row.family) else onOpenThread(row.family) },
                                onLongClick = { vm.toggle(row.family) },
                            )
                        }
                        if (prefs.changeTabsOnSwipe || selecting) {
                            rowContent()
                        } else {
                            SwipeRow(
                                leftAction = prefs.swipeLeft, rightAction = prefs.swipeRight,
                                onAction = { action ->
                                    when (action) {
                                        SwipeAction.MOVE_TO -> swipeMoveFamily = row.family
                                        SwipeAction.DELETE -> swipeDeleteFamily = row.family
                                        else -> vm.swipe(row.family, action)
                                    }
                                },
                                content = rowContent,
                            )
                        }
                    }
                    item { Box(Modifier.fillMaxWidth().padding(bottom = 88.dp)) }
                }
            }
        }
    }

    swipeMoveFamily?.let { family ->
        MoveToSheet(count = 1, currentCategory = category, onDismiss = { swipeMoveFamily = null }, onMove = { cat, future -> swipeMoveFamily = null; vm.moveFamily(family, cat, future) })
    }
    swipeDeleteFamily?.let { family ->
        ConfirmDialog(
            text = stringResource(R.string.confirm_delete_threads).format(1),
            confirmLabel = stringResource(R.string.action_delete),
            onConfirm = { swipeDeleteFamily = null; vm.deleteFamily(family) },
            onDismiss = { swipeDeleteFamily = null },
        )
    }
    if (moveSheet) {
        MoveToSheet(
            count = selected.size,
            currentCategory = category,
            onDismiss = { moveSheet = false },
            onMove = { cat, future -> moveSheet = false; vm.moveSelected(cat, future) },
        )
    }
    if (confirmDelete) {
        ConfirmDialog(
            text = stringResource(R.string.confirm_delete_threads).format(selected.size),
            confirmLabel = stringResource(R.string.action_delete),
            onConfirm = { confirmDelete = false; vm.deleteSelected() },
            onDismiss = { confirmDelete = false },
        )
    }
    if (confirmBlock) {
        ConfirmDialog(
            text = stringResource(R.string.confirm_block),
            confirmLabel = stringResource(R.string.action_block),
            onConfirm = { confirmBlock = false; vm.blockSelected() },
            onDismiss = { confirmBlock = false },
        )
    }
    if (pickingSim) {
        val all = stringResource(R.string.sim_all)
        val options = listOf("-1" to all) + sims.map { it.subId.toString() to listOf(stringResource(R.string.sim_label, it.slot + 1), it.carrier).filter { s -> s.isNotBlank() }.joinToString(" · ") }
        com.example.smsclone.ui.settings.ChoiceDialog(
            stringResource(R.string.menu_sim_filter), options, simFilter.toString(),
            onPick = { vm.simFilter.value = it.toInt(); pickingSim = false }, onDismiss = { pickingSim = false },
        )
    }
}

@Composable
fun ConfirmDialog(text: String, confirmLabel: String, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    val c = AppTheme.colors
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = c.bg,
        text = { Text(text, style = AppType.base, color = c.text) },
        confirmButton = { TextButton(onClick = onConfirm) { Text(confirmLabel, color = c.danger, style = AppType.base) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel), color = c.accent, style = AppType.base) } },
    )
}


/** A row that reveals the configured action label behind it and snaps back after firing it. */
@Composable
private fun SwipeRow(leftAction: String, rightAction: String, onAction: (String) -> Unit, content: @Composable () -> Unit) {
    val c = AppTheme.colors
    val state = rememberSwipeToDismissBoxState(
        confirmValueChange = { value ->
            when (value) {
                SwipeToDismissBoxValue.EndToStart -> if (leftAction != SwipeAction.NONE) onAction(leftAction)
                SwipeToDismissBoxValue.StartToEnd -> if (rightAction != SwipeAction.NONE) onAction(rightAction)
                else -> Unit
            }
            false
        },
    )
    SwipeToDismissBox(
        state = state,
        enableDismissFromStartToEnd = rightAction != SwipeAction.NONE,
        enableDismissFromEndToStart = leftAction != SwipeAction.NONE,
        backgroundContent = {
            val toLeft = state.dismissDirection == SwipeToDismissBoxValue.EndToStart
            val label = swipeLabel(if (toLeft) leftAction else rightAction)
            Box(
                Modifier.fillMaxSize().background(c.surfaceTint).padding(horizontal = androidx.compose.ui.unit.Dp(24f)),
                contentAlignment = if (toLeft) androidx.compose.ui.Alignment.CenterEnd else androidx.compose.ui.Alignment.CenterStart,
            ) { Text(label, style = AppType.base, color = c.accent) }
        },
        // The row must be opaque, or the action label behind it shows through at rest.
        content = { Box(Modifier.fillMaxWidth().background(c.bg)) { content() } },
    )
}

/** Fix #1: names the message that came in silently and the switch to blame, with a way to that switch. */
@Composable
private fun MissedAlertBanner(missed: Settings.MissedAlert, onOpenPhoneGuide: () -> Unit, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val problem = NotificationHealth.parse(missed.problem) ?: return
    val text = stringResource(R.string.health_missed, missed.from, TimeText.clock(missed.at), NotificationHealth.reason(context, problem, missed.channel))
    val fix = NotificationHealth.fixIntent(context, problem, missed.channel)
    Banner(
        text,
        stringResource(if (fix == null) R.string.action_show_me else R.string.action_fix),
        danger = true,
        secondaryLabel = stringResource(R.string.action_dismiss),
        onSecondary = onDismiss,
        onAction = { if (fix == null) onOpenPhoneGuide() else NotificationHealth.open(context, fix) },
    )
}
