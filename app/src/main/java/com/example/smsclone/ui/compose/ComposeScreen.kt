package com.example.smsclone.ui.compose

import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.example.smsclone.Graph
import com.example.smsclone.R
import com.example.smsclone.data.settings.GroupMode
import com.example.smsclone.data.sms.SenderNormalizer
import com.example.smsclone.domain.ContactResolver
import com.example.smsclone.ui.components.Composer
import com.example.smsclone.ui.components.EmptyState
import com.example.smsclone.ui.components.Recipient
import com.example.smsclone.ui.components.RecipientField
import com.example.smsclone.ui.components.RecipientSuggestions
import com.example.smsclone.ui.components.SubHeader
import com.example.smsclone.ui.theme.AppTheme
import com.example.smsclone.ui.theme.AppType
import com.example.smsclone.ui.theme.Size
import com.example.smsclone.ui.theme.Space
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun ComposeScreen(
    initialTo: String,
    initialBody: String,
    onBack: () -> Unit,
    onSent: (family: String) -> Unit,
    onSentMany: () -> Unit = onBack,
) {
    val c = AppTheme.colors
    var recipients by remember {
        mutableStateOf(initialTo.split(',', ';').filter { SenderNormalizer.isDialable(it) }.map { Recipient(null, SenderNormalizer.e164(it)) }.distinctBy { it.e164 })
    }
    var query by rememberSaveable { mutableStateOf("") }
    var matches by remember { mutableStateOf(emptyList<ContactResolver.Match>()) }
    var triedInvalid by remember { mutableStateOf(false) }
    var body by rememberSaveable { mutableStateOf(initialBody) }
    val groupMode by Graph.settings.prefs.map { it.groupMode }.collectAsState(initial = GroupMode.BULK)

    // Debounced contact search; numbers already chosen drop out of the list.
    LaunchedEffect(query, recipients) {
        if (query.isBlank()) { matches = emptyList(); return@LaunchedEffect }
        delay(120)
        val chosen = recipients.map { it.e164 }.toSet()
        matches = withContext(Dispatchers.IO) { Graph.contacts.search(query) }.filter { it.e164 !in chosen }
    }

    val typedDigits = query.count { it.isDigit() }
    val clearlyNotANumber = typedDigits > 0 && (query.any { !(it.isDigit() || it in "+ ()-") } || typedDigits > 15)
    val invalid = query.isNotBlank() && matches.isEmpty() && !SenderNormalizer.isDialable(query) && (triedInvalid || clearlyNotANumber)
    val canSend = recipients.isNotEmpty() || SenderNormalizer.isDialable(query)

    fun add(r: Recipient) {
        if (recipients.none { it.e164 == r.e164 }) recipients = recipients + r
        query = ""; triedInvalid = false
    }

    /** Turns what is typed into a chip: a dialable number as is, else the first contact match. False when neither works. */
    fun commitTyped(): Boolean = when {
        query.isBlank() -> true
        SenderNormalizer.isDialable(query) -> { add(Recipient(null, SenderNormalizer.e164(query))); true }
        matches.isNotEmpty() -> { matches.first().let { add(Recipient(it.name, it.e164)) }; true }
        else -> { triedInvalid = true; false }
    }

    Scaffold(
        containerColor = c.bg,
        topBar = { SubHeader(stringResource(R.string.title_new_message), onBack = onBack) },
        bottomBar = {
            Composer(
                value = body,
                onValueChange = { body = it },
                enabled = canSend,
                sendDescription = stringResource(R.string.action_send),
                onSend = {
                    if (!commitTyped() || recipients.isEmpty()) return@Composer
                    val text = body
                    val to = recipients.map { it.e164 }
                    when {
                        to.size == 1 -> {
                            Graph.scope.launch(Dispatchers.IO) { Graph.sender.send(to.first(), text) }
                            onSent(SenderNormalizer.normalize(to.first()).family)
                        }
                        // S28 Chat: one group thread, opened straight away like a single chat.
                        groupMode == GroupMode.CHAT -> {
                            Graph.scope.launch(Dispatchers.IO) { Graph.sender.sendGroup(to, text) }
                            onSent(SenderNormalizer.groupFamily(to))
                        }
                        else -> {
                            Graph.scope.launch(Dispatchers.IO) { to.forEach { Graph.sender.send(it, text) } }
                            onSentMany()
                        }
                    }
                },
            )
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).background(c.bg)) {
            RecipientField(
                recipients = recipients,
                query = query,
                onQueryChange = { query = it; triedInvalid = false },
                suggestionsOpen = matches.isNotEmpty(),
                invalid = invalid,
                onCommit = { commitTyped() },
                onRemove = { r -> recipients = recipients.filterNot { it.e164 == r.e164 } },
            )
            if (recipients.size > 1) {
                Text(
                    stringResource(if (groupMode == GroupMode.CHAT) R.string.group_hint_chat else R.string.group_hint_bulk),
                    style = AppType.sm, color = c.textMuted,
                    modifier = Modifier.padding(horizontal = Size.gutter, vertical = Space.sm),
                )
            }
            if (matches.isNotEmpty()) {
                RecipientSuggestions(matches, onPick = { add(Recipient(it.name, it.e164)) }, modifier = Modifier.fillMaxSize())
            } else {
                EmptyState(stringResource(R.string.empty_conversation), Modifier.fillMaxSize())
            }
        }
    }
}
