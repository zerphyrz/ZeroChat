package me.rerere.rikkahub.ui.pages.zero

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import me.rerere.ai.core.MessageRole
import me.rerere.ai.ui.UIMessage
import me.rerere.ai.ui.UIMessagePart
import me.rerere.rikkahub.data.ai.tools.AskUserAnswer
import me.rerere.rikkahub.data.ai.tools.AskUserAnswerPayload
import me.rerere.rikkahub.data.ai.tools.parseAskUserQuestionnaire
import me.rerere.rikkahub.data.ai.tools.toJsonElement
import me.rerere.rikkahub.data.datastore.SettingsStore
import me.rerere.rikkahub.data.datastore.findProvider
import me.rerere.rikkahub.data.datastore.getCurrentAssistant
import me.rerere.rikkahub.data.datastore.resolveConversationContext
import me.rerere.rikkahub.data.model.SpontaneousMessageMode
import me.rerere.rikkahub.data.model.Assistant
import me.rerere.rikkahub.data.model.AssistantAffectScope
import me.rerere.rikkahub.data.model.Avatar
import me.rerere.rikkahub.data.model.replaceRegexes
import me.rerere.rikkahub.navigation.ChatRouteTarget
import me.rerere.rikkahub.service.ChatPersistenceMode
import me.rerere.rikkahub.service.ChatService
import me.rerere.rikkahub.service.zero.ContactPhotos
import me.rerere.rikkahub.service.zero.PhotoSource
import me.rerere.rikkahub.service.zero.ReplyLength
import me.rerere.rikkahub.service.zero.ReplyWarmup
import me.rerere.rikkahub.service.zero.StarredMessage
import me.rerere.rikkahub.service.zero.ZeroChatState
import me.rerere.rikkahub.service.zero.ZeroChatStore
import me.rerere.rikkahub.service.zero.ZeroMessenger
import me.rerere.rikkahub.service.zero.toggle
import me.rerere.rikkahub.service.zero.typingDelayMillis
import me.rerere.rikkahub.service.zero.withReplyQuote
import me.rerere.rikkahub.ui.hooks.writeStringPreference
import java.io.File
import kotlin.uuid.Uuid

data class ZeroChatUiState(
    val contactId: Uuid? = null,
    val name: String = "",
    val avatar: Avatar = Avatar.Dummy,
    val bubbles: List<ChatBubble> = emptyList(),
    val typing: Boolean = false,
    /** The last message got no answer and nothing is running. */
    val unanswered: Boolean = false,
    val loaded: Boolean = false,
    val starred: Set<String> = emptySet(),
    val pinnedKey: String? = null,
    val muted: Boolean = false,
    val disappearingSeconds: Long = 0,
    val theme: Int = 0,
    val textLikeAPerson: Boolean = true,
    val roleplay: Boolean = false,
    val scene: String = "",
    val thinks: Boolean = false,
    val textsFirst: Boolean = false,
    val replyLength: ReplyLength = ReplyLength.NATURAL,
    val photoSource: PhotoSource = PhotoSource.FREE,
    val look: String = "",
) {
    val pinned: ChatBubble? get() = pinnedKey?.let { key -> bubbles.firstOrNull { it.key == key } }
}

/** [known] messages show in full; other replies show only their first [shown] bubbles. */
private data class Reveal(val known: Set<Uuid> = emptySet(), val shown: Map<Uuid, Int> = emptyMap()) {
    fun count(message: UIMessage): Int? = if (message.id in known) null else shown[message.id] ?: 0
}

private data class Live(val replying: Boolean, val generating: Boolean, val loaded: Boolean)

class ZeroChatVM(
    id: String,
    private val app: Application,
    private val settingsStore: SettingsStore,
    private val chatService: ChatService,
    private val messenger: ZeroMessenger,
    private val store: ZeroChatStore,
    private val warmup: ReplyWarmup,
    private val photos: ContactPhotos,
) : ViewModel() {
    val conversationId: Uuid = Uuid.parse(id)
    private val chatKey = conversationId.toString()
    private val conversation = chatService.getConversationFlow(conversationId)
    private val loaded = MutableStateFlow(false)

    private val reveal = MutableStateFlow(Reveal())

    val errors: SharedFlow<Throwable> = chatService.errorFlow
    var attachments by mutableStateOf<List<UIMessagePart>>(emptyList())
    var consumedTarget: ChatRouteTarget? = null
    val draft: String = store.state.value.drafts[chatKey].orEmpty()

    private val live = combine(
        messenger.replying,
        chatService.getGenerationJobStateFlow(conversationId),
        loaded,
    ) { replying, job, ready -> Live(conversationId in replying, job != null, ready) }.distinctUntilChanged()

    /** The contact and the visible messages, with the contact's display-only text rules applied. */
    private val chat = combine(conversation, settingsStore.settingsFlow) { chat, settings ->
        val contact = settings.assistants.firstOrNull { it.id == chat.assistantId } ?: settings.getCurrentAssistant()
        contact to chat.currentMessages.map { it.prepared(contact) }
    }

    val state: StateFlow<ZeroChatUiState> = combine(
        chat,
        live,
        messenger.outbox.map { it[conversationId].orEmpty() }.distinctUntilChanged(),
        reveal,
        store.state,
    ) { (contact, messages), live, outbox, reveal, local ->
        val busy = live.replying || live.generating
        val hidden = nextHidden(messages, live.generating, reveal, local.splits(contact.id)) != null
        val last = messages.lastOrNull()
        val bubbles = if (!live.loaded) emptyList() else buildBubbles(
            messages, contact.name.ifBlank { "Zero" }, outbox, local.splits(contact.id), replying = live.replying,
            shown = reveal::count,
        )
        ZeroChatUiState(
            contactId = contact.id,
            name = contact.name.ifBlank { "Zero" },
            avatar = contact.avatar,
            bubbles = bubbles,
            typing = live.loaded && (live.replying || hidden || (live.generating && last?.role != MessageRole.USER)),
            unanswered = live.loaded && !busy && outbox.isEmpty() && last != null && !hidden && !answered(last),
            loaded = live.loaded,
            starred = local.starred.mapTo(mutableSetOf()) { it.key },
            pinnedKey = local.pinnedBubbles[chatKey],
            muted = contact.id.toString() in local.muted,
            disappearingSeconds = local.disappearingSeconds[chatKey] ?: 0,
            theme = local.chatTheme,
            textLikeAPerson = local.textLikeAPerson,
            roleplay = local.roleplays(contact.id),
            scene = local.scenes[contact.id.toString()].orEmpty(),
            thinks = contact.thinkingBudget != 0,
            replyLength = local.replyLength,
            photoSource = local.photoSource,
            look = local.looks[contact.id.toString()].orEmpty(),
            textsFirst = contact.enableSpontaneous,
        )
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.Eagerly, ZeroChatUiState())

    init {
        // Only the newest reply makes its photo by itself; older missing ones wait for a tap.
        viewModelScope.launch {
            state.map { now ->
                val last = now.bubbles.lastOrNull { !it.mine }?.messageId
                now.bubbles.filter { it.photo != null && it.messageId == last }.map { it.photo to it.image }
            }.distinctUntilChanged().collect { wanted ->
                wanted.forEach { (photo, image) -> loadPhoto(photo, image, again = false) }
            }
        }
        chatService.addConversationReference(conversationId)
        app.writeStringPreference("lastConversationId", chatKey)
        viewModelScope.launch {
            chatService.initializeConversation(conversationId)
            store.state.value.disappearingSeconds[chatKey]?.let { seconds ->
                conversation.value.withoutExpired(seconds, System.currentTimeMillis())
                    ?.let { chatService.replaceConversationHistory(conversationId, it) }
            }
            // Whatever is already there when the chat opens is old news, except a reply being written now.
            val generating = chatService.isGenerating(conversationId)
            val messages = conversation.value.currentMessages
            reveal.value = Reveal(known = messages.dropLast(if (generating) 1 else 0).mapTo(mutableSetOf()) { it.id })
            loaded.value = true
            warmUp()
            revealReplies()
        }
    }

    override fun onCleared() {
        chatService.removeConversationReference(conversationId)
    }

    fun ensureMode(mode: ChatPersistenceMode) = chatService.ensureConversationPersistenceMode(conversationId, mode)

    fun markRead(state: ZeroChatUiState) {
        val last = state.bubbles.lastOrNull { it.messageId != null } ?: return
        if (last.key == lastSeen) return
        lastSeen = last.key
        store.markRead(conversationId, last.key)
    }

    private var lastSeen: String? = null

    fun saveDraft(text: String) = store.update {
        it.copy(drafts = if (text.isBlank()) it.drafts - chatKey else it.drafts + (chatKey to text))
    }

    fun typing() {
        messenger.userTyping(conversationId)
        warmUp()
    }

    private fun warmUp() {
        val settings = settingsStore.settingsFlow.value
        warmup.warm(settings.resolveConversationContext(conversation.value).chatModel?.findProvider(settings.providers))
    }

    fun send(text: String, attachments: List<UIMessagePart>, replyTo: ChatBubble?) {
        // A question asked by the contact is answered by simply typing.
        val question = state.value.bubbles.lastOrNull { it.approval?.question == true }?.approval
        if (question != null && attachments.isEmpty() && text.isNotBlank()) {
            answer(question, approved = true, text = answerPayload(question.details, text.trim()))
            return
        }
        val parts = attachments + listOfNotNull(
            withReplyQuote(replyTo?.summary, text.trim()).takeIf { text.isNotBlank() }?.let { UIMessagePart.Text(it) }
        )
        if (parts.isNotEmpty()) messenger.send(conversationId, parts)
    }

    fun answer(approval: BubbleApproval, approved: Boolean, text: String? = null) {
        viewModelScope.launch {
            chatService.handleToolApproval(
                conversationId, approval.toolCallId, approved,
                reason = if (approved) "" else "The user said no.",
                answer = text,
            )
        }
    }

    /** Tries again after an error, or asks for a different reply. */
    fun retry() {
        val last = conversation.value.currentMessages.lastOrNull() ?: return
        if (last.role == MessageRole.USER) messenger.retry(conversationId)
        else chatService.regenerateAtMessage(conversationId, last)
    }

    fun regenerate(bubble: ChatBubble) {
        val message = conversation.value.currentMessages.firstOrNull { it.id == bubble.messageId } ?: return
        chatService.regenerateAtMessage(conversationId, message)
    }

    fun stop() {
        chatService.stopGeneration(conversationId)
        // Show everything that already arrived instead of leaving it hidden.
        reveal.update { it.copy(known = it.known + conversation.value.currentMessages.map { m -> m.id }) }
    }

    /** Only the newest message can be edited; the reply to it is written again. */
    fun canEdit(bubble: ChatBubble): Boolean =
        bubble.mine && bubble.text.isNotEmpty() && bubble.messageId != null &&
            bubble.messageId == conversation.value.currentMessages.lastOrNull { it.role == MessageRole.USER }?.id

    fun edit(bubble: ChatBubble, text: String) {
        val message = conversation.value.currentMessages.firstOrNull { it.id == bubble.messageId } ?: return
        if (text.isBlank()) return
        viewModelScope.launch {
            val parts = message.parts.filterNot { it is UIMessagePart.Text } +
                UIMessagePart.Text(withReplyQuote(bubble.quote?.text, text.trim()))
            chatService.editMessage(conversationId, message.id, parts)
            conversation.value.currentMessages.lastOrNull { it.role == MessageRole.USER }
                ?.let { chatService.regenerateAtMessage(conversationId, it) }
        }
    }

    fun delete(bubbles: List<ChatBubble>) {
        viewModelScope.launch {
            val split = store.state.value.splits(conversation.value.assistantId)
            val before = conversation.value
            val after = before.withoutBubbles(bubbles, split)
            // Remaining bubbles of a shortened message move up, so their count has to follow.
            reveal.update {
                it.copy(shown = it.shown.mapValues { (id, count) ->
                    count - bubbles.count { b -> b.messageId == id && b.index < count }
                })
            }
            val sameLength = after.messageNodes.size == before.messageNodes.size
            chatService.replaceConversationHistory(conversationId, if (sameLength) after else after.forgetSummary())
            removePhotos(bubbles)
            val keys = bubbles.map { it.key }.toSet()
            store.update { local ->
                local.copy(
                    starred = local.starred.filterNot { it.key in keys },
                    pinnedBubbles = if (local.pinnedBubbles[chatKey] in keys) local.pinnedBubbles - chatKey else local.pinnedBubbles,
                )
            }
        }
    }

    fun clear() {
        val bubbles = state.value.bubbles
        viewModelScope.launch {
            chatService.stopGeneration(conversationId)
            chatService.replaceConversationHistory(
                conversationId, conversation.value.copy(messageNodes = emptyList(), title = "").forgetSummary(),
            )
            removePhotos(bubbles)
            forgetLocal()
        }
    }

    /** A deleted message takes its photo with it. */
    private fun removePhotos(bubbles: List<ChatBubble>) = photos.remove(
        bubbles.mapNotNull { b -> b.image?.takeIf { b.photo != null }?.let { File(it.removePrefix("file://")) } }
    )

    fun deleteChat() {
        removePhotos(state.value.bubbles)
        chatService.deleteConversation(conversation.value)
        forgetLocal()
    }

    private fun forgetLocal() = store.update {
        it.copy(
            pinnedBubbles = it.pinnedBubbles - chatKey,
            starred = it.starred.filterNot { star -> star.conversationId == chatKey },
            drafts = it.drafts - chatKey,
        )
    }

    fun star(bubbles: List<ChatBubble>) = store.update { local ->
        val name = state.value.name
        val have = local.starred.mapTo(mutableSetOf()) { it.key }
        val keys = bubbles.map { it.key }.toSet()
        if (have.containsAll(keys)) {
            local.copy(starred = local.starred.filterNot { it.key in keys })
        } else {
            local.copy(starred = bubbles.filter { it.key !in have }
                .map { StarredMessage(it.key, chatKey, if (it.mine) "You" else name, it.summary, it.time) } + local.starred)
        }
    }

    fun pin(bubble: ChatBubble) = store.update { local ->
        if (local.pinnedBubbles[chatKey] == bubble.key) local.copy(pinnedBubbles = local.pinnedBubbles - chatKey)
        else local.copy(pinnedBubbles = local.pinnedBubbles + (chatKey to bubble.key))
    }

    fun toggleMute() = updateLocal { it.copy(muted = it.muted.toggle(conversation.value.assistantId.toString())) }
    fun setTheme(theme: Int) = updateLocal { it.copy(chatTheme = theme) }
    fun toggleThinking() {
        val contactId = conversation.value.assistantId
        settingsStore.enqueueUpdate { settings ->
            settings.copy(assistants = settings.assistants.map {
                if (it.id == contactId) it.copy(thinkingBudget = if (it.thinkingBudget == 0) -1 else 0) else it
            })
        }
    }

    /** Lets the contact start a conversation now and then; the schedule can be changed in the contact's settings. */
    fun toggleTextsFirst() {
        val contactId = conversation.value.assistantId
        settingsStore.enqueueUpdate { settings ->
            settings.copy(assistants = settings.assistants.map {
                if (it.id == contactId) {
                    it.copy(enableSpontaneous = !it.enableSpontaneous, spontaneousMessageMode = SpontaneousMessageMode.CONTINUE_ONLY)
                } else it
            })
        }
    }

    fun savePhoto(bubble: ChatBubble, picture: String, done: (Boolean) -> Unit) {
        bubble.image?.let { photos.save(File(it.removePrefix("file://")), picture, done) }
    }

    fun loadPhoto(bubble: ChatBubble) = loadPhoto(bubble.photo, bubble.image, again = true)

    private fun loadPhoto(photo: String?, image: String?, again: Boolean) {
        if (photo != null && image != null) photos.request(File(image.removePrefix("file://")), photo, again)
    }

    fun setLook(text: String) = updateLocal {
        val key = conversation.value.assistantId.toString()
        it.copy(looks = if (text.isBlank()) it.looks - key else it.looks + (key to text.trim()))
    }

    fun setPhotoKey(source: PhotoSource, key: String) = photos.setKey(source, key)
    fun setPhotoSource(source: PhotoSource) = updateLocal { it.copy(photoSource = source) }
    fun setReplyLength(length: ReplyLength) = updateLocal { it.copy(replyLength = length) }

    /** Everything on screen was already read, so switching how it is cut up must not hide any of it. */
    fun setRoleplay(on: Boolean, scene: String? = null) {
        reveal.update { it.copy(known = it.known + conversation.value.currentMessages.map { m -> m.id }) }
        val contact = conversation.value.assistantId.toString()
        updateLocal {
            it.copy(
                roleplay = if (on) it.roleplay + contact else it.roleplay - contact,
                scenes = when {
                    scene == null -> it.scenes
                    scene.isBlank() -> it.scenes - contact
                    else -> it.scenes + (contact to scene.trim())
                },
            )
        }
    }

    fun toggleTexting() = updateLocal { it.copy(textLikeAPerson = !it.textLikeAPerson) }
    fun setDisappearing(seconds: Long) = updateLocal {
        it.copy(
            disappearingSeconds = if (seconds == 0L) it.disappearingSeconds - chatKey
            else it.disappearingSeconds + (chatKey to seconds)
        )
    }

    private fun updateLocal(transform: (ZeroChatState) -> ZeroChatState) = store.update(transform)

    /** Hands out new reply bubbles one at a time, at the speed someone could have typed them. */
    private suspend fun revealReplies() {
        var last = System.currentTimeMillis()
        val waiting = combine(chat, live, reveal, store.state) { (contact, messages), live, reveal, local ->
            nextHidden(messages, live.generating, reveal, local.splits(contact.id))
        }
        while (true) {
            val (message, piece) = waiting.filterNotNull().first()
            val wait = if (store.state.value.splits(conversation.value.assistantId)) typingDelayMillis(piece.text) else 0
            delay((last + wait - System.currentTimeMillis()).coerceIn(0, wait))
            reveal.update { it.copy(shown = it.shown + (message to (it.shown[message] ?: 0) + 1)) }
            last = System.currentTimeMillis()
        }
    }

    private fun nextHidden(
        messages: List<UIMessage>, generating: Boolean, reveal: Reveal, split: Boolean,
    ): Pair<Uuid, BubblePiece>? {
        messages.forEachIndexed { index, message ->
            if (message.role != MessageRole.ASSISTANT) return@forEachIndexed
            val count = reveal.count(message) ?: return@forEachIndexed
            val pieces = message.bubblePieces(split)
            // The last piece may still be growing. One long message is shown while it grows instead.
            val ready = if (split && generating && index == messages.lastIndex) pieces.size - 1 else pieces.size
            if (count < ready) return message.id to pieces[count]
        }
        return null
    }

    private fun answered(last: UIMessage): Boolean = when (last.role) {
        MessageRole.USER -> false
        MessageRole.ASSISTANT -> last.bubblePieces(split = false).isNotEmpty() || last.reaction() != null
        else -> false
    }

    /** Applies the contact's display-only text rules. */
    private fun UIMessage.prepared(contact: Assistant): UIMessage {
        if (contact.regexes.isEmpty()) return this
        val scope = if (role == MessageRole.USER) AssistantAffectScope.USER else AssistantAffectScope.ASSISTANT
        return copy(parts = parts.map { part ->
            if (part is UIMessagePart.Text) part.copy(text = part.text.replaceRegexes(contact, scope, visual = true)) else part
        })
    }
}

internal fun questionText(arguments: String): String =
    parseAskUserQuestionnaire(arguments)?.questions?.joinToString("\n\n") { question ->
        (listOf(question.question) + question.options.map { "• ${it.label}" }).joinToString("\n")
    } ?: "I have a question for you"

/** The typed text answers everything that was asked. */
private fun answerPayload(arguments: String, text: String): String = AskUserAnswerPayload(
    answers = parseAskUserQuestionnaire(arguments)?.questions.orEmpty()
        .map { AskUserAnswer(it.id, status = "answered", source = "custom", value = text) },
    dismissed = false,
).toJsonElement().toString()
