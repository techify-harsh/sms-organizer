package net.smsdesk.ui.conversation

import net.smsdesk.ui.components.SenderAvatar
import androidx.compose.material3.AlertDialogDefaults
import net.smsdesk.ui.theme.outlineIfBlack
import net.smsdesk.ui.theme.blackOutline
import androidx.compose.foundation.layout.isImeVisible
import net.smsdesk.domain.Sims
import androidx.compose.ui.platform.testTag
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.filled.TextFields
import kotlinx.coroutines.delay
import androidx.compose.runtime.saveable.rememberSaveable
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import net.smsdesk.ui.components.QuickReplyStrip
import net.smsdesk.ui.reminders.DateTimePickers
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import net.smsdesk.R
import net.smsdesk.ui.TimeText
import net.smsdesk.ui.components.Avatar
import net.smsdesk.ui.components.Banner
import net.smsdesk.ui.components.Composer
import net.smsdesk.ui.components.DateSeparator
import net.smsdesk.ui.components.EmptyState
import net.smsdesk.ui.components.HeaderIcon
import net.smsdesk.ui.components.MessageBubble
import net.smsdesk.ui.components.TrustBanner
import net.smsdesk.ui.components.TrustLine
import net.smsdesk.ui.components.MoveToSheet
import net.smsdesk.ui.components.SelectionHeader
import net.smsdesk.ui.components.SubHeader
import net.smsdesk.ui.inbox.ConfirmDialog
import net.smsdesk.ui.theme.AppTheme
import net.smsdesk.ui.theme.AppType
import net.smsdesk.ui.theme.Size
import net.smsdesk.ui.theme.Space

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun ConversationScreen(vm: ConversationViewModel, onBack: () -> Unit, focusSmsId: Long = -1, typeNow: Boolean = false, onOpenQuickReplies: () -> Unit = {}, onNewReminder: (smsId: Long, family: String) -> Unit = { _, _ -> }) {
    val c = AppTheme.colors
    val context = LocalContext.current
    val ui by vm.ui.collectAsStateWithLifecycle()
    val selected by vm.selected.collectAsStateWithLifecycle()
    val scheduled by vm.scheduled.collectAsStateWithLifecycle()
    val quickReplies by vm.quickReplies.collectAsStateWithLifecycle()
    val prefs by vm.prefs.collectAsStateWithLifecycle()
    // Saveable: survives rotation, which Android 16 forces on tablets and foldables.
    var draft by rememberSaveable { mutableStateOf("") }
    var scheduledAt by rememberSaveable { mutableStateOf<Long?>(null) }
    var pickingTime by remember { mutableStateOf(false) }
    var attaching by remember { mutableStateOf(false) }
    var stripHidden by remember { mutableStateOf(false) }
    var scheduledDialog by remember { mutableStateOf<Long?>(null) }
    var menuOpen by remember { mutableStateOf(false) }
    var moveSheet by remember { mutableStateOf(false) }
    var confirmDeleteChat by remember { mutableStateOf(false) }
    var confirmDeleteMessages by remember { mutableStateOf(false) }
    var confirmBlock by remember { mutableStateOf(false) }
    var whyHere by remember { mutableStateOf(false) }
    var selectingText by remember { mutableStateOf<String?>(null) }
    // Fix #6: SIMs, the SIM a reply goes out on (the one the chat last came in on unless the user switches), and labels.
    val sims = remember { Sims.active(context) }
    var chosenSim by rememberSaveable { mutableStateOf<Int?>(null) }
    val lastIncomingSub = ui.messages.lastOrNull { !it.outgoing }?.subId ?: -1
    val sendSim = chosenSim ?: Sims.pick(sims, lastIncomingSub, Sims.systemDefault())
    val listState = rememberLazyListState()
    val selecting = selected.isNotEmpty()

    BackHandler(enabled = selecting) { vm.clearSelection() }

    // Fix #2: opened from a notification, land on that message (once it is in the list) and light it briefly.
    var focusPending by rememberSaveable { mutableStateOf(focusSmsId > 0) }
    var highlighted by remember { mutableStateOf<Long?>(null) }
    var landed by remember { mutableStateOf(false) }
    LaunchedEffect(ui.messages.size) {
        val focusAt = if (focusPending) itemIndexOf(ui.messages, focusSmsId) else -1
        when {
            focusAt >= 0 -> {
                focusPending = false
                listState.scrollToItem((focusAt - 1).coerceAtLeast(0)) // one row of context above it
                highlighted = focusSmsId
            }
            focusPending && !ui.loaded -> Unit // wait for the list; the row was written before the notification
            else -> {
                focusPending = false
                // The last row, counting the day separators: a long chat over many days opened in the middle when only
                // messages were counted. The first landing jumps; a message that arrives while the chat is open slides in.
                if (ui.messages.isNotEmpty()) {
                    val last = lastItemIndex(ui.messages, scheduled.size)
                    if (landed) listState.animateScrollToItem(last) else listState.scrollToItem(last)
                    landed = true
                }
            }
        }
        vm.markRead()
    }
    // Stay at the bottom when the list gets shorter under it: the quick-reply strip loads a moment after the messages,
    // and the keyboard opens, both pushing the newest message out of view when the list kept its top row.
    LaunchedEffect(listState) {
        var lastHeight = 0
        var wasAtEnd = false
        snapshotFlow { Triple(listState.layoutInfo.viewportSize.height, listState.layoutInfo.totalItemsCount, listState.canScrollForward) }
            .collect { (height, count, canForward) ->
                // Seen from inside the measure pass (the keyboard opening), where scrollToItem throws; the request is safe there.
                if (height < lastHeight && wasAtEnd) listState.requestScrollToItem(count - 1) else wasAtEnd = count > 0 && !canForward
                lastHeight = height
            }
    }
    LaunchedEffect(highlighted) {
        if (highlighted != null) { delay(HIGHLIGHT_MS); highlighted = null }
    }

    Scaffold(
        containerColor = c.bg,
        topBar = {
            if (selecting) {
                SelectionHeader(count = selected.size, onClose = { vm.clearSelection() }) {
                    val anyUnstarred = vm.selectedMessages().any { !it.starred }
                    HeaderIcon(Icons.Default.SelectAll, stringResource(R.string.action_select_all)) { vm.selectAll() }
                    HeaderIcon(if (anyUnstarred) Icons.Default.StarBorder else Icons.Default.Star, stringResource(if (anyUnstarred) R.string.action_star else R.string.action_unstar)) { vm.starSelected() }
                    HeaderIcon(Icons.Default.ContentCopy, stringResource(R.string.action_copy)) {
                        vm.copySelected()
                        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) Toast.makeText(context, R.string.message_copied, Toast.LENGTH_SHORT).show()
                    }
                    if (selected.size == 1) {
                        // Fix #4: copy only part of a message, the OTP or the account number, not the whole SMS.
                        HeaderIcon(Icons.Default.TextFields, stringResource(R.string.action_select_text)) {
                            selectingText = vm.selectedMessages().firstOrNull()?.body; vm.clearSelection()
                        }
                        HeaderIcon(Icons.Default.Alarm, stringResource(R.string.action_remind_me)) { val id = selected.first(); vm.clearSelection(); onNewReminder(id, ui.family) }
                    }
                    HeaderIcon(Icons.Default.Delete, stringResource(R.string.action_delete)) { confirmDeleteMessages = true }
                }
            } else {
                SubHeader(
                    title = ui.displayName,
                    onBack = onBack,
                    leading = { SenderAvatar(ui.family, ui.displayName, ui.trust.level, ui.loaded) },
                    actions = {
                        if (ui.isPhone) {
                            HeaderIcon(Icons.Default.Call, stringResource(R.string.action_call)) {
                                context.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:${ui.address}")))
                            }
                        }
                        Box {
                            HeaderIcon(Icons.Default.MoreVert, stringResource(R.string.action_more)) { menuOpen = true }
                            DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }, containerColor = c.bg, border = blackOutline()) {
                                DropdownMenuItem(text = { Text(stringResource(R.string.action_move_to)) }, onClick = { menuOpen = false; moveSheet = true })
                                DropdownMenuItem(text = { Text(stringResource(R.string.action_why_here)) }, onClick = { menuOpen = false; whyHere = true })
                                DropdownMenuItem(text = { Text(stringResource(if (ui.pinned) R.string.action_unpin else R.string.action_pin)) }, onClick = { menuOpen = false; vm.togglePin() })
                                DropdownMenuItem(text = { Text(stringResource(if (ui.muted) R.string.action_unmute else R.string.action_mute)) }, onClick = { menuOpen = false; vm.toggleMute() })
                                DropdownMenuItem(text = { Text(stringResource(R.string.action_select_messages)) }, onClick = { menuOpen = false; vm.selectAll() })
                                DropdownMenuItem(text = { Text(stringResource(R.string.action_archive)) }, onClick = { menuOpen = false; vm.archive(); onBack() })
                                DropdownMenuItem(text = { Text(stringResource(R.string.action_block)) }, onClick = { menuOpen = false; confirmBlock = true })
                                DropdownMenuItem(text = { Text(stringResource(R.string.action_delete_chat), color = c.danger) }, onClick = { menuOpen = false; confirmDeleteChat = true })
                            }
                        }
                    },
                )
            }
        },
        bottomBar = {
            if (!selecting) {
                Column {
                    // A phone on its side with the keyboard up has about 150 dp left: the strip would push the header off.
                    val shortWithKeyboard = androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp < 480 &&
                        androidx.compose.foundation.layout.WindowInsets.isImeVisible
                    if (ui.isPhone && prefs.quickRepliesOn && !stripHidden && !shortWithKeyboard && quickReplies.isNotEmpty()) {
                        QuickReplyStrip(
                            replies = quickReplies.map { it.text },
                            onSend = { vm.send(it, withSignature = false) },
                            onMore = onOpenQuickReplies,
                            onHide = { stripHidden = true },
                        )
                    }
                    Composer(
                        autoFocus = typeNow,
                        value = draft,
                        onValueChange = { draft = it },
                        onSend = {
                            val at = scheduledAt
                            if (at != null) { vm.scheduleSend(draft, at); scheduledAt = null } else vm.send(draft, subId = sendSim)
                            draft = ""
                        },
                        sendDescription = if (scheduledAt != null) stringResource(R.string.action_schedule_send) else "${stringResource(R.string.action_send)} ${ui.displayName}",
                        onSchedule = { pickingTime = true },
                        scheduledAt = scheduledAt,
                        onClearSchedule = { scheduledAt = null },
                        onAttach = { attaching = true },
                        simLabel = Sims.numberFor(sims, sendSim ?: -1)?.let { stringResource(R.string.sim_label, it) },
                        simDescription = Sims.numberFor(sims, sendSim ?: -1)?.let { stringResource(R.string.sim_send_from, it) },
                        onSwitchSim = { chosenSim = Sims.next(sims, sendSim) },
                    )
                }
            }
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).background(c.bg)) {
            if (ui.loaded && !selecting) TrustBanner(ui.trust, ui.address)
            if (ui.promoSuggestion > 0 && !selecting) {
                Banner(
                    text = stringResource(R.string.banner_promo_suggestion).format(ui.promoSuggestion),
                    actionLabel = stringResource(R.string.action_move_to_offers),
                    secondaryLabel = stringResource(R.string.action_keep_in_people),
                    onSecondary = { vm.keepInPeople() },
                    onAction = { vm.moveToOffers() },
                )
            }
            if (ui.loaded && ui.messages.isEmpty()) {
                EmptyState(stringResource(R.string.empty_conversation), Modifier.fillMaxSize())
                return@Column
            }
            LazyColumn(state = listState, modifier = Modifier.fillMaxSize()) {
                var lastDay = -1L
                ui.messages.forEach { m ->
                    val day = TimeText.dayKey(m.date)
                    if (day != lastDay) {
                        lastDay = day
                        item(key = "day-$day") { DateSeparator(TimeText.dayLabel(context, m.date)) }
                    }
                    item(key = m.smsId) {
                        Column {
                            MessageBubble(
                                body = m.body,
                                stamp = listOfNotNull(
                                    // A number shows as the chat's number; a sender ID is left out, since the chat is that one exact ID and its title says so.
                                    "${TimeText.clock(m.date)}   ${if (m.outgoing || !ui.isPhone) "" else ui.address}".trimEnd(),
                                    Sims.numberFor(sims, m.subId)?.let { stringResource(R.string.sim_label, it) },
                                ).joinToString(" · "),
                                outgoing = m.outgoing,
                                failed = m.failed,
                                pending = m.pending,
                                delivery = m.delivery,
                                otpCode = m.otpCode,
                                starred = m.starred,
                                selected = m.smsId in selected,
                                highlighted = m.smsId == highlighted,
                                onCopyCode = { code ->
                                    vm.copyCode(code)
                                    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) Toast.makeText(context, R.string.code_copied, Toast.LENGTH_SHORT).show()
                                },
                                onRetry = { vm.retry(m) },
                                onClick = { if (selecting) vm.toggle(m.smsId) },
                                onLongClick = { vm.toggle(m.smsId) },
                            )
                            m.trust?.let { TrustLine(it, m.address, Modifier.padding(horizontal = Size.gutter)) }
                        }
                    }
                }
                scheduled.forEach { row ->
                    item(key = "sched-${row.id}") {
                        MessageBubble(
                            body = row.body,
                            stamp = stringResource(R.string.scheduled_for).format(TimeText.dateTime(row.sendAt)),
                            outgoing = true,
                            onClick = { scheduledDialog = row.id },
                            onLongClick = { scheduledDialog = row.id },
                        )
                    }
                }
                item { Column(Modifier.fillMaxWidth().padding(bottom = Space.sm)) {} }
            }
        }
    }

    selectingText?.let { body ->
        AlertDialog(
            onDismissRequest = { selectingText = null },
            containerColor = c.bg, modifier = Modifier.outlineIfBlack(AlertDialogDefaults.shape),
            title = { Text(stringResource(R.string.action_select_text), style = AppType.md, color = c.text) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    Text(stringResource(R.string.select_text_hint), style = AppType.sm, color = c.textMuted)
                    Spacer(Modifier.height(Space.md))
                    SelectionContainer(Modifier.testTag("select-text")) { Text(body, style = AppType.base, color = c.text) }
                }
            },
            confirmButton = { TextButton(onClick = { selectingText = null }) { Text(stringResource(R.string.action_done), color = c.accent) } },
        )
    }
    if (attaching) {
        AttachContactDialog(
            onPick = { card -> draft = listOf(draft.trim(), card).filter { it.isNotEmpty() }.joinToString("\n"); attaching = false },
            onDismiss = { attaching = false },
        )
    }
    if (pickingTime) {
        DateTimePickers(initial = scheduledAt, onPicked = { at ->
            pickingTime = false
            if (at > System.currentTimeMillis()) scheduledAt = at else Toast.makeText(context, R.string.error_schedule_past, Toast.LENGTH_SHORT).show()
        }, onDismiss = { pickingTime = false })
    }
    scheduledDialog?.let { id ->
        val row = scheduled.firstOrNull { it.id == id }
        AlertDialog(
            onDismissRequest = { scheduledDialog = null },
            containerColor = c.bg, modifier = Modifier.outlineIfBlack(AlertDialogDefaults.shape),
            text = { Text(row?.let { stringResource(R.string.scheduled_hint).format(TimeText.dateTime(it.sendAt)) } ?: "", color = c.text) },
            confirmButton = { TextButton(onClick = { vm.sendScheduledNow(id); scheduledDialog = null }) { Text(stringResource(R.string.action_send_now), color = c.accent) } },
            dismissButton = {
                androidx.compose.foundation.layout.Row {
                    TextButton(onClick = { vm.cancelScheduled(id); scheduledDialog = null }) { Text(stringResource(R.string.action_cancel_scheduled), color = c.danger) }
                    TextButton(onClick = { scheduledDialog = null }) { Text(stringResource(R.string.action_keep), color = c.accent) }
                }
            },
        )
    }

    if (whyHere) {
        WhyHereDialog(
            category = ui.category, source = ui.categorySource, reason = ui.categoryReason,
            onMove = { whyHere = false; moveSheet = true },
            onDismiss = { whyHere = false },
        )
    }
    if (moveSheet) {
        MoveToSheet(count = 1, currentCategory = ui.category.ifBlank { null }, onDismiss = { moveSheet = false }, families = listOf(ui.family)) { cat, future ->
            moveSheet = false; vm.move(cat, future)
        }
    }
    if (confirmDeleteChat) {
        ConfirmDialog(stringResource(R.string.confirm_delete_threads).format(1), stringResource(R.string.action_delete), onConfirm = { confirmDeleteChat = false; vm.deleteChat(); onBack() }, onDismiss = { confirmDeleteChat = false })
    }
    if (confirmDeleteMessages) {
        ConfirmDialog(stringResource(R.string.confirm_delete_messages).format(selected.size), stringResource(R.string.action_delete), onConfirm = { confirmDeleteMessages = false; vm.deleteSelected() }, onDismiss = { confirmDeleteMessages = false })
    }
    if (confirmBlock) {
        ConfirmDialog(stringResource(R.string.confirm_block), stringResource(R.string.action_block), onConfirm = { confirmBlock = false; vm.block(); onBack() }, onDismiss = { confirmBlock = false })
    }
}

private const val HIGHLIGHT_MS = 2_000L

/** Position of a message in the conversation list, counting the day separators drawn above it; -1 when absent. */
internal fun itemIndexOf(messages: List<MessageUi>, smsId: Long): Int {
    var index = 0
    var lastDay = -1L
    for (m in messages) {
        val day = TimeText.dayKey(m.date)
        if (day != lastDay) { lastDay = day; index++ }
        if (m.smsId == smsId) return index
        index++
    }
    return -1
}

/** Position of the bottom spacer, the last row of the list: every message, its day separators, then the scheduled sends. */
internal fun lastItemIndex(messages: List<MessageUi>, scheduledCount: Int): Int {
    if (messages.isEmpty()) return scheduledCount
    val separators = 1 + messages.map { TimeText.dayKey(it.date) }.zipWithNext().count { (a, b) -> a != b }
    return messages.size + separators + scheduledCount
}
