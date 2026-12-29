package me.rerere.rikkahub.service.zero

import kotlinx.coroutines.test.runTest
import me.rerere.ai.provider.Model
import me.rerere.ai.provider.TextGenerationParams
import me.rerere.ai.ui.UIMessage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GarbledTest {
    private val junk = "robbed Count외치oeがいquisa伏帖width enfo...摸索 CajNote传统 LOS乱七八糟 ma 能耐NH志愿 athlete危及 " +
        "seguro스 Tipsлы unserرمة else直接 Eco繁忙"

    @Test
    fun randomWordsAreNoticed() {
        assertTrue(isGarbled(junk))
        assertTrue(isGarbled("hey you\n$junk"))
        assertTrue(isGarbled("religion <｜place▁holder▁no▁394｜>"))
        assertTrue(isGarbled("place__holder__no__156"))
    }

    @Test
    fun realTextsAreLeftAlone() {
        listOf(
            "wkwk iya sayang, nanti aku kabarin ya 😭🖤",
            "今日はAndroidのアプリをZeroChatでテストした。APIがOKならLINEしてね、PCでもiPhoneでもOK",
            "오늘 PC방에서 LOL했어 ㅋㅋ KTX타고 집에 감",
            "hello, hola, привет, 你好, こんにちは, 안녕, مرحبا, שלום, สวัสดี, नमस्ते - that's all I know lol",
            "привет=hello 你好=hello 안녕=hello مرحبا=hello",
            "",
        ).forEach { assertFalse(it, isGarbled(it)) }
    }

    @Test
    fun aGarbledReplyIsAskedForAgainInTheSamePlace() = runTest {
        val before = listOf(UIMessage.user("hey"))
        var messages = before
        val tries = mutableListOf<Float?>()
        val bad = UIMessage.assistant(junk)
        replyReadably(
            params = TextGenerationParams(model = Model(), temperature = 0.9f),
            clear = { messages = messages.withReplyCleared(before) },
        ) {
            tries += it.temperature
            messages = if (tries.size == 1) messages + bad else {
                assertEquals("", messages.last().toText())
                messages.dropLast(1) + messages.last().copy(parts = UIMessage.assistant("yo").parts)
            }
            messages.requireReadable()
        }
        assertEquals(listOf(0.9f, 0.3f), tries)
        assertEquals(listOf("hey", "yo"), messages.map { it.toText() })
        assertEquals(bad.id, messages.last().id)
    }

    @Test
    fun twoGarbledRepliesAreAnErrorWithNothingLeftInTheChat() = runTest {
        val before = listOf(UIMessage.user("hey"))
        var messages = before
        val error = runCatching {
            replyReadably(TextGenerationParams(model = Model()), { messages = messages.withReplyCleared(before) }) {
                messages = before + UIMessage.assistant(junk)
                messages.requireReadable()
            }
        }.exceptionOrNull()
        assertTrue(error is IllegalStateException)
        assertEquals("", messages.last().toText())
    }

    @Test
    fun theModelNeverReadsItsOwnJunk() {
        val chat = listOf(UIMessage.user("hey"), UIMessage.assistant(junk), UIMessage.user(junk), UIMessage.assistant("yo"))
        assertEquals(listOf("hey", junk, "yo"), chat.withoutGarbledReplies().map { it.toText() })
    }
}
