package me.rerere.rikkahub.service.zero

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TextingStyleTest {
    @Test
    fun everyPlainLineIsItsOwnBubble() {
        assertEquals(listOf("wait", "you did WHAT", "lmao"), splitIntoBubbles("wait\nyou did WHAT\n\nlmao\n"))
    }

    @Test
    fun codeListsAndMathStayTogether() {
        val text = "here\n```kotlin\nval a = 1\n\nval b = 2\n```\ntry:\n- one\n- two\n$$\nx^2\n$$\ndone"
        assertEquals(
            listOf("here", "```kotlin\nval a = 1\n\nval b = 2\n```", "try:", "- one\n- two", "$$\nx^2\n$$", "done"),
            splitIntoBubbles(text),
        )
    }

    @Test
    fun unfinishedFenceIsOneBubble() {
        assertEquals(listOf("ok", "```\nhalf\n\nmore"), splitIntoBubbles("ok\n```\nhalf\n\nmore"))
    }

    @Test
    fun hiddenThinkingIsNeverShown() {
        assertEquals(listOf("hey"), splitIntoBubbles("<think>plan\nmore</think>\nhey"))
        assertEquals(emptyList<String>(), splitIntoBubbles("<think>still going"))
    }

    @Test
    fun quotesRoundTripAndAttachToTheNextLine() {
        val sent = withReplyQuote("I left [your] keys", "thanks so much")
        assertEquals(ParsedBubble("I left [your) keys", "thanks so much"), parseBubble(sent))
        assertEquals(listOf("[re: what is this] Soup"), splitIntoBubbles("[re: what is this]\nSoup"))
        assertNull(parseBubble("[real] talk").quote)
    }

    @Test
    fun typingDelayIsBounded() {
        assertEquals(100L, typingDelayMillis(""))
        assertEquals(400L, typingDelayMillis("x".repeat(500)))
    }

    @Test
    fun leakedLabelIsDroppedButTheWordIsNot() {
        assertEquals(listOf("Hey you 🌙", "sup"), splitIntoBubbles("responseHey you 🌙\nsup"))
        assertEquals(listOf("hey"), splitIntoBubbles("response\nhey"))
        for (text in listOf("response time is bad", "responses pls", "response?")) assertEquals(listOf(text), splitIntoBubbles(text))
    }

    @Test
    fun reactionsAreNotBubbles() {
        assertEquals(listOf("stop it"), splitIntoBubbles("[react: 😂]\nstop it"))
        assertEquals(emptyList<String>(), splitIntoBubbles("[react: ❤️]"))
        assertEquals("❤️", reactionIn("[react: ❤️]"))
        assertNull(reactionIn("[react: lol]"))
        assertNull(reactionIn("hey"))
    }

    @Test
    fun oneBubbleCanHoldParagraphs() {
        assertEquals(listOf("ok so", "first part\n\nsecond part"), splitIntoBubbles("ok so\nfirst part<br><br>second part<br>"))
        assertEquals(listOf("```html\na<br>b\n```"), splitIntoBubbles("```html\na<br>b\n```"))
    }
}
