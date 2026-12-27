package me.rerere.rikkahub.service.zero

import android.app.Application
import me.rerere.rikkahub.data.model.Assistant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class ZeroChatStoreTest {
    @Test
    fun coreInstructionsComeLastAndSurviveARestart() {
        val context = RuntimeEnvironment.getApplication()
        ZeroChatStore(context).update { it.copy(coreInstructions = "Be furious.", thought = "at {{gym}}") }

        val prompt = ZeroChatStore(context).decorate(Assistant(systemPrompt = "You are Zero.")).systemPrompt

        assertTrue(prompt.startsWith("You are Zero."))
        assertTrue(prompt.indexOf("Be furious.") > prompt.indexOf("</texting_style>"))
        assertTrue(prompt.endsWith("Be furious.\n</core_instructions>"))
        assertTrue("{{" !in prompt)
    }

    @Test
    fun roleplayReplacesTextingForThatContactOnly() {
        val store = ZeroChatStore(RuntimeEnvironment.getApplication())
        val lilith = Assistant(systemPrompt = "You are Lilith.")
        val other = Assistant(systemPrompt = "You are Zero.")
        store.update {
            ZeroChatState(
                roleplay = setOf(lilith.id.toString()), scenes = mapOf(lilith.id.toString() to "a {rainy} gig"), replyLength = ReplyLength.LONG,
            )
        }
        val prompt = store.decorate(lilith).systemPrompt
        assertTrue("<roleplay_style>" in prompt && "<texting_style>" !in prompt)
        assertTrue("a (rainy) gig" in prompt && "paragraphs per reply" in prompt)
        val plain = store.decorate(other).systemPrompt
        assertTrue("<texting_style>" in plain && "<roleplay_style>" !in plain && "gig" !in plain)
        assertTrue(!store.state.value.splits(lilith.id) && store.state.value.splits(other.id))
    }

    @Test
    fun withoutExtrasTheContactIsUntouched() {
        val store = ZeroChatStore(RuntimeEnvironment.getApplication())
        store.update { ZeroChatState(textLikeAPerson = false, photoSource = PhotoSource.OFF) }
        assertEquals("You are Zero.", store.decorate(Assistant(systemPrompt = "You are Zero.")).systemPrompt)
    }
}
