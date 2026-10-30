package net.smsdesk.ui.reminders

import net.smsdesk.ui.theme.blackOutline
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Snooze
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import net.smsdesk.ui.theme.AppType
import net.smsdesk.ui.theme.Size
import net.smsdesk.ui.theme.Space
import net.smsdesk.ui.theme.outlineIfBlack
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import net.smsdesk.Graph
import net.smsdesk.R
import net.smsdesk.data.db.Reminder
import net.smsdesk.data.db.ReminderStatus
import net.smsdesk.data.db.ReminderType
import net.smsdesk.domain.parse.Extractors
import net.smsdesk.ui.TimeText
import net.smsdesk.ui.components.Banner
import net.smsdesk.ui.components.CategoryChipRow
import net.smsdesk.ui.components.ChipItem
import net.smsdesk.ui.components.DateTone
import net.smsdesk.ui.components.EmptyState
import net.smsdesk.ui.components.HeaderIcon
import net.smsdesk.ui.components.HomeHeader
import net.smsdesk.ui.components.ReminderCard
import net.smsdesk.ui.theme.AppTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class RemindersViewModel : ViewModel() {
    private val db = Graph.db
    val active: StateFlow<List<Reminder>> = db.reminders().observeActive().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val history: StateFlow<List<Reminder>> = db.reminders().observeHistory().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val toasts = MutableSharedFlow<String>(extraBufferCapacity = 4)

    fun done(id: Long) = viewModelScope.launch(Dispatchers.IO) {
        Graph.reminders.setStatus(id, ReminderStatus.DONE); Graph.notifier.cancelReminder(id)
    }
    fun restore(id: Long) = viewModelScope.launch(Dispatchers.IO) { Graph.reminders.setStatus(id, ReminderStatus.ACTIVE) }

    /** Swipe left (0.4.4): alert again at [at]; [onSet] gets the card as it was, for Undo. */
    fun remindAgain(id: Long, at: Long, onSet: (Reminder) -> Unit) = viewModelScope.launch(Dispatchers.IO) {
        val old = Graph.reminders.remindAgain(id, at) ?: return@launch
        Graph.notifier.cancelReminder(id)
        viewModelScope.launch(Dispatchers.Main) { onSet(old) }
    }
    fun put(r: Reminder) = viewModelScope.launch(Dispatchers.IO) { Graph.reminders.put(r) }

    fun refresh(onDone: (Int) -> Unit) = viewModelScope.launch(Dispatchers.IO) {
        val n = Graph.reminders.refresh { ids -> Graph.store.byIds(ids).associateBy { it.id } }
        viewModelScope.launch(Dispatchers.Main) { onDone(n) }
    }
}

private const val TAB_ALL = "all"
private const val TAB_HISTORY = "history"

/** S04: the Reminders tab inside the home scaffold. */
@Composable
fun RemindersTab(
    vm: RemindersViewModel,
    onOpenThread: (String) -> Unit,
    onOpenSettings: () -> Unit,
    showHeader: Boolean = true,
    /** The home screen's snackbar: a message with Undo. */
    offerUndo: (String, () -> Unit) -> Unit = { _, _ -> },
) {
    RemindersTabContent(vm, onOpenThread, onOpenSettings, showHeader, offerUndo)
}

@Composable
private fun RemindersTabContent(vm: RemindersViewModel, onOpenThread: (String) -> Unit, onOpenSettings: () -> Unit, showHeader: Boolean, offerUndo: (String, () -> Unit) -> Unit) {
    val c = AppTheme.colors
    val context = LocalContext.current
    val active by vm.active.collectAsStateWithLifecycle()
    val history by vm.history.collectAsStateWithLifecycle()
    var tab by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(TAB_ALL) }
    var menuOpen by remember { mutableStateOf(false) }
    var againFor by remember { mutableStateOf<Reminder?>(null) }
    var pickFor by remember { mutableStateOf<Reminder?>(null) }
    val doneText = stringResource(R.string.reminder_swiped_done)
    val againSetText = stringResource(R.string.remind_again_set)
    fun remindAgain(r: Reminder, at: Long) {
        againFor = null; pickFor = null
        vm.remindAgain(r.id, at) { old -> offerUndo(againSetText.format(TimeText.dateTime(at))) { vm.put(old) } }
    }
    fun swipeDone(r: Reminder) {
        vm.done(r.id)
        offerUndo(doneText) { vm.restore(r.id) }
    }
    againFor?.let { r -> RemindAgainSheet(onDismiss = { againFor = null }, onPick = { at -> remindAgain(r, at) }, onPickOther = { againFor = null; pickFor = r }) }
    pickFor?.let { r ->
        DateTimePickers(initial = null, onPicked = { at ->
            if (at > System.currentTimeMillis()) remindAgain(r, at) else Toast.makeText(context, R.string.error_schedule_past, Toast.LENGTH_SHORT).show()
        }, onDismiss = { pickFor = null })
    }
    val exactOk = remember { Graph.scheduler.canScheduleExact() }

    val menu: @Composable () -> Unit = {
        Box {
            HeaderIcon(Icons.Default.MoreVert, stringResource(R.string.action_more)) { menuOpen = true }
            DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }, containerColor = c.bg, border = blackOutline()) {
                DropdownMenuItem(text = { Text(stringResource(R.string.action_refresh_cards)) }, onClick = {
                    menuOpen = false
                    vm.refresh { n -> Toast.makeText(context, context.getString(R.string.reminders_refreshed, n), Toast.LENGTH_SHORT).show() }
                })
                DropdownMenuItem(text = { Text(stringResource(R.string.action_show_history)) }, onClick = { menuOpen = false; tab = TAB_HISTORY })
                DropdownMenuItem(text = { Text(stringResource(R.string.menu_settings)) }, onClick = { menuOpen = false; onOpenSettings() })
            }
        }
    }
    // S29 Classic: the title lives in the coloured bar above, so only the menu stays here.
    if (showHeader) {
        HomeHeader(stringResource(R.string.title_reminders)) { menu() }
    } else {
        androidx.compose.foundation.layout.Row(Modifier.fillMaxWidth(), horizontalArrangement = androidx.compose.foundation.layout.Arrangement.End) { menu() }
    }
    if (!exactOk) {
        Banner(stringResource(R.string.banner_exact_alarms_off), stringResource(R.string.action_allow)) {
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
                context.startActivity(Intent(android.provider.Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:${context.packageName}")))
            }
        }
    }
    CategoryChipRow(
        listOf(ChipItem(TAB_ALL, stringResource(R.string.tab_reminders_all)), ChipItem(TAB_HISTORY, stringResource(R.string.tab_reminders_history))),
        selected = tab, onSelect = { tab = it },
    )
    val list = if (tab == TAB_ALL) active else history
    if (list.isEmpty()) {
        EmptyState(stringResource(if (tab == TAB_ALL) R.string.empty_reminders else R.string.empty_reminders_history), Modifier.fillMaxSize())
        return
    }
    LazyColumn(Modifier.fillMaxSize().background(c.bg).testTag("reminders-list")) {
        items(list, key = { it.id }) { r ->
            val ctx = LocalContext.current
            val now = System.currentTimeMillis()
            val due = r.dueAt
            val tone = when {
                due == null -> DateTone.Normal
                TimeText.isToday(due, now) -> DateTone.Today
                TimeText.isPast(due, now) -> DateTone.Overdue
                else -> DateTone.Normal
            }
            val timed = r.type != ReminderType.BILL && r.type != ReminderType.ORDER
            val dateLine = due?.let {
                when {
                    r.type == ReminderType.ORDER -> stringResource(R.string.reminder_arriving).format(TimeText.dateLabel(ctx, it, now))
                    timed -> stringResource(R.string.reminder_at).format(TimeText.dateTime(it))
                    tone == DateTone.Today -> stringResource(R.string.reminder_due_today)
                    tone == DateTone.Overdue -> stringResource(R.string.reminder_overdue).format(TimeText.dateLabel(ctx, it, now))
                    else -> stringResource(R.string.reminder_due_on).format(TimeText.dateLabel(ctx, it, now))
                }
            }
            val subtitle = if (r.type == ReminderType.CUSTOM && r.sourceFamily != null) listOfNotNull(r.subtitle, stringResource(R.string.reminder_custom_attached)).joinToString(" · ") else r.subtitle
            val again = Graph.scheduler.againAt(r)?.takeIf { tab == TAB_ALL && it > now }
            val card: @Composable () -> Unit = { ReminderCard(
                title = r.title,
                subtitle = subtitle,
                amount = r.amountPaise?.let { Extractors.rupees(it) },
                dateLine = dateLine,
                dateTone = if (tab == TAB_HISTORY) DateTone.Normal else tone,
                actionLabel = if (tab == TAB_HISTORY) null else r.actionLabel,
                type = r.type,
                history = tab == TAB_HISTORY,
                againLine = again?.let { stringResource(R.string.remind_again_line).format(TimeText.dateTime(it)) },
                onAction = {
                    val url = r.actionUrl
                    if (url != null) {
                        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
                    } else {
                        r.sourceFamily?.let(onOpenThread)
                    }
                },
                onDone = { vm.done(r.id); Toast.makeText(context, R.string.reminder_marked_done, Toast.LENGTH_SHORT).show() },
                onClick = { if (tab == TAB_HISTORY) vm.restore(r.id) else r.sourceFamily?.let(onOpenThread) },
            ) }
            // The Reminders tab has no tab swipe, so a plain swipe: right = Done, left = Remind again (Harsh, 30 Oct).
            if (tab == TAB_ALL) ReminderSwipeRow(r, onDone = { swipeDone(r) }, onAgain = { againFor = r }, content = card) else card()
        }
        item { Box(Modifier.fillMaxWidth().padding(bottom = 24.dp)) }
    }
}

/**
 * A card that slides: right marks it done, left asks when to remind again; both offer Undo. The action's colour, icon
 * and word show behind the card as it moves. Screen readers get both as actions on the card.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ReminderSwipeRow(r: Reminder, onDone: () -> Unit, onAgain: () -> Unit, content: @Composable () -> Unit) {
    val doneLabel = stringResource(R.string.action_done)
    val againLabel = stringResource(R.string.action_remind_again)
    // A fresh state each time the card changes, so a card brought back by Undo is not left slid out.
    val state = key(r.id, r.updatedAt, r.status) {
        rememberSwipeToDismissBoxState(
            confirmValueChange = { value ->
                when (value) {
                    SwipeToDismissBoxValue.StartToEnd -> { onDone(); true }
                    SwipeToDismissBoxValue.EndToStart -> { onAgain(); false }
                    else -> false
                }
            },
            positionalThreshold = { it * 0.4f },
        )
    }
    SwipeToDismissBox(
        state = state,
        modifier = Modifier.semantics {
            customActions = listOf(
                CustomAccessibilityAction(doneLabel) { onDone(); true },
                CustomAccessibilityAction(againLabel) { onAgain(); true },
            )
        },
        backgroundContent = {
            when (state.dismissDirection) {
                SwipeToDismissBoxValue.StartToEnd -> ReminderSwipeBackground(done = true)
                SwipeToDismissBoxValue.EndToStart -> ReminderSwipeBackground(done = false)
                else -> Unit
            }
        },
        content = { content() },
    )
}

/** Done in the accent with a tick, on the left; Remind again in the soft accent with an alarm, on the right. */
@Composable
private fun ReminderSwipeBackground(done: Boolean) {
    val c = AppTheme.colors
    val bg = if (done) c.accent else c.accentSoft
    val fg = if (done) c.onAccent else c.text
    Row(
        Modifier.fillMaxSize().background(bg).padding(horizontal = 24.dp).testTag(if (done) "swipe-done" else "swipe-again"),
        horizontalArrangement = if (done) Arrangement.Start else Arrangement.End,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(if (done) Icons.Default.Check else Icons.Default.Snooze, contentDescription = null, tint = fg)
        Spacer(Modifier.width(8.dp))
        Text(stringResource(if (done) R.string.action_done else R.string.action_remind_again), style = AppType.base, color = fg)
    }
}

/** When to remind again: an hour, this evening (until 5 pm), tomorrow morning, or a date and time. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RemindAgainSheet(onDismiss: () -> Unit, onPick: (Long) -> Unit, onPickOther: () -> Unit) {
    val c = AppTheme.colors
    val now = remember { System.currentTimeMillis() }
    fun today(hour: Int, plusDays: Int = 0) = java.util.Calendar.getInstance().apply {
        timeInMillis = now; add(java.util.Calendar.DAY_OF_YEAR, plusDays)
        set(java.util.Calendar.HOUR_OF_DAY, hour); set(java.util.Calendar.MINUTE, 0); set(java.util.Calendar.SECOND, 0); set(java.util.Calendar.MILLISECOND, 0)
    }.timeInMillis
    val evening = today(18).takeIf { it - now >= 3_600_000L }
    val morning = today(9, plusDays = 1)
    val options = listOfNotNull(
        stringResource(R.string.remind_again_hour) to now + 3_600_000L,
        evening?.let { stringResource(R.string.remind_again_evening).format(TimeText.clock(it)) to it },
        stringResource(R.string.remind_again_tomorrow).format(TimeText.clock(morning)) to morning,
    )
    ModalBottomSheet(
        onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = c.bg, modifier = Modifier.outlineIfBlack(BottomSheetDefaults.ExpandedShape),
    ) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(bottom = Space.lg)) {
            Text(
                stringResource(R.string.action_remind_again), style = AppType.lg, color = c.text,
                modifier = Modifier.padding(horizontal = Space.lg).padding(bottom = Space.sm).semantics { heading() },
            )
            options.forEach { (label, at) -> SheetRow(label) { onPick(at) } }
            SheetRow(stringResource(R.string.remind_again_pick), onClick = onPickOther)
        }
    }
}

@Composable
private fun SheetRow(label: String, onClick: () -> Unit) {
    Text(
        label, style = AppType.base, color = AppTheme.colors.text,
        modifier = Modifier.fillMaxWidth().heightIn(min = Size.touch).clickable(onClick = onClick).padding(horizontal = Space.lg, vertical = Space.md),
    )
}
