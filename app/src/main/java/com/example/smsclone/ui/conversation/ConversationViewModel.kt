package com.example.smsclone.ui.conversation

import android.provider.Telephony.Sms
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.smsclone.Graph
import com.example.smsclone.data.db.Category
import com.example.smsclone.data.db.MessageMeta
import com.example.smsclone.data.db.QuickReply
import com.example.smsclone.data.db.ScheduledSms
import com.example.smsclone.data.db.ThreadMeta
import com.example.smsclone.data.settings.Settings
import com.example.smsclone.data.sms.SenderNormalizer
import com.example.smsclone.domain.Classifier
import com.example.smsclone.domain.SenderTrust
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
    val delivery: String? = null,
    val subId: Int = -1,
    /** The sender ID this one message came from, exactly as received. */
    val address: String = "",
    /** This message's own warning (an OTP, link or bank wording from an unverified sender, an odd suffix), when the chat's banner does not already say it. */
    val trust: SenderTrust.Verdict? = null,
)

data class ConversationUi(
    val displayName: String = "",
    val family: String = "",
    val isPhone: Boolean = false,
    val address: String = "",
    val category: String = "",
    val categorySource: String = "",
    val categoryReason: String? = null,
    val pinned: Boolean = false,
    val muted: Boolean = false,
    val archived: Boolean = false,
    val blocked: Boolean = false,
    val messages: List<MessageUi> = emptyList(),
    /** How many incoming messages read like offers, when the "Move to Offers" banner should show; 0 otherwise. */
    val promoSuggestion: Int = 0,
    /** What the sender ID alone says (look-alike, no operator code), for the band under the header. */
    val trust: SenderTrust.Verdict = SenderTrust.Verdict(SenderTrust.Level.NONE),
    val loaded: Boolean = false,
)

@OptIn(ExperimentalCoroutinesApi::class)
class ConversationViewModel(val family: String) : ViewModel() {
    private val db = Graph.db
    private val store = Graph.store
    private val threads = Graph.threadActions
    private val messages = Graph.messageActions

    val selected = MutableStateFlow<Set<Long>>(emptySet())
    val scheduled: StateFlow<List<ScheduledSms>> = db.scheduled().observePendingForFamily(family)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val quickReplies: StateFlow<List<QuickReply>> = db.quickReplies().observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val prefs: StateFlow<Settings.Prefs> = Graph.settings.prefs.stateIn(viewModelScope, SharingStarted.Eagerly, Settings.Prefs())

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

    fun send(text: String, withSignature: Boolean = true, subId: Int? = null) {
        val address = ui.value.address.ifBlank { family }
        io { Graph.sender.send(address, signed(text, withSignature), subId) }
    }

    private suspend fun signed(text: String, withSignature: Boolean): String {
        val sig = if (withSignature) Graph.settings.prefsNow().signature.trim() else ""
        return if (sig.isEmpty()) text else "${text.trim()}\n$sig"
    }

    // ----- send later (S23) -----
    fun scheduleSend(text: String, at: Long) {
        val address = ui.value.address.ifBlank { family }
        io { Graph.scheduledSender.schedule(address, family, signed(text, true), at) }
    }
    fun sendScheduledNow(id: Long) = io { Graph.scheduledSender.fire(id) }
    fun cancelScheduled(id: Long) = io { Graph.scheduledSender.cancel(id) }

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
    /** "Keep in People" on the suggestion: a user rule for People, so the banner never comes back for this number. */
    fun keepInPeople() = move(Category.PERSONAL, moveFuture = true)
    fun moveToOffers() = move(Category.PROMOTIONS, moveFuture = true)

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
        val name = latest?.displayName ?: SenderNormalizer.displayPhone(family)
        val isContact = sender.isPhone && name != SenderNormalizer.displayPhone(family)
        val chatTrust = SenderTrust.assess(latest?.address ?: family, date = latest?.lastMessageAt, isContact = isContact)
        val rows = store.forThreads(threads.map { it.threadId }).map { sms ->
            val meta = metas[sms.id]
            val own = if (sms.incoming) SenderTrust.assess(sms.address, sms.body, sms.date, isContact) else null
            MessageUi(
                smsId = sms.id,
                body = sms.body,
                date = sms.date,
                outgoing = !sms.incoming,
                failed = sms.type == Sms.MESSAGE_TYPE_FAILED,
                pending = sms.type == Sms.MESSAGE_TYPE_OUTBOX || sms.type == Sms.MESSAGE_TYPE_QUEUED,
                otpCode = meta?.otpCode,
                starred = meta?.starred ?: false,
                delivery = meta?.delivery,
                subId = sms.subId,
                address = sms.address.trim(),
                trust = own?.takeIf { it.level != SenderTrust.Level.NONE && it.reason != chatTrust.reason },
            )
        }
        return ConversationUi(
            displayName = name,
            family = family,
            isPhone = sender.isPhone,
            address = if (sender.isPhone) sender.family else (latest?.address ?: family),
            category = latest?.category ?: "",
            categorySource = latest?.categorySource ?: "",
            categoryReason = latest?.categoryReason,
            pinned = threads.any { it.pinned },
            muted = threads.any { it.muted },
            archived = threads.any { it.archived },
            blocked = threads.any { it.blocked },
            messages = rows,
            promoSuggestion = Classifier.promoSuggestionCount(
                sender, latest?.category ?: "", latest?.categorySource ?: "", rows.filter { !it.outgoing }.map { it.body },
            ),
            trust = chatTrust,
            loaded = true,
        )
    }

    class Factory(private val family: String) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T = ConversationViewModel(family) as T
    }
}
