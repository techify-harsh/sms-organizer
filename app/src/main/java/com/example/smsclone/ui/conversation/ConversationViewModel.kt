package com.example.smsclone.ui.conversation

import android.provider.Telephony.Sms
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.smsclone.Graph
import com.example.smsclone.data.db.ThreadMeta
import com.example.smsclone.data.sms.SenderNormalizer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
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
)

data class ConversationUi(
    val displayName: String = "",
    val family: String = "",
    val isPhone: Boolean = false,
    val address: String = "",
    val messages: List<MessageUi> = emptyList(),
    val loaded: Boolean = false,
)

@OptIn(ExperimentalCoroutinesApi::class)
class ConversationViewModel(val family: String) : ViewModel() {
    private val db = Graph.db
    private val store = Graph.store

    val ui: StateFlow<ConversationUi> = db.threads().observeByFamily(family)
        .flatMapLatest { threads ->
            val ids = threads.map { it.threadId }
            db.messages().observeForThreads(ids).map { metas -> threads to metas }
        }
        .map { (threads, metas) -> build(threads, metas.associateBy { it.smsId }) }
        .flowOn(Dispatchers.IO)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ConversationUi(family = family))

    init {
        viewModelScope.launch(Dispatchers.IO) {
            Graph.ingest.markFamilyRead(family)
            Graph.notifier.cancel(family)
        }
    }

    fun send(text: String) {
        val address = ui.value.address.ifBlank { family }
        viewModelScope.launch(Dispatchers.IO) { Graph.sender.send(address, text) }
    }

    fun retry(message: MessageUi) {
        viewModelScope.launch(Dispatchers.IO) {
            store.delete(listOf(message.smsId))
            db.messages().delete(listOf(message.smsId))
            Graph.sender.send(ui.value.address.ifBlank { family }, message.body)
        }
    }

    fun markRead() {
        viewModelScope.launch(Dispatchers.IO) { Graph.ingest.markFamilyRead(family) }
    }

    private fun build(threads: List<ThreadMeta>, metas: Map<Long, com.example.smsclone.data.db.MessageMeta>): ConversationUi {
        val latest = threads.maxByOrNull { it.lastMessageAt }
        val sender = SenderNormalizer.normalize(latest?.address ?: family)
        val rows = store.forThreads(threads.map { it.threadId }).map { sms ->
            MessageUi(
                smsId = sms.id,
                body = sms.body,
                date = sms.date,
                outgoing = !sms.incoming,
                failed = sms.type == Sms.MESSAGE_TYPE_FAILED,
                pending = sms.type == Sms.MESSAGE_TYPE_OUTBOX || sms.type == Sms.MESSAGE_TYPE_QUEUED,
                otpCode = metas[sms.id]?.otpCode,
            )
        }
        return ConversationUi(
            displayName = latest?.displayName ?: SenderNormalizer.displayPhone(family),
            family = family,
            isPhone = sender.isPhone,
            address = if (sender.isPhone) sender.family else (latest?.address ?: family),
            messages = rows,
            loaded = true,
        )
    }

    class Factory(private val family: String) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : androidx.lifecycle.ViewModel> create(modelClass: Class<T>): T = ConversationViewModel(family) as T
    }
}
