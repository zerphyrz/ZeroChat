package me.rerere.rikkahub.ui.pages.zero

import me.rerere.ai.provider.Model
import me.rerere.ai.ui.UIMessage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ZeroLogicTest {
    private val messages = listOf(
        UIMessage.user("hey"),
        UIMessage.assistant("yo\nwhat's up"),
        UIMessage.user("nothing"),
        UIMessage.assistant("[re: nothing] sure\nliar"),
    )

    private fun bubbles(list: List<UIMessage> = messages, split: Boolean = true) =
        buildBubbles(list, "Zero", emptyList(), split, replying = false) { null }

    @Test
    fun repliesBecomeSeparateBubblesAndQuotesPointBack() {
        val bubbles = bubbles()
        assertEquals(listOf("hey", "yo", "what's up", "nothing", "sure", "liar"), bubbles.map { it.text })
        assertEquals("nothing", bubbles[4].quote?.text)
        assertEquals(4, bubbles(split = false).size)
        assertEquals(6, bubbles.map { it.key }.distinct().size)
    }

    @Test
    fun unreadCountsOnlyNewBubblesAfterTheUsersLastMessage() {
        val bubbles = bubbles()
        assertEquals(2, unreadCount(bubbles, null))
        assertEquals(1, unreadCount(bubbles, bubbles[4].key))
        assertEquals(0, unreadCount(bubbles, bubbles.last().key))
        assertEquals(0, unreadCount(emptyList(), null))
    }

    @Test
    fun setupKeepsTheChosenModelFirstWithAMillionTokenWindow() {
        val offline = setupModels(emptyList(), DEEPSEEK_MODEL) { it }
        assertEquals(listOf("deepseek-v4-flash", "deepseek-v4-pro"), offline.map { it.modelId })
        assertTrue(offline.all { it.contextWindowTokens == 1_000_000 })

        val listed = setupModels(listOf(Model(modelId = "other"), Model(modelId = "mine")), "mine") { it }
        assertEquals(listOf("mine", "other"), listed.map { it.modelId })
        assertEquals("custom", setupModels(listOf(Model(modelId = "other")), "custom") { it }.first().modelId)
    }

    @Test
    fun onlyKeyProblemsBlockSetup() {
        assertTrue(isRejectedKey("Failed to get models: 401 Authentication Fails"))
        assertFalse(isRejectedKey("Unable to resolve host"))
        assertFalse(isRejectedKey("503 busy"))
    }

    @Test
    fun setupProviderTalksToDeepSeek() {
        val provider = deepSeekProvider(SetupForm("", " sk-x ", "$DEEPSEEK_URL/", DEEPSEEK_MODEL))
        assertEquals(DEEPSEEK_URL, provider.baseUrl)
        assertEquals("sk-x", provider.apiKey)
    }

    private fun chatOf(list: List<UIMessage>) = me.rerere.rikkahub.data.model.Conversation.ofId(
        id = kotlin.uuid.Uuid.random(), messages = list.map { me.rerere.ai.ui.MessageNode.of(it) },
    )

    @Test
    fun editingOneBubbleLeavesTheOthersAlone() {
        val chat = chatOf(messages)
        val sure = chat.withEditedBubble(bubbles()[4], "nope\nnever", split = true)
        assertEquals(listOf("hey", "yo", "what's up", "nothing", "nope\nnever", "liar"), bubbles(sure.currentMessages).map { it.text })
        assertEquals("nothing", bubbles(sure.currentMessages)[4].quote?.text)
        assertEquals("hello", chat.withEditedBubble(bubbles()[0], "hello", split = true).currentMessages.first().toText())

        val extras = listOf(UIMessage.user("hi"), UIMessage.assistant("[react: 😂]\nlol\n[pic: a desk with candles]\nbye"))
        val edited = chatOf(extras).withEditedBubble(bubbles(extras).last(), "later", split = true).currentMessages
        assertEquals(listOf("hi", "lol", "Photo", "later"), bubbles(edited).map { it.summary })
        assertEquals("😂", bubbles(edited).first().reaction)

        val whole = chat.withEditedBubble(bubbles(split = false)[1], "one\ntwo", split = false)
        assertEquals("one\ntwo", whole.currentMessages[1].toText())
    }

    @Test
    fun anEditedMessageDoesNotLiveOnInTheSummary() {
        val chat = chatOf(messages).copy(contextSummary = "they said hey", contextSummaryUpToIndex = 1)
        assertEquals(null, chat.withEditedBubble(bubbles()[0], "yo", split = true).contextSummary)
        assertEquals("they said hey", chat.withEditedBubble(bubbles()[5], "yo", split = true).contextSummary)
    }

    @Test
    fun rewindingDropsEverythingAfterTheBubble() {
        val chat = chatOf(messages)
        fun left(index: Int) = bubbles(chat.rewoundTo(bubbles()[index], split = true).currentMessages).map { it.text }
        assertEquals(listOf("hey"), left(0))
        assertEquals(listOf("hey", "yo"), left(1))
        assertEquals(listOf("hey", "yo", "what's up", "nothing"), left(3))
        assertEquals(bubbles().map { it.text }, left(5))
    }

    @Test
    fun sendingAgainKeepsMessagesSentTogether() {
        val list = bubbles(listOf(
            UIMessage.user("hey"), UIMessage.user("u up?"), UIMessage.assistant("yes"),
            UIMessage.user("good night"), UIMessage.assistant("night"),
        ))
        assertEquals("u up?" to true, list.resendPoint(list[0])?.let { it.first.text to it.second })
        assertEquals("good night" to false, list.resendPoint(list[3])?.let { it.first.text to it.second })
        assertEquals(null, list.resendPoint(list[2]))
    }
}
