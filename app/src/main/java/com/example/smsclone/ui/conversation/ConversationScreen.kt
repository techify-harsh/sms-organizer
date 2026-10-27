package com.example.smsclone.ui.conversation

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
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.smsclone.R
import com.example.smsclone.ui.TimeText
import com.example.smsclone.ui.components.Avatar
import com.example.smsclone.ui.components.Composer
import com.example.smsclone.ui.components.DateSeparator
import com.example.smsclone.ui.components.EmptyState
import com.example.smsclone.ui.components.HeaderIcon
import com.example.smsclone.ui.components.MessageBubble
import com.example.smsclone.ui.components.MoveToSheet
import com.example.smsclone.ui.components.SelectionHeader
import com.example.smsclone.ui.components.SubHeader
import com.example.smsclone.ui.inbox.ConfirmDialog
import com.example.smsclone.ui.theme.AppTheme
import com.example.smsclone.ui.theme.Space

@Composable
fun ConversationScreen(vm: ConversationViewModel, onBack: () -> Unit) {
    val c = AppTheme.colors
    val context = LocalContext.current
    val ui by vm.ui.collectAsStateWithLifecycle()
    val selected by vm.selected.collectAsStateWithLifecycle()
    var draft by remember { mutableStateOf("") }
    var menuOpen by remember { mutableStateOf(false) }
    var moveSheet by remember { mutableStateOf(false) }
    var confirmDeleteChat by remember { mutableStateOf(false) }
    var confirmDeleteMessages by remember { mutableStateOf(false) }
    var confirmBlock by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()
    val selecting = selected.isNotEmpty()

    BackHandler(enabled = selecting) { vm.clearSelection() }

    LaunchedEffect(ui.messages.size) {
        if (ui.messages.isNotEmpty()) listState.animateScrollToItem(ui.messages.size + 1)
        vm.markRead()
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
                    HeaderIcon(Icons.Default.Delete, stringResource(R.string.action_delete)) { confirmDeleteMessages = true }
                }
            } else {
                SubHeader(
                    title = ui.displayName,
                    onBack = onBack,
                    leading = { Avatar(ui.displayName, ui.family) },
                    actions = {
                        if (ui.isPhone) {
                            HeaderIcon(Icons.Default.Call, stringResource(R.string.action_call)) {
                                context.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:${ui.address}")))
                            }
                        }
                        Box {
                            HeaderIcon(Icons.Default.MoreVert, stringResource(R.string.action_more)) { menuOpen = true }
                            DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                                DropdownMenuItem(text = { Text(stringResource(R.string.action_move_to)) }, onClick = { menuOpen = false; moveSheet = true })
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
                Composer(
                    value = draft,
                    onValueChange = { draft = it },
                    onSend = { vm.send(draft); draft = "" },
                    sendDescription = "${stringResource(R.string.action_send)} ${ui.displayName}",
                )
            }
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).background(c.bg)) {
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
                        MessageBubble(
                            body = m.body,
                            stamp = "${TimeText.clock(m.date)}   ${if (m.outgoing) "" else ui.address}".trimEnd(),
                            outgoing = m.outgoing,
                            failed = m.failed,
                            pending = m.pending,
                            otpCode = m.otpCode,
                            starred = m.starred,
                            selected = m.smsId in selected,
                            onCopyCode = { code ->
                                vm.copyCode(code)
                                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) Toast.makeText(context, R.string.code_copied, Toast.LENGTH_SHORT).show()
                            },
                            onRetry = { vm.retry(m) },
                            onClick = { if (selecting) vm.toggle(m.smsId) },
                            onLongClick = { vm.toggle(m.smsId) },
                        )
                    }
                }
                item { Column(Modifier.fillMaxWidth().padding(bottom = Space.sm)) {} }
            }
        }
    }

    if (moveSheet) {
        MoveToSheet(count = 1, currentCategory = ui.category.ifBlank { null }, onDismiss = { moveSheet = false }) { cat, future ->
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
