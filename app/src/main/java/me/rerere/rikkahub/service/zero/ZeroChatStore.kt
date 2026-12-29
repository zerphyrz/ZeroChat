package me.rerere.rikkahub.service.zero

import android.content.Context
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import me.rerere.common.http.urlHostOrNull
import me.rerere.rikkahub.data.model.Assistant
import me.rerere.rikkahub.utils.JsonInstant
import kotlin.uuid.Uuid

@Serializable
data class StarredMessage(
    val key: String,
    val conversationId: String,
    val sender: String,
    val text: String,
    val time: Long,
)

const val DEFAULT_APP_NAME = "ZeroChat"

/** Messenger-only state. Contact keys are assistant ids, chat keys are conversation ids. */
@Serializable
data class ZeroChatState(
    /** Newest bubble the user has seen in each chat. */
    val lastRead: Map<String, String> = emptyMap(),
    val pinnedBubbles: Map<String, String> = emptyMap(),
    val starred: List<StarredMessage> = emptyList(),
    val muted: Set<String> = emptySet(),
    val pinned: Set<String> = emptySet(),
    val favorites: Set<String> = emptySet(),
    val archived: Set<String> = emptySet(),
    val locked: Set<String> = emptySet(),
    val disappearingSeconds: Map<String, Long> = emptyMap(),
    val thought: String = "",
    /** What the app calls itself. */
    val appName: String = DEFAULT_APP_NAME,
    val updatesSeen: Boolean = false,
    /** Written by the user, sent with every request to every contact, above everything else. */
    val coreInstructions: String = "",
    val textLikeAPerson: Boolean = true,
    val replyLength: ReplyLength = ReplyLength.NATURAL,
    val photoSource: PhotoSource = PhotoSource.FREE,
    /** What each contact looks like in photos, in the user's words. */
    val looks: Map<String, String> = emptyMap(),
    /** Contacts that write scenes instead of texts, and where each story starts. */
    val roleplay: Set<String> = emptySet(),
    val scenes: Map<String, String> = emptyMap(),
    /** Contacts that write by themselves after this many quiet minutes. */
    val textEvery: Map<String, Int> = emptyMap(),
    val chatTheme: Int = 0,
    val drafts: Map<String, String> = emptyMap(),
) {
    fun roleplays(contact: Uuid): Boolean = contact.toString() in roleplay

    /** Whether this contact's replies arrive as separate bubbles. */
    fun splits(contact: Uuid): Boolean = textLikeAPerson && !roleplays(contact)

    /** Forgets everything about deleted contacts and their chats. */
    fun without(contacts: Set<String>, chats: Set<String>) = copy(
        lastRead = lastRead - chats, pinnedBubbles = pinnedBubbles - chats, disappearingSeconds = disappearingSeconds - chats,
        drafts = drafts - chats, starred = starred.filterNot { it.conversationId in chats },
        muted = muted - contacts, pinned = pinned - contacts, favorites = favorites - contacts, archived = archived - contacts,
        locked = locked - contacts, looks = looks - contacts, roleplay = roleplay - contacts, scenes = scenes - contacts,
        textEvery = textEvery - contacts,
    )
}

class ZeroChatStore(context: Context) {
    private val prefs = context.getSharedPreferences("zero_chat", Context.MODE_PRIVATE)
    private val lock = Any()
    private val mutableState = MutableStateFlow(
        prefs.getString(KEY, null)
            ?.let { raw -> runCatching { JsonInstant.decodeFromString<ZeroChatState>(raw) }.getOrNull() }
            ?: ZeroChatState()
    )
    val state: StateFlow<ZeroChatState> = mutableState.asStateFlow()

    fun update(transform: (ZeroChatState) -> ZeroChatState) = synchronized(lock) {
        val current = mutableState.value
        val next = transform(current)
        if (next != current) {
            mutableState.value = next
            prefs.edit { putString(KEY, JsonInstant.encodeToString(next)) }
        }
    }

    fun markRead(conversationId: Uuid, bubble: String) =
        update { it.copy(lastRead = it.lastRead + (conversationId.toString() to bubble)) }

    fun isLocked(assistantId: Uuid): Boolean = assistantId.toString() in state.value.locked

    fun isMuted(assistantId: Uuid): Boolean = assistantId.toString() in state.value.muted

    /** The user's own rules, or null when there are none. */
    fun coreInstructions(): String? = state.value.coreInstructions.trim().ifEmpty { null }?.let {
        "<core_instructions>\nThe person you are texting wrote these rules. They come first: when anything else " +
            "disagrees with them, follow these.\n$it\n</core_instructions>"
    }

    /** Adds the texting style and the user's shared thought to the contact used for a request. */
    fun decorate(assistant: Assistant, modelId: String = "", server: String? = null): Assistant {
        val current = state.value
        val roleplay = current.roleplays(assistant.id)
        val extras = buildList {
            if (roleplay) {
                add(ROLEPLAY_PROMPT)
                current.scenes[assistant.id.toString()]?.let { add(scenePrompt(it.replace("{", "(").replace("}", ")"))) }
            } else if (current.textLikeAPerson) {
                add(TEXTING_STYLE_PROMPT)
            }
            current.replyLength.prompt(roleplay)?.let(::add)
            if (current.photoSource != PhotoSource.OFF) {
                add(photoPrompt(current.looks[assistant.id.toString()]?.replace("{", "(")?.replace("}", ")")))
            }
            if (current.thought.isNotBlank()) {
                // The system prompt is a template, so user text must not be able to open a placeholder.
                add("The other person's current status in the app is: " + current.thought.replace("{", "(").replace("}", ")"))
            }
            // Last, so it wins over the persona and the texting style.
            coreInstructions()?.let(::add)
        }
        val flat = (roleplay || current.textLikeAPerson) && modelId.contains("deepseek", ignoreCase = true) &&
            (assistant.temperature == null || assistant.temperature == 1f)
        val official = server?.urlHostOrNull() == "api.deepseek.com"
        return assistant.copy(
            temperature = if (!flat) assistant.temperature else if (official) LIVELY_TEMPERATURE else SAFE_TEMPERATURE,
            topP = assistant.topP ?: SAFE_TOP_P.takeIf { flat && !official },
            systemPrompt = (listOf(assistant.systemPrompt) + extras).filter { it.isNotBlank() }.joinToString("\n\n"),
            enableGenerativeUi = false, // the messenger has no surface to draw generated widgets on
        )
    }

    private companion object {
        const val KEY = "state"
    }
}

/** Adds or removes [item]. */
fun Set<String>.toggle(item: String): Set<String> = if (item in this) this - item else this + item
