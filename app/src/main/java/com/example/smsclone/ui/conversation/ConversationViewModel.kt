package com.example.smsclone.ui.conversation

import android.provider.Telephony.Sms
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.smsclone.Graph
import com.example.smsclone.data.db.MessageMeta
import com.example.smsclone.data.db.ThreadMeta
import com.example.smsclone.data.sms.SenderNormalizer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class MessageUi(
    val smsId: Long,
    val body: String,
    val date: Long,
    val outgoing: Boolean,
    val failed: Boolean,
    val pending: Boolean,
    val otpCode: String?,
    val starred: Boolean,
)

data class ConversationUi(
    val displayName: String = "",
    val family: String = "",
    val isPhone: Boolean = false,
    val address: String = "",
    val category: String = "",
    val pinned: Boolean = false,
    val muted: Boolean = false,
    val archived: Boolean = false,
    val blocked: Boolean = false,
    val messages: List<MessageUi> = emptyList(),
    val loaded: Boolean = false,
)

@OptIn(ExperimentalCoroutinesApi::class)
class ConversationViewModel(val family: String) : ViewModel() {
    private val db = Graph.db
    private val store = Graph.store
    private val threads = Graph.threadActions
    private val messages = Graph.messageActions

    val selected = MutableStateFlow<Set<Long>>(emptySet())

    val ui: StateFlow<ConversationUi> = db.threads().observeByFamily(family)
        .flatMapLatest { threads ->
            val ids = threads.map { it.threadId }
            db.messages().observeForThreads(ids).map { metas -> threads to metas }
        }
        .map { (threads, metas) -> build(threads, metas.associateBy { it.smsId }) }
        .flowOn(Dispatchers.IO)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ConversationUi(family = family))

    init {
        io { Graph.ingest.markFamilyRead(family); Graph.notifier.cancel(family) }
    }

    fun send(text: String) {
        val address = ui.value.address.ifBlank { family }
        io { Graph.sender.send(address, text) }
    }

    fun retry(message: MessageUi) = io {
        store.delete(listOf(message.smsId))
        db.messages().delete(listOf(message.smsId))
        Graph.sender.send(ui.value.address.ifBlank { family }, message.body)
    }

    fun markRead() = io { Graph.ingest.markFamilyRead(family) }

    // ----- thread menu (S15m) -----
    fun togglePin() = io { threads.pin(listOf(family), !ui.value.pinned) }
    fun toggleMute() = io { threads.mute(listOf(family), !ui.value.muted) }
    fun archive() = io { threads.archive(listOf(family), true) }
    fun block() = io { threads.block(listOf(family), true) }
    fun deleteChat() = io { threads.delete(listOf(family)) }
    fun move(category: String, moveFuture: Boolean) = io { threads.move(listOf(family), category, moveFuture) }

    // ----- message selection (S16) -----
    fun toggle(smsId: Long) { selected.value = selected.value.let { if (smsId in it) it - smsId else it + smsId } }
    fun selectAll() { selected.value = ui.value.messages.map { it.smsId }.toSet() }
    fun clearSelection() { selected.value = emptySet() }
    fun selectedMessages(): List<MessageUi> = ui.value.messages.filter { it.smsId in selected.value }

    fun starSelected() {
        val rows = selectedMessages(); val on = rows.any { !it.starred }
        io { messages.star(rows.map { it.smsId }, on) }
        clearSelection()
    }
    fun copySelected() {
        val text = selectedMessages().sortedBy { it.date }.joinToString("\n\n") { it.body }
        messages.copy(text)
        clearSelection()
    }
    fun deleteSelected() {
        val ids = selected.value.toList()
        io { messages.delete(ids) }
        clearSelection()
    }
    fun copyCode(code: String) = messages.copy(code, sensitive = true)

    private fun io(block: suspend () -> Unit) = viewModelScope.launch(Dispatchers.IO) { block() }

    private fun build(threads: List<ThreadMeta>, metas: Map<Long, MessageMeta>): ConversationUi {
        val latest = threads.maxByOrNull { it.lastMessageAt }
        val sender = SenderNormalizer.normalize(latest?.address ?: family)
        val rows = store.forThreads(threads.map { it.threadId }).map { sms ->
            val meta = metas[sms.id]
            MessageUi(
                smsId = sms.id,
                body = sms.body,
                date = sms.date,
                outgoing = !sms.incoming,
                failed = sms.type == Sms.MESSAGE_TYPE_FAILED,
                pending = sms.type == Sms.MESSAGE_TYPE_OUTBOX || sms.type == Sms.MESSAGE_TYPE_QUEUED,
                otpCode = meta?.otpCode,
                starred = meta?.starred ?: false,
            )
        }
        return ConversationUi(
            displayName = latest?.displayName ?: SenderNormalizer.displayPhone(family),
            family = family,
            isPhone = sender.isPhone,
            address = if (sender.isPhone) sender.family else (latest?.address ?: family),
            category = latest?.category ?: "",
            pinned = threads.any { it.pinned },
            muted = threads.any { it.muted },
            archived = threads.any { it.archived },
            blocked = threads.any { it.blocked },
            messages = rows,
            loaded = true,
        )
    }

    class Factory(private val family: String) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T = ConversationViewModel(family) as T
    }
}
