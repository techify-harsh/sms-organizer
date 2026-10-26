package com.example.smsclone.ui.conversation

import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PersistableBundle
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material3.Scaffold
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
import com.example.smsclone.ui.components.SubHeader
import com.example.smsclone.ui.theme.AppTheme
import com.example.smsclone.ui.theme.Space

@Composable
fun ConversationScreen(vm: ConversationViewModel, onBack: () -> Unit) {
    val c = AppTheme.colors
    val context = LocalContext.current
    val ui by vm.ui.collectAsStateWithLifecycle()
    var draft by remember { mutableStateOf("") }
    val listState = rememberLazyListState()

    LaunchedEffect(ui.messages.size) {
        if (ui.messages.isNotEmpty()) listState.animateScrollToItem(ui.messages.size + 1)
        vm.markRead()
    }

    Scaffold(
        containerColor = c.bg,
        topBar = {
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
                },
            )
        },
        bottomBar = {
            Composer(
                value = draft,
                onValueChange = { draft = it },
                onSend = { vm.send(draft); draft = "" },
                sendDescription = "${stringResource(R.string.action_send)} ${ui.displayName}",
            )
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
                            onCopyCode = { code ->
                                val clip = ClipData.newPlainText("code", code).apply {
                                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                        description.extras = PersistableBundle().apply { putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, true) }
                                    }
                                }
                                context.getSystemService(ClipboardManager::class.java).setPrimaryClip(clip)
                                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
                                    Toast.makeText(context, R.string.code_copied, Toast.LENGTH_SHORT).show()
                                }
                            },
                            onRetry = { vm.retry(m) },
                        )
                    }
                }
                item { Column(Modifier.fillMaxWidth().padding(bottom = Space.sm)) {} }
            }
        }
    }
}
