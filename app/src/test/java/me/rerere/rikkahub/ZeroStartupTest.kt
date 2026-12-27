package me.rerere.rikkahub

import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ActivityScenario
import kotlinx.coroutines.runBlocking
import me.rerere.rikkahub.data.datastore.SettingsStore
import me.rerere.rikkahub.service.zero.ZeroChatStore
import me.rerere.rikkahub.ui.pages.zero.DEEPSEEK_MODEL
import me.rerere.rikkahub.ui.pages.zero.SetupForm
import me.rerere.rikkahub.ui.pages.zero.deepSeekProvider
import me.rerere.rikkahub.ui.pages.zero.setupModels
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.AfterClass
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.core.context.stopKoin
import org.koin.core.context.GlobalContext
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.DataInputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.concurrent.thread

/** Boots the real application and activity, to catch wiring and navigation crashes. One test, because the app starts Koin once per process. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = LastChatApp::class, qualifiers = "w393dp-h873dp-440dpi")
class ZeroStartupTest {
    @get:Rule
    val compose = createEmptyComposeRule()

    @Before
    fun setUp() {
        // Real devices always have one; Robolectric leaves it out.
        RuntimeEnvironment.getApplication().applicationInfo.nativeLibraryDir = RuntimeEnvironment.getApplication().cacheDir.path
    }

    private fun text(value: String) = await { compose.onAllNodesWithText(value).fetchSemanticsNodes().isNotEmpty() }
        .let { compose.onAllNodesWithText(value)[0] }

    private fun icon(value: String) = await { compose.onAllNodesWithContentDescription(value).fetchSemanticsNodes().isNotEmpty() }
        .let { compose.onAllNodesWithContentDescription(value)[0] }

    private fun await(condition: () -> Boolean) = compose.waitUntil(20_000, condition)

    private fun SemanticsNodeInteraction.tap() = performClick().let { }

    @Test
    fun firstRunThenHomeChatAndSettings() {
        val requests = CopyOnWriteArrayList<String>()
        val server = fakeDeepSeek(requests)
        val provider = deepSeekProvider(SetupForm("", "sk-test", "http://127.0.0.1:${server.localPort}", DEEPSEEK_MODEL))
        val models = setupModels(emptyList(), DEEPSEEK_MODEL) { it }
        ActivityScenario.launch(RouteActivity::class.java).use { text("Welcome to ZeroChat") }
        runBlocking {
            GlobalContext.get().get<ZeroChatStore>().update { it.copy(coreInstructions = "Stay furious.", appName = "Blah") }
            GlobalContext.get().get<SettingsStore>().update {
                it.copy(setupCompleted = true, providers = listOf(provider.copyProvider(models = models)), chatModelId = models.first().id)
            }
        }
        ActivityScenario.launch(RouteActivity::class.java).use {
            text("Blah")
            text("Tap to say hi").tap()
            text("Message")
            compose.onNode(hasSetTextAction()).performTextInput("hello there")
            icon("Send").tap()
            text("hello there")
            // The reply came as one message with two lines and shows as two bubbles.
            text("what do you want")
            text("i'm busy")
            val request = requests.first { "hello there" in it }
            assertTrue(request, "Stay furious." in request)
            assertTrue(request, "texting_style" in request)
            assertTrue(request, Regex(""""thinking"\s*:\s*\{\s*"type"\s*:\s*"disabled"""").containsMatchIn(request))
            assertTrue(request, "<think></think>" !in request)
            icon("Back").tap()
            text("Updates").tap()
            text("My status")
            text("Communities").tap()
            text("Lorebooks")
            text("Calls").tap()
            text("Calls aren't available yet")
            text("Chats").tap()
            icon("New chat").tap()
            text("Select contact")
            icon("Back").tap()
            it.onActivity { activity -> activity.navStack!!.navigate(Screen.Setting) }
            text("Core instructions").tap()
            text("Stay furious.")
            icon("Back").tap()
            text("Core instructions")
            it.onActivity { activity ->
                listOf(Screen.ZeroStarred, Screen.ZeroPastChats("x"), Screen.SettingProvider, Screen.SettingDisplay, Screen.Assistant, Screen.SettingChatStorage)
                    .forEach { screen -> activity.navStack!!.navigate(screen) }
            }
            compose.waitForIdle()
        }
        server.close()
    }

    companion object {
        /** After the application has terminated, so later test classes in this process can start their own Koin. */
        @AfterClass @JvmStatic fun releaseKoin() = stopKoin()
    }

    /** Answers every request like DeepSeek would: streamed when asked to, otherwise in one piece. */
    private fun fakeDeepSeek(requests: MutableList<String>) = ServerSocket(0, 50, InetAddress.getByName("127.0.0.1")).also { server ->
        thread(isDaemon = true) {
            while (!server.isClosed) {
                val socket = runCatching { server.accept() }.getOrNull() ?: break
                thread(isDaemon = true) { socket.use { answer(it, requests) } }
            }
        }
    }

    private fun answer(socket: Socket, requests: MutableList<String>) {
        val input = DataInputStream(socket.getInputStream().buffered())
        val head = StringBuilder()
        while (!head.endsWith("\r\n\r\n")) head.append(input.read().also { if (it < 0) return }.toChar())
        val length = Regex("content-length: (\\d+)", RegexOption.IGNORE_CASE).find(head)?.groupValues?.get(1)?.toInt() ?: 0
        val body = ByteArray(length).also(input::readFully).decodeToString()
        requests += body
        val streaming = Regex(""""stream"\s*:\s*true""").containsMatchIn(body)
        val reply = if (streaming) {
            listOf("what do", " you want\\ni'm", " busy").joinToString("") {
                """data: {"id":"1","model":"m","choices":[{"index":0,"delta":{"role":"assistant","content":"$it"}}]}""" + "\n\n"
            } + """data: {"id":"1","model":"m","choices":[{"index":0,"delta":{},"finish_reason":"stop"}]}""" + "\n\ndata: [DONE]\n\n"
        } else {
            """{"id":"1","model":"m","choices":[{"index":0,"message":{"role":"assistant","content":"Hi"},"finish_reason":"stop"}]}"""
        }
        val type = if (streaming) "text/event-stream" else "application/json"
        val bytes = reply.toByteArray()
        socket.getOutputStream().apply {
            write("HTTP/1.1 200 OK\r\nContent-Type: $type\r\nContent-Length: ${bytes.size}\r\nConnection: close\r\n\r\n".toByteArray())
            write(bytes)
            flush()
        }
    }
}
