package me.rerere.rikkahub.ui.pages.zero

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import android.view.View
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.test.core.app.ApplicationProvider
import coil3.ImageLoader
import coil3.SingletonImageLoader
import me.rerere.rikkahub.data.model.Avatar
import me.rerere.rikkahub.ui.hooks.PremiumHaptics
import me.rerere.rikkahub.ui.theme.LocalDarkMode
import me.rerere.rikkahub.ui.theme.Shapes
import me.rerere.rikkahub.ui.theme.findPresetTheme
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.Duration
import kotlin.uuid.Uuid

/** Opt-in renders of the messenger screens (-Dlastchat.renderDir=...), with invented contacts. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class, qualifiers = "w393dp-h873dp-440dpi", fontScale = 1.1f)
class ZeroRenderTest {
    private val output = System.getProperty("lastchat.renderDir")?.takeIf { it.isNotBlank() }?.let(::File)
    private val noHaptics = PremiumHaptics(object : HapticFeedback {
        override fun performHapticFeedback(hapticFeedbackType: HapticFeedbackType) = Unit
    }, null, false)

    private fun render(name: String, dark: Boolean = true, touch: ((View) -> Unit)? = null, content: @Composable () -> Unit) {
        assumeTrue(output != null)
        output?.mkdirs()
        val activity = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        WindowCompat.setDecorFitsSystemWindows(activity.window, false)
        activity.setContent {
            MaterialTheme(colorScheme = findPresetTheme("zero").getColorScheme(dark), shapes = Shapes) {
                CompositionLocalProvider(LocalDarkMode provides dark, LocalZeroHaptics provides noHaptics, content = content)
            }
        }
        val view = activity.window.decorView
        // The reference phone's status bar.
        val bars = WindowInsetsCompat.Builder().setInsets(WindowInsetsCompat.Type.statusBars(), Insets.of(0, 91, 0, 0)).build()
        repeat(8) {
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(200))
            ViewCompat.dispatchApplyWindowInsets(view, bars)
            view.measure(
                View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(2400, View.MeasureSpec.EXACTLY),
            )
            view.layout(0, 0, 1080, 2400)
        }
        if (touch != null) {
            touch(view)
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(800))
        }
        val bitmap = Bitmap.createBitmap(1080, 2400, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(bitmap))
        File(output, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private var clock = java.time.LocalDate.now().atTime(17, 20)
        .atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()

    private fun bubble(mine: Boolean, text: String, quote: BubbleQuote? = null, file: BubbleFile? = null): ChatBubble {
        clock += 60_000
        val id = Uuid.random()
        return ChatBubble(
            bubbleKey(id, 0), id, 0, mine, text, clock, quote, file = file, delivery = if (mine) Delivery.READ else null,
        )
    }

    private fun chat() = ZeroChatUiState(
        contactId = Uuid.NIL, name = "Zero", avatar = Avatar.Dummy, loaded = true,
        bubbles = listOf(
            bubble(false, "ok I finally watched it"),
            bubble(false, "I hate it so much"),
            bubble(true, "what even was that ending", BubbleQuote("Zero", "I hate it so much", false, null)),
            bubble(false, "Nonsense", BubbleQuote("You", "what even was that ending", true, null)),
            bubble(false, "I want my evening back"),
            bubble(false, "at least the soundtrack was good, I had it on repeat the whole way home"),
            bubble(true, "you cried didn't you", BubbleQuote("Zero", "I want my evening back", false, null)),
            bubble(true, "admit it"),
            bubble(false, "one tear"),
            bubble(false, "maybe two"),
            bubble(true, "lol knew it"),
        ),
    ).let { it.copy(pinnedKey = it.bubbles[1].key) }

    @Test
    fun chatDark() = render("chat") { ZeroChatScreen(chat(), TextFieldValue(""), {}, emptyList(), object : ZeroChatActions {}) }

    /** Holding a bubble shows the pencil and the rewind arrow, also on a narrow phone. */
    @Test
    fun chatSelected() {
        val asked = bubble(true, "send me a pic").copy(delivery = Delivery.SENT)
        var retried = 0
        val actions = object : ZeroChatActions {
            override fun canEdit(bubble: ChatBubble) = true
            override fun retry() { retried++ }
        }
        val state = chat().copy(pinnedKey = null, unanswered = true, bubbles = listOf(bubble(false, "morning"), asked))
        val screen = @Composable { ZeroChatScreen(state, TextFieldValue(""), {}, emptyList(), actions) }
        render("chat_unanswered", touch = { it.press(983f, 2208f, 40) }, content = screen)
        org.junit.Assert.assertEquals("tapping the single tick asks again", 1, retried)
        render("chat_unanswered", touch = { it.press(650f, 2190f, 40) }, content = screen)
        org.junit.Assert.assertEquals("so does tapping the message", 2, retried)
        render("chat_selected", touch = { it.press(650f, 2190f, 700) }, content = screen)
        org.junit.Assert.assertEquals(2, retried)
    }

    @Test
    fun answeredTicksSendAgain() {
        val sent = mutableListOf<String>()
        val actions = object : ZeroChatActions {
            override fun resend(bubble: ChatBubble) { sent += bubble.text }
        }
        val state = chat().copy(pinnedKey = null, bubbles = listOf(bubble(false, "morning"), bubble(true, "good night")))
        val screen = @Composable { ZeroChatScreen(state, TextFieldValue(""), {}, emptyList(), actions) }
        render("chat_resend", touch = { it.press(983f, 2208f, 40) }, content = screen)
        org.junit.Assert.assertEquals(listOf("good night"), sent)
        render("chat_resend", touch = { it.press(700f, 2190f, 40) }, content = screen)
        org.junit.Assert.assertEquals("only the ticks do it once there is a reply", 1, sent.size)
    }

    private fun View.press(x: Float, y: Float, millis: Long) {
        val start = android.os.SystemClock.uptimeMillis()
        fun send(action: Int, at: Long) = android.view.MotionEvent.obtain(start, at, action, x, y, 0).let { dispatchTouchEvent(it); it.recycle() }
        send(android.view.MotionEvent.ACTION_DOWN, start)
        // The long press timer runs on real time, in more than one step.
        repeat((millis / 20).toInt()) {
            Thread.sleep(20)
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(20))
        }
        send(android.view.MotionEvent.ACTION_UP, start + millis)
    }

    @Test
    fun chatLong() {
        val story = "ok so I never told you this but the first time we talked I had already typed three different versions of hello and deleted all of them. " +
            "I went with the worst one on purpose because I figured if you laughed at that we'd be fine.\n\nand you did laugh. " +
            "you also spelled my name wrong for a week and I didn't correct you because it was kind of funny watching you be so confident about it."
        val state = chat().copy(
            pinnedKey = null,
            bubbles = listOf(
                bubble(true, "do you ever think about how we met"), bubble(false, "oh we're doing this now"), bubble(false, story),
                bubble(true, "tell me more"), bubble(false, List(6) { story.substringBefore('\n') }.joinToString(" ")),
            ),
        )
        render("chat_long") { ZeroChatScreen(state, TextFieldValue(""), {}, emptyList(), object : ZeroChatActions {}) }
    }

    @Test
    fun chatRoleplay() {
        val state = chat().copy(
            pinnedKey = null, roleplay = true,
            bubbles = listOf(
                bubble(true, "*pushes the door open, dripping wet* you're still open?"),
                bubble(false, "*She doesn't look up from the record she's cleaning.* Depends. You buying, or just dripping on my floor?\n\n*A towel lands on the counter between you.* There. Don't say I never did anything for you."),
            ),
        )
        render("chat_roleplay") { ZeroChatScreen(state, TextFieldValue(""), {}, emptyList(), object : ZeroChatActions {}) }
    }

    @Test
    fun roleplayRepliesStayInOneBubble() {
        val reply = me.rerere.ai.ui.UIMessage.assistant("*She waves.* Hey.\n\n*A pause.* Sit.\n[pic: a record sto")
        val bubbles = buildBubbles(listOf(reply), "Lilith", emptyList(), split = false, replying = false) { null }
        org.junit.Assert.assertEquals(listOf("*She waves.* Hey.\n\n*A pause.* Sit."), bubbles.map { it.text })
    }

    @Test
    fun chatPhoto() {
        // Another test may have left the real app's loader behind, which needs the app running.
        SingletonImageLoader.setUnsafe(ImageLoader(ApplicationProvider.getApplicationContext<Application>()))
        val file = File.createTempFile("photo", ".png")
        val picture = Bitmap.createBitmap(600, 800, Bitmap.Config.ARGB_8888).apply { eraseColor(0xFF7788CC.toInt()) }
        file.outputStream().use { picture.compress(Bitmap.CompressFormat.PNG, 100, it) }
        val state = chat().copy(
            pinnedKey = null,
            bubbles = listOf(
                bubble(true, "im eepy lol").copy(reaction = "😂"),
                bubble(false, "EEPY"),
                bubble(true, "look at this guy, he fell asleep like this and refuses to move at all").copy(image = "file://${file.path}"),
                bubble(true, "").copy(image = "file://${file.path}", reaction = "❤️"),
                bubble(false, "HIS EAR"),
            ),
        )
        render("chat_photo") { ZeroChatScreen(state, TextFieldValue(""), {}, emptyList(), object : ZeroChatActions {}) }
    }

    @Test
    fun chatContactPhoto() {
        val reply = me.rerere.ai.ui.UIMessage.assistant("ugh fine\n[pic: mirror selfie of a goth woman, 25]\ndon't make it weird")
        val old = me.rerere.ai.ui.UIMessage.assistant("[pic: desk with candles]")
        val bubbles = buildBubbles(
            listOf(old, me.rerere.ai.ui.UIMessage.user("hey send me a pic"), reply), "Lilith", emptyList(), split = true, replying = false,
        ) { null }
        org.junit.Assert.assertEquals(listOf("Photo", "hey send me a pic", "ugh fine", "Photo", "don't make it weird"), bubbles.map { it.summary })
        val loading = File(bubbles[3].image.orEmpty()).name
        val states = me.rerere.rikkahub.service.zero.PhotoFiles.mutableStates
        states.value = mapOf(loading to me.rerere.rikkahub.service.zero.PhotoState(false, "The free service is full right now"))
        try {
            render("chat_contact_photo") {
                ZeroChatScreen(chat().copy(pinnedKey = null, bubbles = bubbles), TextFieldValue(""), {}, emptyList(), object : ZeroChatActions {})
            }
        } finally {
            states.value = emptyMap()
        }
    }

    private fun home() = ZeroHomeState(
        loaded = true,
        chats = listOf(
            chat("Study group", "ok so chapter 4 is the hard one, bring notes", pinned = true, muted = true),
            chat("Zero", "one tear", unread = 2),
            chat("Notes", "", draft = "buy milk"),
            chat("Chef", "Smell it first. Then decide.", mine = true),
            chat("Coach", "10k steps. no excuses"),
            chat("Translator", "Selamat pagi = good morning"),
            chat("Old pal", "hey", archived = true),
        ),
        myName = "Alex",
    ).let { it.copy(main = it.chats[1]) }

    private fun chat(
        name: String, text: String, pinned: Boolean = false, muted: Boolean = false, unread: Int = 0,
        draft: String = "", mine: Boolean = false, archived: Boolean = false,
    ) = HomeChat(
        contactId = name, conversationId = name, name = name, avatar = Avatar.Dummy,
        last = bubble(mine, text), draft = draft, time = clock, pinned = pinned, muted = muted, unread = unread, archived = archived,
    )

    @Test
    fun homeDark() = render("home") { ZeroHomeScreen(home(), null, {}, emptyList(), object : ZeroHomeActions {}) }

    @Test
    fun homeLight() = render("home_light", dark = false) { ZeroHomeScreen(home(), null, {}, emptyList(), object : ZeroHomeActions {}) }

    @Test
    fun settings() = render("settings") { ZeroSettingsScreen(home(), {}, {}, {}, {}, {}) }

    @Test
    fun coreInstructions() = render("core") { ZeroCoreInstructionsScreen(EMOTIONS_EXAMPLE, {}) {} }

    @Test
    fun chatMenu() = render("chat_menu") {
        // The real menu is a popup, which never goes idle under Robolectric, so draw its content in place.
        ZeroChatScreen(chat(), TextFieldValue(""), {}, emptyList(), object : ZeroChatActions {})
        Box(Modifier.fillMaxSize().padding(top = 52.dp, end = 4.dp), contentAlignment = Alignment.TopEnd) {
            Column(Modifier.width(211.dp).background(zero.menu, RoundedCornerShape(16.dp)).padding(vertical = 12.dp)) {
                ChatMenuItems(chat(), object : ZeroChatActions {}, { it }, {}) {}
            }
        }
    }

    @Test
    fun setup() = render("setup") { ZeroSetupScreen(false, null, {}, {}) {} }

    @Test
    fun chatLight() = render("chat_light", dark = false) {
        ZeroChatScreen(chat().copy(typing = true), TextFieldValue("on my way"), {}, emptyList(), object : ZeroChatActions {})
    }
}
