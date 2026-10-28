package com.example.smsclone.ui.reminders

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.background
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
import com.example.smsclone.Graph
import com.example.smsclone.R
import com.example.smsclone.data.db.Reminder
import com.example.smsclone.data.db.ReminderStatus
import com.example.smsclone.data.db.ReminderType
import com.example.smsclone.domain.parse.Extractors
import com.example.smsclone.ui.TimeText
import com.example.smsclone.ui.components.Banner
import com.example.smsclone.ui.components.CategoryChipRow
import com.example.smsclone.ui.components.ChipItem
import com.example.smsclone.ui.components.DateTone
import com.example.smsclone.ui.components.EmptyState
import com.example.smsclone.ui.components.HeaderIcon
import com.example.smsclone.ui.components.HomeHeader
import com.example.smsclone.ui.components.ReminderCard
import com.example.smsclone.ui.theme.AppTheme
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

    fun refresh(onDone: (Int) -> Unit) = viewModelScope.launch(Dispatchers.IO) {
        val n = Graph.reminders.refresh { ids -> Graph.store.byIds(ids).associateBy { it.id } }
        viewModelScope.launch(Dispatchers.Main) { onDone(n) }
    }
}

private const val TAB_ALL = "all"
private const val TAB_HISTORY = "history"

/** S04: the Reminders tab inside the home scaffold. */
@Composable
fun RemindersTab(vm: RemindersViewModel, onOpenThread: (String) -> Unit, onOpenSettings: () -> Unit, showHeader: Boolean = true) {
    RemindersTabContent(vm, onOpenThread, onOpenSettings, showHeader)
}

@Composable
private fun RemindersTabContent(vm: RemindersViewModel, onOpenThread: (String) -> Unit, onOpenSettings: () -> Unit, showHeader: Boolean) {
    val c = AppTheme.colors
    val context = LocalContext.current
    val active by vm.active.collectAsStateWithLifecycle()
    val history by vm.history.collectAsStateWithLifecycle()
    var tab by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(TAB_ALL) }
    var menuOpen by remember { mutableStateOf(false) }
    val exactOk = remember { Graph.scheduler.canScheduleExact() }

    val menu: @Composable () -> Unit = {
        Box {
            HeaderIcon(Icons.Default.MoreVert, stringResource(R.string.action_more)) { menuOpen = true }
            DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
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
            ReminderCard(
                title = r.title,
                subtitle = subtitle,
                amount = r.amountPaise?.let { Extractors.rupees(it) },
                dateLine = dateLine,
                dateTone = if (tab == TAB_HISTORY) DateTone.Normal else tone,
                actionLabel = if (tab == TAB_HISTORY) null else r.actionLabel,
                type = r.type,
                history = tab == TAB_HISTORY,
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
            )
        }
        item { Box(Modifier.fillMaxWidth().padding(bottom = 24.dp)) }
    }
}
