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
}
