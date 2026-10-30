package net.smsdesk.ui.reminders

import androidx.compose.material3.AlertDialogDefaults
import androidx.compose.material3.BottomSheetDefaults
import net.smsdesk.ui.theme.outlineIfBlack
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import net.smsdesk.Graph
import net.smsdesk.R
import net.smsdesk.data.sms.ProviderSms
import net.smsdesk.data.sms.SenderNormalizer
import net.smsdesk.ui.TimeText
import net.smsdesk.ui.components.Avatar
import net.smsdesk.ui.components.EmptyState
import net.smsdesk.ui.components.SubHeader
import net.smsdesk.ui.theme.AppTheme
import net.smsdesk.ui.theme.AppType
import net.smsdesk.ui.theme.Size
import net.smsdesk.ui.theme.Space
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Calendar

/** Picker dialogs shared with Send later: a Material date picker, then a time picker. Returns epoch ms. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DateTimePickers(initial: Long?, onPicked: (Long) -> Unit, onDismiss: () -> Unit) {
    val c = AppTheme.colors
    var step by rememberSaveable { mutableStateOf(0) }
    val start = initial ?: (System.currentTimeMillis() + 3_600_000L)
    val dateState = rememberDatePickerState(initialSelectedDateMillis = start)
    val cal = remember { Calendar.getInstance().apply { timeInMillis = start } }
    val timeState = rememberTimePickerState(initialHour = cal.get(Calendar.HOUR_OF_DAY), initialMinute = cal.get(Calendar.MINUTE), is24Hour = TimeText.use24h)
    if (step == 0) {
        DatePickerDialog(
            onDismissRequest = onDismiss,
            confirmButton = { TextButton(onClick = { if (dateState.selectedDateMillis != null) step = 1 }) { Text(stringResource(R.string.action_next), color = c.accent) } },
            dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel), color = c.accent) } },
        ) { DatePicker(state = dateState) }
    } else {
        AlertDialog(
            onDismissRequest = onDismiss,
            containerColor = c.bg, modifier = Modifier.outlineIfBlack(AlertDialogDefaults.shape),
            text = { TimePicker(state = timeState) },
            confirmButton = {
                TextButton(onClick = {
                    val day = Calendar.getInstance(java.util.TimeZone.getTimeZone("UTC")).apply { timeInMillis = dateState.selectedDateMillis ?: start }
                    val local = Calendar.getInstance().apply {
                        clear(); set(day.get(Calendar.YEAR), day.get(Calendar.MONTH), day.get(Calendar.DAY_OF_MONTH), timeState.hour, timeState.minute, 0)
                    }
                    onPicked(local.timeInMillis)
                }) { Text(stringResource(R.string.action_done), color = c.accent) }
            },
            dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel), color = c.accent) } },
        )
    }
}

/** S18: name, notes, date and time, an optional message to attach. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NewReminderScreen(initialSmsId: Long?, initialFamily: String?, onBack: () -> Unit) {
    val c = AppTheme.colors
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    var name by rememberSaveable { mutableStateOf("") }
    var notes by rememberSaveable { mutableStateOf("") }
    var at by rememberSaveable { mutableStateOf<Long?>(null) }
    var picking by remember { mutableStateOf(false) }
    var attached by remember { mutableStateOf<ProviderSms?>(null) }
    var attachedFamily by remember { mutableStateOf(initialFamily) }
    var pickSheet by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val errName = stringResource(R.string.error_reminder_name)
    val errTime = stringResource(R.string.error_reminder_time)

    LaunchedEffect(initialSmsId) {
        if (initialSmsId != null && attached == null) attached = withContext(Dispatchers.IO) { Graph.store.get(initialSmsId) }
    }

    Scaffold(
        containerColor = c.bg,
        topBar = { SubHeader(stringResource(R.string.title_new_reminder), onBack = onBack) },
        bottomBar = {
            Row(
                Modifier.fillMaxWidth().background(c.surfaceBar).navigationBarsPadding().padding(Size.gutter),
                horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically,
            ) {
                OutlinedButton(onClick = onBack, border = androidx.compose.foundation.BorderStroke(1.dp, c.accent), colors = ButtonDefaults.outlinedButtonColors(contentColor = c.accent)) {
                    Text(stringResource(R.string.action_discard), style = AppType.base)
                }
                Button(
                    onClick = {
                        val time = at
                        when {
                            name.isBlank() -> error = errName
                            time == null || time <= System.currentTimeMillis() -> error = errTime
                            else -> scope.launch(Dispatchers.IO) {
                                Graph.reminders.createCustom(name, notes, time, attached?.id, attachedFamily ?: attached?.let { SenderNormalizer.normalize(it.address).family })
                                withContext(Dispatchers.Main) { onBack() }
                            }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = c.onAccent),
                ) { Text(stringResource(R.string.action_set_reminder), style = AppType.base) }
            }
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).background(c.bg).verticalScroll(rememberScrollState()).padding(horizontal = Size.gutter)) {
            Spacer(Modifier.height(Space.lg))
            Field(label = stringResource(R.string.label_reminder_name), value = name, hint = stringResource(R.string.hint_reminder_name), onChange = { name = it; error = null })
            Spacer(Modifier.height(Space.lg))
            Field(label = stringResource(R.string.label_description), value = notes, hint = stringResource(R.string.hint_description), onChange = { notes = it }, lines = 3)
            Spacer(Modifier.height(Space.lg))
            Row(
                Modifier.fillMaxWidth().height(Size.settingsRow).clickable { picking = true }.semantics(mergeDescendants = true) {},
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Default.CalendarMonth, contentDescription = null, tint = c.accent, modifier = Modifier.size(Size.icon))
                Spacer(Modifier.width(Space.md))
                Text(at?.let { TimeText.dateTime(it) } ?: "${stringResource(R.string.label_date)} · ${stringResource(R.string.label_time)}", style = AppType.base, color = if (at == null) c.textMuted else c.text, modifier = Modifier.weight(1f))
            }
            HorizontalDivider(color = c.border)
            Spacer(Modifier.height(Space.sm))
            val a = attached
            if (a == null) {
                Row(
                    Modifier.fillMaxWidth().height(Size.settingsRow).clickable { pickSheet = true }.semantics(mergeDescendants = true) {},
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Default.AttachFile, contentDescription = null, tint = c.accent, modifier = Modifier.size(Size.icon))
                    Spacer(Modifier.width(Space.md))
                    Text(stringResource(R.string.action_attach_sms), style = AppType.base, color = c.accent, fontWeight = FontWeight.Medium)
                }
            } else {
                Row(Modifier.fillMaxWidth().padding(vertical = Space.sm), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f).background(c.surface, RoundedCornerShape(Space.md)).outlineIfBlack(RoundedCornerShape(Space.md)).padding(Space.md)) {
                        Text(SenderNormalizer.normalize(a.address).family.let { SenderNormalizer.displayPhone(it) }, style = AppType.sm, color = c.textMuted)
                        Text(a.body, style = AppType.base, color = c.text, maxLines = 3, overflow = TextOverflow.Ellipsis)
                    }
                    IconButton(onClick = { attached = null; attachedFamily = null }) { Icon(Icons.Default.Close, contentDescription = stringResource(R.string.action_detach), tint = c.text) }
                }
            }
            HorizontalDivider(color = c.border)
            if (error != null) {
                Spacer(Modifier.height(Space.md))
                Text(error!!, style = AppType.sm, color = c.danger)
            }
            Spacer(Modifier.height(Space.huge))
        }
    }

    if (picking) DateTimePickers(initial = at, onPicked = { at = it; picking = false; error = null }, onDismiss = { picking = false })
    if (pickSheet) {
        MessagePickerSheet(onDismiss = { pickSheet = false }) { sms -> attached = sms; attachedFamily = SenderNormalizer.normalize(sms.address).family; pickSheet = false }
    }
}

@Composable
private fun Field(label: String, value: String, hint: String, onChange: (String) -> Unit, lines: Int = 1) {
    val c = AppTheme.colors
    Column(Modifier.fillMaxWidth()) {
        Text(label, style = AppType.base, color = c.text)
        TextField(
            value = value, onValueChange = onChange,
            modifier = Modifier.fillMaxWidth().semantics { contentDescription = label },
            placeholder = { Text(hint, style = AppType.base, color = c.textMuted) },
            singleLine = lines == 1, maxLines = lines,
            textStyle = AppType.base.copy(color = c.text),
            colors = TextFieldDefaults.colors(
                focusedContainerColor = Color.Transparent, unfocusedContainerColor = Color.Transparent,
                focusedIndicatorColor = c.accent, unfocusedIndicatorColor = c.border,
                cursorColor = c.accent, focusedTextColor = c.text, unfocusedTextColor = c.text,
            ),
        )
    }
}

/** The last 100 incoming messages, newest first. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MessagePickerSheet(onDismiss: () -> Unit, onPick: (ProviderSms) -> Unit) {
    val c = AppTheme.colors
    var rows by remember { mutableStateOf<List<ProviderSms>?>(null) }
    LaunchedEffect(Unit) { rows = withContext(Dispatchers.IO) { Graph.store.all().filter { it.incoming }.sortedByDescending { it.date }.take(100) } }
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = c.bg, modifier = Modifier.outlineIfBlack(BottomSheetDefaults.ExpandedShape)) {
        Text(stringResource(R.string.title_pick_message), style = AppType.lg, color = c.text, modifier = Modifier.padding(horizontal = Size.gutter, vertical = Space.sm))
        val list = rows
        when {
            list == null -> Spacer(Modifier.height(Space.huge))
            list.isEmpty() -> EmptyState(stringResource(R.string.empty_messages_to_attach), Modifier.height(240.dp))
            else -> LazyColumn(Modifier.fillMaxWidth().height(480.dp)) {
                items(list, key = { it.id }) { sms ->
                    val family = SenderNormalizer.normalize(sms.address).family
                    Row(
                        Modifier.fillMaxWidth().clickable { onPick(sms) }.padding(horizontal = Size.gutter, vertical = Space.md).semantics(mergeDescendants = true) {},
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Avatar(SenderNormalizer.displayPhone(family), family)
                        Spacer(Modifier.width(Space.sm))
                        Column(Modifier.weight(1f)) {
                            Text(SenderNormalizer.displayPhone(family), style = AppType.md, color = c.text)
                            Text(sms.body, style = AppType.sm, color = c.textMuted, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        }
                        Spacer(Modifier.width(Space.sm))
                        Text(TimeText.rowStamp(sms.date), style = AppType.sm, color = c.textMuted)
                    }
                }
            }
        }
    }
}
