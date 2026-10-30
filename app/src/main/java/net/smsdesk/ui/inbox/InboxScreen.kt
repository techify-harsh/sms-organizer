package net.smsdesk.ui.inbox

import androidx.compose.material3.AlertDialogDefaults
import net.smsdesk.ui.theme.outlineIfBlack
import net.smsdesk.ui.theme.blackOutline
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.MarkEmailRead
import androidx.compose.material.icons.filled.MarkEmailUnread
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.ripple
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.changedToUp
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalHapticFeedback
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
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
import net.smsdesk.data.settings.SwipeAction
import net.smsdesk.ui.settings.swipeLabel
import net.smsdesk.ui.settings.RestoreProgressView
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
import net.smsdesk.R
import net.smsdesk.data.db.Category
import net.smsdesk.ui.AppState
import net.smsdesk.ui.TimeText
import net.smsdesk.data.settings.Settings
import net.smsdesk.notify.NotificationHealth
import androidx.compose.ui.platform.LocalContext
import net.smsdesk.ui.components.Banner
import net.smsdesk.ui.components.CategoryChipRow
import net.smsdesk.ui.components.ClassicCategoryBar
import net.smsdesk.ui.components.ClassicHomeHeader
import net.smsdesk.ui.components.ChipItem
import net.smsdesk.ui.components.EmptyState
import net.smsdesk.ui.components.HeaderIcon
import net.smsdesk.ui.components.HomeHeader
import net.smsdesk.ui.components.MessageHitRow
import net.smsdesk.ui.components.MoveToSheet
import net.smsdesk.ui.components.SelectableThreadRow
import net.smsdesk.ui.components.SelectionHeader
import net.smsdesk.ui.reminders.RemindersTab
import net.smsdesk.ui.reminders.RemindersViewModel
import net.smsdesk.ui.theme.AppTheme
import net.smsdesk.ui.theme.Space
import net.smsdesk.ui.theme.topLineIfBlack
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.foundation.shape.RoundedCornerShape
import net.smsdesk.ui.theme.AppType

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
    val sims = androidx.compose.runtime.remember { net.smsdesk.domain.Sims.active(inboxContext) }
    var pickingSim by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    val selected by vm.selected.collectAsStateWithLifecycle()
    val prefs by vm.prefs.collectAsStateWithLifecycle()
    val classic = prefs.classicLayout
    var swipeMoveFamily by remember { mutableStateOf<String?>(null) }
    var swipeDeleteFamily by remember { mutableStateOf<String?>(null) }
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val archivedText = stringResource(R.string.swipe_archived)
    val deletedText = stringResource(R.string.swipe_deleted)
    val undoText = stringResource(R.string.action_undo)
    fun offerUndo(text: String, undo: () -> Unit) = scope.launch {
        snackbar.currentSnackbarData?.dismiss()
        if (snackbar.showSnackbar(text, undoText, duration = SnackbarDuration.Short) == SnackbarResult.ActionPerformed) undo()
    }
    fun swipeDelete(family: String) = vm.deleteFamily(family) { ids -> if (ids.isNotEmpty()) offerUndo(deletedText) { vm.undoDelete(ids) } }
    /** S11: runs a row swipe. Returns true when the row leaves the list, so it can stay slid out. */
    fun onSwipe(family: String, action: String): Boolean = when (action) {
        SwipeAction.MOVE_TO -> { swipeMoveFamily = family; false }
        SwipeAction.DELETE -> if (prefs.confirmSwipeDelete) { swipeDeleteFamily = family; false } else { swipeDelete(family); true }
        SwipeAction.ARCHIVE -> { vm.swipe(family, action); offerUndo(archivedText) { vm.unarchive(family) }; true }
        else -> { vm.swipe(family, action); false }
    }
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
        snackbarHost = {
            SnackbarHost(snackbar) { data ->
                Snackbar(data, containerColor = c.text, contentColor = c.bg, actionColor = c.bg)
            }
        },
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
                NavigationBar(containerColor = c.surfaceBar, modifier = Modifier.topLineIfBlack()) {
                    listOf(R.string.title_messages, R.string.title_reminders, R.string.title_finance).forEachIndexed { i, label ->
                        NavigationBarItem(
                            selected = bottomTab == i,
                            onClick = { bottomTab = i },
                            icon = {},
                            // Complete black: the chosen section is a white pill with bold black text, not only a colour.
                            label = { BottomLabel(stringResource(label), bottomTab == i) },
                            colors = NavigationBarItemDefaults.colors(
                                selectedTextColor = if (c.outlined) c.onAccent else c.accentLink, unselectedTextColor = c.textSecondary,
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
                RemindersTab(rvm, onOpenThread = onOpenThread, onOpenSettings = onOpenSettings, showHeader = !classic, offerUndo = { text, undo -> offerUndo(text, undo) })
                return@Column
            }
            if (bottomTab == 2) {
                val fvm: net.smsdesk.ui.finance.FinanceViewModel = viewModel()
                if (classic) ClassicHomeHeader(stringResource(R.string.app_name), tabTitles, bottomTab, onSelectTab = { bottomTab = it })
                net.smsdesk.ui.finance.FinanceTab(fvm, onOpenAccount = onOpenFinanceAccount, onOpenSettings = onOpenSettings, showHeader = !classic)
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
                        DropdownMenu(expanded = selMenuOpen, onDismissRequest = { selMenuOpen = false }, containerColor = c.bg, border = blackOutline()) {
                            val anyUnmuted = vm.selectedRows().any { !it.muted }
                            DropdownMenuItem(text = { Text(stringResource(if (anyUnmuted) R.string.action_mute else R.string.action_unmute)) }, onClick = { selMenuOpen = false; vm.muteSelected() })
                            DropdownMenuItem(text = { Text(stringResource(R.string.action_block)) }, onClick = { selMenuOpen = false; confirmBlock = true })
                            DropdownMenuItem(text = { Text(stringResource(R.string.action_archive)) }, onClick = { selMenuOpen = false; vm.archiveSelected() })
                            DropdownMenuItem(text = { Text(stringResource(R.string.action_mark_unread)) }, onClick = { selMenuOpen = false; vm.markUnreadSelected() })
                        }
                    }
                }
            } else {
                val headerTint = if (classic && !c.outlined) c.onAccent else null
                val headerActions: @Composable () -> Unit = {
                    HeaderIcon(Icons.Default.Search, stringResource(R.string.action_search), tint = headerTint, onClick = onOpenSearch)
                    Box {
                        HeaderIcon(Icons.Default.MoreVert, stringResource(R.string.action_more), tint = headerTint) { menuOpen = true }
                        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }, containerColor = c.bg, border = blackOutline()) {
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
                // A restore still running (it may have been skipped past on the first-run screen): rows appear as it goes.
                net.smsdesk.Graph.backup.progress.collectAsStateWithLifecycle().value?.takeIf { it.running }?.let {
                    RestoreProgressView(it, Modifier.background(c.surfaceTint).padding(horizontal = 16.dp, vertical = 8.dp))
                }
                net.smsdesk.domain.Sims.numberFor(sims, simFilter)?.let { n ->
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
                                muted = row.muted, lastMessageAt = row.lastMessageAt,
                                selected = row.family in selected,
                                selectionMode = selecting,
                                onClick = { if (selecting) vm.toggle(row.family) else onOpenThread(row.family) },
                                onLongClick = { vm.toggle(row.family) },
                            )
                        }
                        when {
                            selecting -> rowContent()
                            // Tab swipe owns the quick sideways drag, so a row only slides after a hold.
                            prefs.changeTabsOnSwipe -> HoldSwipeRow(
                                leftAction = prefs.swipeLeft, rightAction = prefs.swipeRight,
                                onClick = { onOpenThread(row.family) },
                                onLongClick = { vm.toggle(row.family) },
                                onAction = { action -> onSwipe(row.family, action) },
                            ) {
                                SelectableThreadRow(
                                    name = row.displayName, family = row.family, snippet = row.snippet,
                                    stamp = TimeText.rowStamp(row.lastMessageAt), unread = row.unread, pinned = row.pinned, muted = row.muted, lastMessageAt = row.lastMessageAt,
                                    onClick = { onOpenThread(row.family) }, onLongClick = { vm.toggle(row.family) },
                                    handleTouches = false,
                                )
                            }
                            else -> SwipeRow(
                                leftAction = prefs.swipeLeft, rightAction = prefs.swipeRight,
                                onAction = { action -> onSwipe(row.family, action) },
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
            onConfirm = { swipeDeleteFamily = null; swipeDelete(family) },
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
        net.smsdesk.ui.settings.ChoiceDialog(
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
        containerColor = c.bg, modifier = Modifier.outlineIfBlack(AlertDialogDefaults.shape),
        text = { Text(text, style = AppType.base, color = c.text) },
        confirmButton = { TextButton(onClick = onConfirm) { Text(confirmLabel, color = c.danger, style = AppType.base) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel), color = c.accent, style = AppType.base) } },
    )
}


/** A row that slides at once (tab swipe off) over the action's colour and icon, and snaps back after firing it. */
@Composable
private fun SwipeRow(leftAction: String, rightAction: String, onAction: (String) -> Boolean, content: @Composable () -> Unit) {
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
        positionalThreshold = { it * SWIPE_FIRE_FRACTION },
    )
    SwipeToDismissBox(
        state = state,
        enableDismissFromStartToEnd = rightAction != SwipeAction.NONE,
        enableDismissFromEndToStart = leftAction != SwipeAction.NONE,
        backgroundContent = {
            val dir = state.dismissDirection
            if (dir == SwipeToDismissBoxValue.EndToStart) SwipeBackground(leftAction, toLeft = true, Modifier.fillMaxSize())
            else if (dir == SwipeToDismissBoxValue.StartToEnd) SwipeBackground(rightAction, toLeft = false, Modifier.fillMaxSize())
        },
        // The row must be opaque, or the action behind it shows through at rest.
        content = { Box(Modifier.fillMaxWidth().background(c.bg)) { content() } },
    )
}

private const val SWIPE_FIRE_FRACTION = 0.4f
private const val HOLD_TO_SWIPE_MS = 2_000L
/** How much narrower an armed row gets: about 50dp a side on a phone, room for the action icons. */
private const val ARMED_SHRINK = 0.24f
/** After the long-press point a real finger drifts; this many touch slops are allowed before the hold is lost. */
private const val HOLD_DRIFT_SLOPS = 2f

/**
 * S11 with tab swipe on: a quick sideways drag still changes the tab, so a row only slides after it is held still
 * for [HOLD_TO_SWIPE_MS] (a buzz, and the row shrinks into a card with both actions at its sides). A shorter hold
 * selects, on release, so the hold can go on.
 * [onAction] returns true when the row leaves the list; it then stays slid out instead of springing back.
 */
@Composable
private fun HoldSwipeRow(
    leftAction: String,
    rightAction: String,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onAction: (String) -> Boolean,
    content: @Composable () -> Unit,
) {
    val c = AppTheme.colors
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val click by rememberUpdatedState(onClick)
    val longClick by rememberUpdatedState(onLongClick)
    val action by rememberUpdatedState(onAction)
    val interactions = remember { MutableInteractionSource() }
    var drag by remember { mutableFloatStateOf(0f) }
    var armed by remember { mutableStateOf(false) }
    // Armed and not yet moved: the row shrinks into a card with both actions showing at its sides. The buzz alone is
    // not enough (Harsh's phone has touch vibration off) and a tint is all but invisible on the dark themes.
    val lift by animateFloatAsState(if (armed && drag == 0f) 1f else 0f, tween(150), label = "armed")
    Box(
        Modifier
            .fillMaxWidth()
            .indication(interactions, ripple())
            .pointerInput(leftAction, rightAction) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val press = PressInteraction.Press(down.position)
                    interactions.tryEmit(press)
                    val longMs = viewConfiguration.longPressTimeoutMillis
                    var now = down.uptimeMillis
                    var stage = 0 // 0 tap, 1 select on release, 2 armed to slide
                    var up = false
                    var lost = false
                    while (!up && !lost && stage < 2) {
                        val deadline = down.uptimeMillis + if (stage == 0) longMs else HOLD_TO_SWIPE_MS
                        val event = withTimeoutOrNull((deadline - now).coerceAtLeast(0)) { awaitPointerEvent() }
                        if (event == null) {
                            now = deadline
                            stage++
                            haptics.performHapticFeedback(if (stage == 1) HapticFeedbackType.TextHandleMove else HapticFeedbackType.LongPress)
                            continue
                        }
                        val change = event.changes.firstOrNull { it.id == down.id }
                        now = change?.uptimeMillis ?: now
                        when {
                            // A scroll or a tab swipe took it, or the finger moved before the hold was done.
                            change == null || change.isConsumed -> lost = true
                            change.changedToUp() -> { up = true; change.consume() }
                            (change.position - down.position).getDistance() >
                                viewConfiguration.touchSlop * (if (stage == 0) 1f else HOLD_DRIFT_SLOPS) -> lost = true
                        }
                    }
                    if (lost) { interactions.tryEmit(PressInteraction.Cancel(press)); return@awaitEachGesture }
                    interactions.tryEmit(PressInteraction.Release(press))
                    if (up) { if (stage == 0) click() else longClick(); return@awaitEachGesture }

                    // Armed: every move is ours, so neither the list nor the tab swipe sees it.
                    armed = true
                    val width = size.width.toFloat()
                    while (true) {
                        val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                        if (change.changedToUpIgnoreConsumed()) { change.consume(); break }
                        drag = (drag + change.positionChange().x).coerceIn(
                            if (leftAction != SwipeAction.NONE) -width else 0f,
                            if (rightAction != SwipeAction.NONE) width else 0f,
                        )
                        change.consume()
                    }
                    armed = false
                    val fired = when {
                        drag > width * SWIPE_FIRE_FRACTION -> rightAction
                        drag < -width * SWIPE_FIRE_FRACTION -> leftAction
                        else -> null
                    }
                    scope.launch {
                        if (fired != null) {
                            animate(drag, if (drag > 0) width else -width, animationSpec = tween(150)) { v, _ -> drag = v }
                            // A row that leaves the list stays out; this scope ends with it. Back in only if it is still here.
                            if (action(fired)) delay(1_500)
                        }
                        animate(drag, 0f, animationSpec = tween(200)) { v, _ -> drag = v }
                    }
                }
            },
    ) {
        when {
            drag > 0f -> SwipeBackground(rightAction, toLeft = false, Modifier.matchParentSize())
            drag < 0f -> SwipeBackground(leftAction, toLeft = true, Modifier.matchParentSize())
            lift > 0f -> ArmedHint(leftAction, rightAction, Modifier.matchParentSize())
        }
        Box(
            Modifier
                .fillMaxWidth()
                .graphicsLayer {
                    translationX = drag
                    scaleX = 1f - ARMED_SHRINK * lift
                    scaleY = 1f - 0.06f * lift
                    if (armed || drag != 0f) shadowElevation = 6.dp.toPx()
                }
                // Armed shows as a tinted, lifted row; still opaque, so nothing behind it shows through.
                .background(if (armed) (if (c.outlined) c.accentSoft else c.surfaceTint) else c.bg),
        ) { content() }
    }
}

/** What a swipe does, in its colour: red for Delete, the accent for the rest, icon and label on the side it opens. */
@Composable
private fun SwipeBackground(action: String, toLeft: Boolean, modifier: Modifier) {
    val c = AppTheme.colors
    Row(
        modifier.background(if (action == SwipeAction.DELETE) c.danger else c.accent).padding(horizontal = 24.dp),
        horizontalArrangement = if (toLeft) Arrangement.End else Arrangement.Start,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(swipeIcon(action), contentDescription = null, tint = c.onAccent)
        Spacer(Modifier.width(8.dp))
        Text(swipeLabel(action), style = AppType.base, color = c.onAccent)
    }
}

/** Both directions at once, each on the side the row slides away from: right's action on the left, left's on the right. */
@Composable
private fun ArmedHint(leftAction: String, rightAction: String, modifier: Modifier) {
    val c = AppTheme.colors
    fun color(a: String) = when (a) { SwipeAction.NONE -> c.surfaceTint; SwipeAction.DELETE -> c.danger; else -> c.accent }
    Row(modifier.testTag("armed-hint")) {
        Box(Modifier.weight(1f).fillMaxSize().background(color(rightAction)).padding(start = 16.dp), contentAlignment = Alignment.CenterStart) {
            if (rightAction != SwipeAction.NONE) Icon(swipeIcon(rightAction), contentDescription = null, tint = c.onAccent)
        }
        Box(Modifier.weight(1f).fillMaxSize().background(color(leftAction)).padding(end = 16.dp), contentAlignment = Alignment.CenterEnd) {
            if (leftAction != SwipeAction.NONE) Icon(swipeIcon(leftAction), contentDescription = null, tint = c.onAccent)
        }
    }
}

private fun swipeIcon(action: String): ImageVector = when (action) {
    SwipeAction.DELETE -> Icons.Default.Delete
    SwipeAction.ARCHIVE -> Icons.Default.Archive
    SwipeAction.MARK_READ -> Icons.Default.MarkEmailRead
    SwipeAction.MARK_UNREAD -> Icons.Default.MarkEmailUnread
    else -> Icons.Default.DriveFileMove
}

/** A bottom-bar label; in Complete black the selected one sits in a white pill. */
@Composable
private fun BottomLabel(text: String, selected: Boolean) {
    val c = AppTheme.colors
    if (!c.outlined) { Text(text, style = AppType.base); return }
    Text(
        text, style = AppType.base, fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
        modifier = if (selected) Modifier.background(c.accent, RoundedCornerShape(50)).padding(horizontal = Space.lg, vertical = Space.xs) else Modifier.padding(vertical = Space.xs),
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
