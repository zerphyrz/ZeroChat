package me.rerere.rikkahub.ui.pages.zero

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import me.rerere.ai.core.MessageRole
import me.rerere.rikkahub.data.datastore.SettingsStore
import me.rerere.rikkahub.data.datastore.getAssistantById
import me.rerere.rikkahub.data.model.Assistant
import me.rerere.rikkahub.data.model.Avatar
import me.rerere.rikkahub.data.model.Conversation
import me.rerere.rikkahub.data.repository.ConversationRepository
import me.rerere.rikkahub.service.ChatService
import me.rerere.rikkahub.service.zero.DEFAULT_APP_NAME
import me.rerere.rikkahub.service.zero.ContactPhotos
import me.rerere.rikkahub.service.zero.ContactRemover
import me.rerere.rikkahub.service.zero.PhotoSource
import me.rerere.rikkahub.service.zero.ReplyLength
import me.rerere.rikkahub.service.zero.StarredMessage
import me.rerere.rikkahub.service.zero.ZeroChatState
import me.rerere.rikkahub.service.zero.ZeroChatStore
import me.rerere.rikkahub.service.zero.ZeroMessenger
import me.rerere.rikkahub.service.zero.toggle
import java.util.concurrent.ConcurrentHashMap
import kotlin.uuid.Uuid

data class HomeChat(
    val contactId: String,
    val conversationId: String?,
    val name: String,
    val avatar: Avatar,
    val last: ChatBubble? = null,
    val draft: String = "",
    val time: Long = 0,
    val unread: Int = 0,
    val typing: Boolean = false,
    val pinned: Boolean = false,
    val muted: Boolean = false,
    val favorite: Boolean = false,
    val archived: Boolean = false,
    val locked: Boolean = false,
    val tags: Set<String> = emptySet(),
)

data class ZeroHomeState(
    val loaded: Boolean = false,
    val chats: List<HomeChat> = emptyList(),
    /** Tag id to name, shown as extra filters. */
    val lists: List<Pair<String, String>> = emptyList(),
    val myName: String = "",
    val myAvatar: Avatar = Avatar.Dummy,
    val thought: String = "",
    val appName: String = DEFAULT_APP_NAME,
    val updatesSeen: Boolean = false,
    val replyLength: ReplyLength = ReplyLength.NATURAL,
    val photoSource: PhotoSource = PhotoSource.FREE,
    val coreInstructions: String = "",
    val starred: List<StarredMessage> = emptyList(),
    /** The contact behind the "Ask" button: the first one in the user's list. */
    val main: HomeChat? = null,
) {
    val open: List<HomeChat> get() = chats.filterNot { it.locked || it.archived }
    val mainName: String get() = main?.name ?: "Zero"
}

data class FoundMessage(val conversationId: String, val name: String, val text: String, val time: Long)

data class PastChat(val id: String, val title: String, val time: Long, val current: Boolean)

@OptIn(ExperimentalCoroutinesApi::class, FlowPreview::class)
class ZeroHomeVM(
    private val settingsStore: SettingsStore,
    private val conversations: ConversationRepository,
    private val chatService: ChatService,
    private val messenger: ZeroMessenger,
    private val store: ZeroChatStore,
    private val photos: ContactPhotos,
    private val contacts: ContactRemover,
) : ViewModel() {
    private data class Preview(val updated: Long, val split: Boolean, val bubbles: List<ChatBubble>, val title: String)

    private val previews = ConcurrentHashMap<Uuid, Preview>()

    private val heads = conversations.getConversationHeads()

    val state: StateFlow<ZeroHomeState> = combine(
        settingsStore.settingsFlow.filter { !it.init },
        heads,
        store.state,
        combine(messenger.replying, chatService.getConversationJobs()) { replying, jobs -> replying + jobs.filterValues { it != null }.keys },
        messenger.outbox,
    ) { settings, heads, local, busy, outbox ->
        val latest = heads.groupBy { it.assistantId }.mapValues { (_, chats) -> chats.maxBy { it.updateAt } }
        val lockedChats = heads.filter { it.assistantId.toString() in local.locked }.mapTo(mutableSetOf()) { it.id.toString() }
        val chats = settings.assistants.map { contact ->
            val head = latest[contact.id]
            val name = contact.name.ifBlank { "Zero" }
            val id = contact.id.toString()
            val preview = head?.let { preview(it, name, local.splits(contact.id)) }
            val waiting = head?.let { outbox[it.id] }.orEmpty()
            val bubbles = preview?.bubbles.orEmpty() +
                buildBubbles(emptyList(), name, waiting, split = false, replying = false, shown = { null })
            HomeChat(
                contactId = id,
                conversationId = head?.id?.toString(),
                name = name,
                avatar = contact.avatar,
                last = bubbles.lastOrNull(),
                draft = head?.let { local.drafts[it.id.toString()] }.orEmpty(),
                time = bubbles.lastOrNull()?.time ?: 0,
                unread = head?.let { unreadCount(bubbles, local.lastRead[it.id.toString()]) } ?: 0,
                typing = head?.id in busy,
                pinned = id in local.pinned,
                muted = id in local.muted,
                favorite = id in local.favorites,
                archived = id in local.archived,
                locked = id in local.locked,
                tags = contact.tags.mapTo(mutableSetOf()) { it.toString() },
            )
        }
        ZeroHomeState(
            loaded = true,
            chats = chats.sortedWith(compareByDescending<HomeChat> { it.pinned }.thenByDescending { it.time }),
            lists = settings.assistantTags.map { it.id.toString() to it.name },
            myName = settings.displaySetting.userNickname,
            myAvatar = settings.displaySetting.userAvatar,
            thought = local.thought,
            appName = local.appName,
            updatesSeen = local.updatesSeen,
            replyLength = local.replyLength,
            photoSource = local.photoSource,
            coreInstructions = local.coreInstructions,
            starred = local.starred.filterNot { it.conversationId in lockedChats },
            main = chats.firstOrNull(),
        )
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ZeroHomeState())

    val query = MutableStateFlow("")
    val found: StateFlow<List<FoundMessage>> = query.debounce(250).mapLatest { text ->
        if (text.trim().length < 2) emptyList() else search(text.trim())
    }.flowOn(Dispatchers.IO).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private suspend fun preview(head: Conversation, name: String, split: Boolean): Preview {
        val updated = head.updateAt.toEpochMilli()
        previews[head.id]?.takeIf { it.updated == updated && it.split == split }?.let { return it }
        val messages = conversations.getConversationById(head.id)?.currentMessages.orEmpty().takeLast(12)
        return Preview(updated, split, buildBubbles(messages, name, emptyList(), split, false) { null }, head.title)
            .also { previews[head.id] = it }
    }

    private suspend fun search(text: String): List<FoundMessage> {
        val settings = settingsStore.settingsFlow.value
        val hidden = store.state.value.locked
        return conversations.findConversations(text).mapNotNull { chat ->
            val contact = settings.getAssistantById(chat.assistantId) ?: return@mapNotNull null
            if (contact.id.toString() in hidden) return@mapNotNull null
            // The database matches raw storage, so check the text people can actually see.
            val message = chat.currentMessages.lastOrNull {
                (it.role == MessageRole.USER || it.role == MessageRole.ASSISTANT) && it.toContentText().contains(text, ignoreCase = true)
            } ?: return@mapNotNull null
            val content = message.toContentText()
            val at = content.indexOf(text, ignoreCase = true)
            FoundMessage(
                chat.id.toString(), contact.name.ifBlank { "Zero" },
                (if (at > 24) "…" else "") + content.substring((at - 24).coerceAtLeast(0)).replace('\n', ' '),
                message.createdAt.epochMillis(),
            )
        }
    }

    /** Selects the contact first, because a new chat belongs to whoever is selected. */
    fun open(contactId: String, conversationId: String?, then: (Uuid) -> Unit) {
        viewModelScope.launch {
            val contact = Uuid.parse(contactId)
            settingsStore.updateAssistant(contact)
            if (!store.isLocked(contact)) settingsStore.markAssistantUsed(contact) // shows up in the launcher shortcuts
            then(conversationId?.let(Uuid::parse) ?: Uuid.random())
        }
    }

    fun openFound(message: FoundMessage, then: (Uuid) -> Unit) {
        viewModelScope.launch {
            val id = Uuid.parse(message.conversationId)
            conversations.getConversationById(id)?.let { settingsStore.updateAssistant(it.assistantId) }
            then(id)
        }
    }

    fun addContact(name: String, then: (String) -> Unit) {
        viewModelScope.launch {
            val contact = newContact(name)
            settingsStore.update { it.copy(assistants = it.assistants + contact) }
            then(contact.id.toString())
        }
    }

    fun readAll() = markRead(state.value.chats)
    fun markRead(chats: Collection<HomeChat>) = store.update { local ->
        local.copy(lastRead = local.lastRead + chats.mapNotNull { chat ->
            val id = chat.conversationId ?: return@mapNotNull null
            chat.last?.let { id to it.key }
        })
    }

    fun toggle(chats: Collection<HomeChat>, field: ContactFlag) = store.update { local ->
        chats.fold(local) { state, chat -> field.apply(state, chat.contactId) }
    }

    fun setThought(text: String) = store.update { it.copy(thought = text.take(140)) }

    fun setCoreInstructions(text: String) = store.update { it.copy(coreInstructions = text) }

    fun setAppName(name: String) = store.update { it.copy(appName = name) }
    fun setReplyLength(length: ReplyLength) = store.update { it.copy(replyLength = length) }
    fun setPhotoKey(source: PhotoSource, key: String) = photos.setKey(source, key)
    fun setPhotoSource(source: PhotoSource) = store.update { it.copy(photoSource = source) }
    fun updatesSeen() = store.update { it.copy(updatesSeen = true) }

    fun setProfileName(name: String) = settingsStore.enqueueUpdate {
        it.copy(displaySetting = it.displaySetting.copy(userNickname = name))
    }

    fun setAvatar(avatar: Avatar) = settingsStore.enqueueUpdate {
        it.copy(displaySetting = it.displaySetting.copy(userAvatar = avatar))
    }

    fun unstar(message: StarredMessage) = store.update { it.copy(starred = it.starred - message) }

    /** Deletes every conversation with these contacts; the contacts themselves stay. */
    fun deleteChats(chats: Collection<HomeChat>) {
        viewModelScope.launch {
            val ids = chats.map { Uuid.parse(it.contactId) }.toSet()
            conversations.getConversationHeads().first().filter { it.assistantId in ids }.forEach(chatService::deleteConversation)
        }
    }

    fun deleteContacts(chats: Collection<HomeChat>) = contacts.remove(chats.mapTo(mutableSetOf()) { Uuid.parse(it.contactId) })

    fun pastChats(contactId: String): Flow<List<PastChat>> = conversations.getConversationHeads().map { heads ->
        heads.filter { it.assistantId.toString() == contactId }.sortedByDescending { it.updateAt }
            .mapIndexed { index, chat -> PastChat(chat.id.toString(), chat.title.ifBlank { "Chat" }, chat.updateAt.toEpochMilli(), index == 0) }
    }

    fun deletePast(id: String) {
        viewModelScope.launch { conversations.getConversationById(Uuid.parse(id))?.let(chatService::deleteConversation) }
    }

    suspend fun media(conversationId: String): List<ChatBubble> {
        val chat = conversations.getConversationById(Uuid.parse(conversationId)) ?: return emptyList()
        return buildBubbles(chat.currentMessages, "", emptyList(), split = true, replying = false) { null }
    }
}

enum class ContactFlag {
    PINNED, MUTED, FAVORITE, ARCHIVED, LOCKED;

    internal fun apply(state: ZeroChatState, id: String): ZeroChatState = when (this) {
        PINNED -> state.copy(pinned = state.pinned.toggle(id))
        MUTED -> state.copy(muted = state.muted.toggle(id))
        FAVORITE -> state.copy(favorites = state.favorites.toggle(id))
        ARCHIVED -> state.copy(archived = state.archived.toggle(id), pinned = state.pinned - id)
        LOCKED -> state.copy(locked = state.locked.toggle(id), archived = state.archived - id)
    }
}

/** Bubbles from the contact that came after the last one the user saw. */
internal fun unreadCount(bubbles: List<ChatBubble>, lastRead: String?): Int {
    val seen = bubbles.indexOfLast { it.key == lastRead }
    val from = maxOf(seen, bubbles.indexOfLast { it.mine }) + 1
    return bubbles.size - from
}

internal fun newContact(name: String) = Assistant(
    name = name,
    temperature = 1f,
    enableTimeAwareness = true,
    systemPrompt = "You are {{char}}. You are texting with {{user}}, and the two of you know each other well.",
)
