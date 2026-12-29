package me.rerere.rikkahub.service.zero

import me.rerere.ai.core.MessageRole
import me.rerere.ai.provider.TextGenerationParams
import me.rerere.ai.ui.UIMessage
import me.rerere.ai.ui.UIMessagePart
import java.lang.Character.UnicodeScript

/** Thrown while a reply streams in, to stop paying for one that has turned into random words. */
internal class GarbledReply : Exception()

private const val WINDOW = 400
private val UNUSED_TOKEN = Regex("""place[_▁]+holder[_▁]+no[_▁]+\d""")

/**
 * Whether the end of [text] is a model that lost it: words of many alphabets glued together, or tokens
 * it should never write. Real texts that mix languages put spaces or punctuation between them.
 */
internal fun isGarbled(text: String): Boolean {
    val end = text.takeLast(WINDOW)
    if (UNUSED_TOKEN.containsMatchIn(end)) return true
    val scripts = mutableSetOf<UnicodeScript>()
    var glued = 0
    var previous: UnicodeScript? = null
    var i = 0
    while (i < end.length) {
        val c = end.codePointAt(i)
        i += Character.charCount(c)
        val script = if (Character.isLetter(c)) script(c) else null
        if (script != null) {
            scripts += script
            if (previous != null && previous != script) glued++
        }
        previous = script
    }
    return scripts.size >= 4 && glued >= 6
}

/** Japanese mixes kana and kanji in every word, so they count as one. */
private fun script(c: Int): UnicodeScript? = when (val script = UnicodeScript.of(c)) {
    UnicodeScript.HIRAGANA, UnicodeScript.KATAKANA -> UnicodeScript.HAN
    UnicodeScript.COMMON, UnicodeScript.INHERITED, UnicodeScript.UNKNOWN -> null
    else -> script
}

private fun UIMessage.isGarbledReply(): Boolean =
    role == MessageRole.ASSISTANT && parts.any { it is UIMessagePart.Text && isGarbled(it.text) }

/** Stops the reply when the newest message has become garbled. */
internal fun List<UIMessage>.requireReadable() {
    if (lastOrNull()?.isGarbledReply() == true) throw GarbledReply()
}

/** What the model gets to see: reading its own garbled replies makes it write more of them. */
internal fun List<UIMessage>.withoutGarbledReplies(): List<UIMessage> =
    filterNot { it.isGarbledReply() && it.getToolCalls().isEmpty() }

/** The chat from before a garbled reply. The emptied message stays, so the next try takes its place. */
internal fun List<UIMessage>.withReplyCleared(before: List<UIMessage>): List<UIMessage> =
    if (size <= before.size) before else before + last().copy(parts = listOf(UIMessagePart.Text("")), usage = null)

/** Runs [reply], and once more with careful settings when it came out garbled. [clear] removes the bad try. */
internal suspend fun replyReadably(
    params: TextGenerationParams,
    clear: suspend () -> Unit,
    reply: suspend (TextGenerationParams) -> Unit,
) {
    try {
        reply(params)
    } catch (_: GarbledReply) {
        clear()
        try {
            reply(params.copy(temperature = 0.3f, topP = 0.8f))
        } catch (_: GarbledReply) {
            clear()
            error("The AI server sent random words twice. Tap your message to try again.")
        }
    }
}
