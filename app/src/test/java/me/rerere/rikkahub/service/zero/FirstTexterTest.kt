package me.rerere.rikkahub.service.zero

import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import me.rerere.ai.ui.MessageNode
import me.rerere.ai.ui.UIMessage
import me.rerere.rikkahub.data.datastore.DEFAULT_ASSISTANTS
import me.rerere.rikkahub.data.datastore.Settings
import me.rerere.rikkahub.data.model.Assistant
import me.rerere.rikkahub.data.model.Conversation
import me.rerere.rikkahub.service.mergeRegeneratedAssistantTurn
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FirstTexterTest {
    private fun UIMessage.at() = createdAt.toInstant(TimeZone.currentSystemDefault()).toEpochMilliseconds()

    @Test
    fun aContactWritesOnceTheChatWasQuietLongEnough() {
        val chat = listOf(UIMessage.user("hey"), UIMessage.assistant("yo"))
        val said = chat.last().at()
        assertNull(quietTime(chat, 1, said + 59_000))
        assertEquals(60_000L, quietTime(chat, 1, said + 60_000))
        assertNull(quietTime(chat, 5, said + 60_000))
    }

    @Test
    fun nobodyWritesOverAnUnansweredMessageOrForever() {
        val asked = UIMessage.user("hey")
        assertNull(quietTime(listOf(asked), 1, asked.at() + 600_000))
        assertNull(quietTime(emptyList(), 1, 0))
        val alone = listOf(asked) + List(MAX_UNANSWERED + 1) { UIMessage.assistant("hello?") }
        assertNull(quietTime(alone, 1, alone.last().at() + 600_000))
        val answered = alone + UIMessage.user("sorry") + UIMessage.assistant("finally")
        assertEquals(600_000L, quietTime(answered, 1, answered.last().at() + 600_000))
    }

    /** Texts written without being asked join the turn that is already there, tagged or not. */
    @Test
    fun theirTextShowsUpAfterTheLastOne() {
        listOf(null, "v2").forEach { tag ->
            val chat = Conversation.ofId(
                id = kotlin.uuid.Uuid.random(),
                messages = listOf(UIMessage.user("hey"), UIMessage.assistant("yo").copy(versionTag = tag)).map { MessageNode.of(it) },
            )
            val text = UIMessage.assistant("u there")
            val growing = mergeRegeneratedAssistantTurn(chat, 2, tag, listOf(text))
            val done = mergeRegeneratedAssistantTurn(growing, 2, tag, listOf(text.copy(parts = UIMessage.assistant("u there??").parts)))
            assertEquals(listOf("hey", "yo", "u there??"), done.currentMessages.map { it.toText() })
        }
    }

    @Test
    fun deletedContactsAreGoneAndSomeoneIsAlwaysLeft() {
        val (a, b) = Assistant(name = "A") to Assistant(name = "B")
        val settings = Settings(assistants = listOf(a, b), assistantId = a.id)
        val one = settings.withoutContacts(setOf(a.id))
        assertEquals(listOf(b), one.assistants)
        assertEquals(b.id, one.assistantId)
        assertEquals(DEFAULT_ASSISTANTS, settings.withoutContacts(setOf(a.id, b.id)).assistants)

        val key = a.id.toString()
        val state = ZeroChatState(textEvery = mapOf(key to 1), looks = mapOf(key to "x"), pinned = setOf(key, "c"), drafts = mapOf("chat" to "hi"))
        assertEquals(ZeroChatState(pinned = setOf("c")), state.without(setOf(key), setOf("chat")))
    }
}
