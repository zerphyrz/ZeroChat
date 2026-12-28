package me.rerere.rikkahub.service.zero

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import me.rerere.ai.core.MessageRole
import me.rerere.ai.ui.UIMessage
import me.rerere.ai.ui.UIMessagePart
import me.rerere.rikkahub.service.ChatService
import kotlin.uuid.Uuid

data class OutgoingMessage(
    val id: Uuid = Uuid.random(),
    val parts: List<UIMessagePart>,
    val createdAt: Long = System.currentTimeMillis(),
)

/** The part of [ChatService] the messenger needs; an interface so the timing can be tested. */
interface MessengerBackend {
    fun busy(id: Uuid): Flow<Boolean>
    fun lastMessage(id: Uuid): UIMessage?
    fun append(id: Uuid, parts: List<UIMessagePart>)
    fun reply(id: Uuid, to: UIMessage)
    fun hold(id: Uuid)
    fun release(id: Uuid)
}

/**
 * Lets the user fire off several messages in a row like in any messenger. ChatService cancels a
 * running reply on every send, so messages wait here until the current reply is finished, are then
 * stored one by one, and are answered together once the user pauses.
 */
class ZeroMessenger(
    private val scope: CoroutineScope,
    private val backend: MessengerBackend,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    private val lock = Any()
    private val workers = mutableSetOf<Uuid>()
    private val lastTyping = MutableStateFlow<Map<Uuid, Long>>(emptyMap())
    private val mutableOutbox = MutableStateFlow<Map<Uuid, List<OutgoingMessage>>>(emptyMap())
    private val mutableReplying = MutableStateFlow<Set<Uuid>>(emptySet())

    val outbox: StateFlow<Map<Uuid, List<OutgoingMessage>>> = mutableOutbox.asStateFlow()

    /** Chats whose contact is currently working on a reply. */
    val replying: StateFlow<Set<Uuid>> = mutableReplying.asStateFlow()

    fun userTyping(id: Uuid) = lastTyping.update { it + (id to clock()) }

    /** Nothing is being sent or answered here, and nobody is typing. */
    fun quiet(id: Uuid): Boolean = synchronized(lock) { id !in workers } && mutableOutbox.value[id].isNullOrEmpty() &&
        lastTyping.value[id]?.let { clock() - it < STILL_TYPING_MS } != true

    fun send(id: Uuid, parts: List<UIMessagePart>) {
        lastTyping.update { it - id }
        mutableOutbox.update { it + (id to it[id].orEmpty() + OutgoingMessage(parts = parts, createdAt = clock())) }
        startWorker(id, answerNow = false)
    }

    /** Asks again for a reply to the last user message. */
    fun retry(id: Uuid) = startWorker(id, answerNow = true)

    private fun startWorker(id: Uuid, answerNow: Boolean) {
        synchronized(lock) { if (!workers.add(id)) return }
        backend.hold(id)
        scope.launch {
            try {
                work(id, answerNow)
            } finally {
                synchronized(lock) { workers -= id }
                mutableReplying.update { it - id }
                backend.release(id)
                // A send that raced with the last loop check still needs a worker.
                if (!mutableOutbox.value[id].isNullOrEmpty()) startWorker(id, answerNow = false)
            }
        }
    }

    private suspend fun work(id: Uuid, answerNow: Boolean) {
        var unanswered = answerNow
        var skipPause = answerNow
        while (true) {
            backend.busy(id).first { !it }
            mutableReplying.update { it - id }
            val next = mutableOutbox.value[id]?.firstOrNull()
            if (next != null) {
                backend.append(id, next.parts)
                backend.busy(id).first { !it }
                mutableOutbox.update { all ->
                    val rest = all[id].orEmpty().filterNot { it.id == next.id }
                    if (rest.isEmpty()) all - id else all + (id to rest)
                }
                unanswered = true
                continue
            }
            if (!unanswered) return
            if (!skipPause && !waitForPause(id)) continue
            unanswered = false
            skipPause = false
            val last = backend.lastMessage(id)?.takeIf { it.role == MessageRole.USER } ?: continue
            mutableReplying.update { it + id }
            backend.reply(id, last)
        }
    }

    /** Returns false as soon as another message is queued. */
    private suspend fun waitForPause(id: Uuid): Boolean {
        val start = clock()
        while (true) {
            if (!mutableOutbox.value[id].isNullOrEmpty()) return false
            val now = clock()
            val typedRecently = lastTyping.value[id]?.let { now - it < TYPING_PAUSE_MS } == true
            if (now - start >= SEND_PAUSE_MS && (!typedRecently || now - start >= MAX_PAUSE_MS)) return true
            delay(50)
        }
    }

    internal companion object {
        const val SEND_PAUSE_MS = 200L
        const val TYPING_PAUSE_MS = 1_200L
        const val STILL_TYPING_MS = 20_000L
        const val MAX_PAUSE_MS = 4_000L
    }
}

class ChatServiceMessengerBackend(private val chatService: ChatService) : MessengerBackend {
    override fun busy(id: Uuid): Flow<Boolean> = kotlinx.coroutines.flow.flow {
        chatService.getGenerationJobStateFlow(id).collect { emit(it != null) }
    }

    override fun lastMessage(id: Uuid): UIMessage? = chatService.getConversationFlow(id).value.currentMessages.lastOrNull()
    override fun append(id: Uuid, parts: List<UIMessagePart>) = chatService.sendMessage(id, parts, answer = false)
    override fun reply(id: Uuid, to: UIMessage) = chatService.regenerateAtMessage(id, to)
    override fun hold(id: Uuid) = chatService.addConversationReference(id)
    override fun release(id: Uuid) = chatService.removeConversationReference(id)
}
