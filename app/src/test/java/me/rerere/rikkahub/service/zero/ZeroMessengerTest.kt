package me.rerere.rikkahub.service.zero

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import me.rerere.ai.core.MessageRole
import me.rerere.ai.ui.UIMessage
import me.rerere.ai.ui.UIMessagePart
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Collections
import kotlin.uuid.Uuid

class ZeroMessengerTest {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val id = Uuid.random()

    private inner class FakeBackend : MessengerBackend {
        val log: MutableList<String> = Collections.synchronizedList(mutableListOf())
        val holds = MutableStateFlow(0)
        private val busy = MutableStateFlow(false)
        @Volatile private var last: UIMessage? = null
        override fun busy(id: Uuid) = busy
        override fun lastMessage(id: Uuid) = last
        private fun run(millis: Long, block: () -> Unit) {
            check(!busy.value) { "started while busy" }
            busy.value = true
            scope.launch { delay(millis); block(); busy.value = false }
        }
        override fun append(id: Uuid, parts: List<UIMessagePart>) = run(20) {
            last = UIMessage(role = MessageRole.USER, parts = parts)
            log += "user:" + last!!.toText()
        }
        override fun reply(id: Uuid, to: UIMessage) = run(300) {
            log += "reply:" + to.toText()
            last = UIMessage.assistant("ok")
        }
        override fun hold(id: Uuid) { holds.value++ }
        override fun release(id: Uuid) { holds.value-- }
    }

    @After
    fun tearDown() = scope.cancel()

    private fun text(value: String) = listOf(UIMessagePart.Text(value))

    @Test
    fun burstIsStoredInOrderAndAnsweredOnce() = runBlocking {
        val backend = FakeBackend()
        val messenger = ZeroMessenger(scope, backend)
        messenger.send(id, text("a")); messenger.send(id, text("b")); messenger.send(id, text("c"))
        withTimeout(8_000) { backend.holds.first { it == 0 } }
        assertEquals(listOf("user:a", "user:b", "user:c", "reply:c"), backend.log.toList())
        assertEquals(emptyMap<Uuid, List<OutgoingMessage>>(), messenger.outbox.value)
    }

    @Test
    fun messageSentDuringAReplyWaitsForItAndGetsItsOwnReply() = runBlocking {
        val backend = FakeBackend()
        val messenger = ZeroMessenger(scope, backend)
        messenger.send(id, text("a"))
        withTimeout(8_000) { messenger.replying.first { id in it } }
        messenger.send(id, text("b"))
        withTimeout(8_000) { backend.holds.first { it == 0 } }
        assertEquals(listOf("user:a", "reply:a", "user:b", "reply:b"), backend.log.toList())
    }
}
