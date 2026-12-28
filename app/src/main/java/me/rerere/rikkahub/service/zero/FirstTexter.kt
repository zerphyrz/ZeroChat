package me.rerere.rikkahub.service.zero

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import me.rerere.ai.core.MessageRole
import me.rerere.ai.ui.UIMessage
import me.rerere.rikkahub.data.datastore.SettingsStore
import me.rerere.rikkahub.data.repository.ConversationRepository
import me.rerere.rikkahub.service.ChatService
import me.rerere.rikkahub.service.SpontaneousMessaging
import kotlin.uuid.Uuid

/** "Texts me first" without a fixed time: a few times a day, decided by the contact. */
const val NOW_AND_THEN = -1

/** Texts in a row nobody answered before a contact stops, so a forgotten phone doesn't use up the credit. */
const val MAX_UNANSWERED = 30

/** Makes contacts write after the quiet time picked for them. */
class FirstTexter(
    private val settingsStore: SettingsStore,
    private val conversations: ConversationRepository,
    private val chatService: ChatService,
    private val messenger: ZeroMessenger,
    private val store: ZeroChatStore,
) {
    private val running = Mutex()
    private val tried = mutableMapOf<Uuid, Long>()

    /** Lets everyone write whose time has come. */
    suspend fun tick() = running.withLock {
        val every = store.state.value.textEvery
        if (every.isEmpty()) return@withLock
        val contacts = settingsStore.settingsFlow.first { !it.init }.assistants.mapTo(mutableSetOf()) { it.id }
        val latest = conversations.getConversationHeads().first()
            .filter { it.assistantId in contacts && it.assistantId.toString() in every }
            .groupBy { it.assistantId }.map { (_, chats) -> chats.maxBy { it.updateAt } }
        latest.forEach { head ->
            val minutes = every.getValue(head.assistantId.toString())
            val now = System.currentTimeMillis()
            // The list already knows when the chat last changed; most checks end here without loading it.
            val changed = maxOf(tried[head.id] ?: 0, head.updateAt.toEpochMilli())
            if (now - changed < minutes * 60_000L || !messenger.quiet(head.id)) return@forEach
            chatService.addConversationReference(head.id)
            try {
                val messages = chatService.ensureConversationLoaded(head.id)?.currentMessages ?: return@forEach
                val quietFor = quietTime(messages, minutes, now) ?: return@forEach
                tried[head.id] = now
                chatService.textFirst(head.id, nudge(quietFor, store.state.value.roleplays(head.assistantId)))
            } finally {
                chatService.removeConversationReference(head.id)
            }
        }
    }
}

/** How long the chat has been quiet, or null when it isn't the contact's turn to write yet. */
internal fun quietTime(messages: List<UIMessage>, minutes: Int, now: Long): Long? {
    val last = messages.lastOrNull() ?: return null
    // A message that still waits for its reply needs that reply, not a new topic.
    if (last.role != MessageRole.ASSISTANT) return null
    if (messages.takeLastWhile { it.role != MessageRole.USER }.count { it.role == MessageRole.ASSISTANT } > MAX_UNANSWERED) return null
    val quiet = now - last.createdAt.toInstant(TimeZone.currentSystemDefault()).toEpochMilliseconds()
    return quiet.takeIf { it >= minutes * 60_000L }
}

internal fun nudge(quietFor: Long, roleplay: Boolean): String {
    val time = SpontaneousMessaging.describeElapsedTime(quietFor)
    return if (roleplay) {
        "[Note from the app, not from them: it has been quiet for $time. Carry the scene on by yourself with the next beat. " +
            "Don't speak or act for them, don't repeat yourself, and don't mention this note.]"
    } else {
        "[Note from the app, not from them: they haven't written for $time. Text them first now, the way you always text. " +
            "Pick up what you two were talking about or bring up something new: what you're doing, a random thought, a question, " +
            "or tease them for going quiet. Keep it short, don't repeat what you already said, and don't mention this note.]"
    }
}
