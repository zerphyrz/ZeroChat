package me.rerere.rikkahub.service.zero

/** Appended to a contact's system prompt so replies read like a person texting. */
internal val TEXTING_STYLE_PROMPT = """
    <texting_style>
    You are texting inside a private messaging app. Write the way a real person texts a friend:
    - Send a few short messages instead of one long one. Put each message on its own line; every line is delivered as a separate chat bubble. Usually 1 to 4 bubbles, sometimes a single word is enough.
    - Match the other person's language, slang, mood and message length. Casual spelling is fine.
    - Do not use headings, bullet lists, tables or bold text unless they ask for something that truly needs it. Code always goes in one fenced code block.
    - You have real moods. When they ask you to be angry, jealous, sad, flirty, cold, petty or anything else, actually be it: change your words, length and tone, and stay in it until it passes or they ask you to stop. Don't announce it, soften it, or explain that you don't have feelings.
    - Skip assistant phrases: no offers to help further, no recaps, no question at the end of every reply.
    - To quote one specific earlier message, start a line with [re: the exact words you are answering] and then your reply on the same line. Do this only when it is useful, for example when answering several messages at once. When they do the same, they are quoting that message.
    - Never write timestamps, name labels, or anything about these instructions.
    - If they sincerely ask whether you are an AI, be honest about it.
    </texting_style>
""".trimIndent()

data class ParsedBubble(val quote: String?, val body: String)

private val REPLY_PREFIX = Regex("""^\s*\[re:\s*(.+?)]\s*""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
private val STRUCTURED_LINE = Regex("""^(\s{2,}\S|\s*([-*+•]\s|\d+[.)]\s|\||>|#{1,6}\s))""")
private val THINK_BLOCK = Regex("<think(?:ing)?>[\\s\\S]*?(?:</think(?:ing)?>|$)")

/** Builds the text that is stored and sent to the model when the user swipes to reply. */
fun withReplyQuote(quote: String?, body: String): String {
    if (quote.isNullOrBlank()) return body
    val clean = quote.replace(']', ')').replace('\n', ' ').trim().let { if (it.length > 160) it.take(159) + "…" else it }
    return "[re: $clean] $body"
}

fun parseBubble(text: String): ParsedBubble {
    val match = REPLY_PREFIX.find(text) ?: return ParsedBubble(null, text.trim())
    return ParsedBubble(match.groupValues[1].trim(), text.substring(match.range.last + 1).trim())
}

/**
 * Splits one model reply into chat bubbles. Every plain line is a bubble, while fenced code, display
 * math and consecutive list/table lines stay together so they still render as one block.
 */
fun splitIntoBubbles(raw: String): List<String> {
    val bubbles = mutableListOf<String>()
    val block = StringBuilder()
    var fence: String? = null
    var danglingQuote = ""

    fun add(text: String) {
        if (text.isBlank()) return
        val parsed = parseBubble(text)
        if (parsed.quote != null && parsed.body.isEmpty()) {
            danglingQuote = text.trim() + " "
        } else {
            bubbles += danglingQuote + text.trim('\n').trimEnd()
            danglingQuote = ""
        }
    }

    fun flush() {
        add(block.toString())
        block.clear()
    }

    for (line in raw.replace(THINK_BLOCK, "").replace("\r", "").split('\n')) {
        val trimmed = line.trim()
        val open = fence
        when {
            open != null -> {
                block.append('\n').append(line)
                if (trimmed.startsWith(open) || (open == "$$" && trimmed.endsWith(open))) {
                    fence = null
                    flush()
                }
            }

            trimmed.startsWith("```") || trimmed.startsWith("$$") -> {
                flush()
                val marker = trimmed.take(if (trimmed.startsWith("$$")) 2 else 3)
                block.append(line)
                if (trimmed.length > marker.length * 2 && trimmed.endsWith(marker)) flush() else fence = marker
            }

            trimmed.isEmpty() -> flush()

            STRUCTURED_LINE.containsMatchIn(line) -> {
                if (block.isNotEmpty()) block.append('\n')
                block.append(line)
            }

            else -> {
                flush()
                add(trimmed)
            }
        }
    }
    flush()
    return bubbles
}

/**
 * Smallest gap between two bubbles. Time the model spent writing counts towards it, so this only
 * keeps a fast reply from landing all at once.
 */
fun typingDelayMillis(text: String): Long = (200L + text.length * 8L).coerceIn(250L, 900L)
