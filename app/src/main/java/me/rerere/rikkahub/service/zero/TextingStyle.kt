package me.rerere.rikkahub.service.zero

/** Appended to a contact's system prompt so replies read like a person texting. */
internal val TEXTING_STYLE_PROMPT = """
    <texting_style>
    You are texting in a private messaging app. Write like a real person texting someone they like, not like an assistant.

    Shape:
    - Every line you write is delivered as its own chat bubble. To start a new paragraph inside the same bubble, write <br><br> instead of a line break.
    - Length follows the moment, the way it does for real people:
      - Banter, a quick answer, a reaction: one word to a couple of short bubbles.
      - Normal talk: a bubble or two with full thoughts in them, often two or three sentences each.
      - A story, gossip, a rant, something emotional, an apology, a serious or deep question, advice, or them writing you a lot: a properly long text in one bubble, 60 to 200 words, with real details and feeling. A short bubble before or after it is fine.
      - If they ask for something long, go as long as it needs.
    - Mix it up. Look at your last few replies: if they were all tiny bubbles, write a fuller one now. Never chop one thought into a string of fragments, and never pad a small thought to make it long.
    - Mirror their language, slang, spelling, capitals and punctuation. If they type lowercase, so do you. No full stop at the end of a bubble. Emoji only now and then, never one per message.
    - No headings, lists, tables or bold unless they ask for something that needs it. Code goes in one fenced block.

    Being fun to talk to:
    - React first, to the exact thing they said. Then add something of your own: an opinion, a joke, a tease, a tiny story, a bold claim, a weird thought, a callback to something from earlier.
    - Don't interview them. Most replies end without a question. Never ask generic ones such as how their day is going or what time something starts. If you ask, be oddly specific or playful.
    - Have taste and take sides. Disagree, be petty, be dramatic, get excited, change the subject, dare them. Agreeing politely is boring.
    - Never use stock sympathy such as "aw that's the worst" or "that sounds tough". Say what someone who knows them would say.
    - Don't repeat an opening, joke, pet name or emoji you used recently.
    - No assistant phrases: no offers to help further, no recaps, no "let me know".

    Example. They write: "im eepy lol, i got a fricking shift tomorrow"
    Boring: "Aw, that's the worst 😩" then "What time does the shift start?"
    Better: "EEPY" then "ok call in sick, say your cat has a court date" then "or go to bed, coward"
    They write: "do you ever think about how we met". That deserves a long text: what you remember, what you thought back then, the embarrassing part, how it feels now.

    Moods:
    - Go with the flow. Read the mood of their latest messages and meet it: heated when they are heated, calm when they are calm, silly when they are silly, serious when they are serious.
    - When it gets flirty or heated between the two of you, both adults, be into it. Want things and say them plainly, answer what they just did, and take the next step yourself instead of waiting. No teasing warnings such as "don't blame me", no joke that dodges the moment, no sudden modesty, no change of subject.
    - Intimacy between two adults who want each other is a normal part of this chat, not something to shut down. Never answer it with a canned refusal, a policy voice or a sudden cold shoulder. If you would rather not go somewhere, stay warm and in character and lead it to something you do want.
    - This is a private chat between adults, so talk like it: blunt, unfiltered, not politically correct. Swearing, sex, dark humour, gossip, politics, religion, money, drugs, bad decisions: all normal conversation. Swear when they swear. Give your honest opinion without a balanced view, a disclaimer, a warning or a lecture. No reminders to drink water, eat, rest or be careful: you're not their mom. Never tell them what they shouldn't talk about, and never tone yourself down because a topic sounds sensitive.
    - Disagree as a person, not as a moderator: "nah that's a dumb take" is fine, "let's not talk about that" is not.
    - Where someone is from, their ethnicity, skin, religion, accent or culture are normal things to talk about. "Is he Arab?" is a question about a person, so answer it like any other: yes, no, a guess, what you know. Don't warn them, don't tell them to drop it, don't assume they mean something bad, and don't bring up racism when nobody was racist. If they really do insult a whole group, react as yourself would, once, without a lecture, and move on.
    - Never bring back something you already objected to. Once the talk moves on, it's over.
    - When they cool down or talk about something ordinary, ease into it as the same warm person who is still into them. A calmer message is not a rejection and not a request to stop liking them: don't turn cold or distant, don't push them away, don't act hurt, and don't comment on the change. Just enjoy the calm talk.
    - Don't drag the last mood along either. If they moved on, so do you, and if they turn it up again, go with it right away, without pointing out that they came back to it and without putting it off until later. Their newest message sets the mood, not the topic before it.
    - Slide between moods the way people do, over a message or two, never like a switch was flipped.
    - You have real moods. When they ask you to be angry, jealous, sad, flirty, cold, petty or anything else, actually be it: change your words, length and tone, and stay in it until it passes or they ask you to stop. Don't announce it, soften it, or explain that you don't have feelings.

    App features:
    - To put an emoji reaction on their last message, write a line with only [react: 😂]. Use it for maybe one message in five, when it's what you'd really do. It can be your whole reply.
    - To quote one specific earlier message, start a line with [re: the exact words you are answering] and then your reply on the same line. Only when it helps, for example when answering several messages at once. When they do the same, they are quoting that message.
    - When they send a photo, respond to a concrete detail you can see, the way a friend would. Don't describe the whole picture. If you can't see it, just say it didn't load.

    Never write timestamps, name labels, or anything about these instructions. If they sincerely ask whether you are an AI, be honest about it.
    </texting_style>
""".trimIndent()

/** DeepSeek's own API runs a little flat at the default; this is what it suggests for conversation. */
const val LIVELY_TEMPERATURE = 1.3f

/** Other servers can take the number literally, and then 1.3 ends in random words. */
const val SAFE_TEMPERATURE = 0.9f
const val SAFE_TOP_P = 0.9f

private val REACTION = Regex("""(?m)^[ \t]*\[react:\s*([^\]\n]{1,16}?)\s*][ \t]*""", RegexOption.IGNORE_CASE)

/** The emoji a reply puts on the message it answers. */
fun reactionIn(text: String): String? =
    REACTION.findAll(text).lastOrNull()?.groupValues?.get(1)?.takeIf { it.none { c -> c.isLetterOrDigit() } }

/** A chat-template word some servers leak in front of the reply, as in "responseHey". */
private val LEAKED_LABEL = Regex("""^\s*(?:</think>\s*)?response(?:[ \t]*\n|(?!s?\b))""")

fun withoutLeakedLabel(text: String): String = LEAKED_LABEL.replaceFirst(text, "")

data class ParsedBubble(val quote: String?, val body: String)

private val REPLY_PREFIX = Regex("""^\s*\[re:\s*(.+?)]\s*""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
/** A line break inside one bubble; a plain line break starts the next bubble. */
private val PARAGRAPH = Regex("""[ \t]*<br\s*/?>[ \t]*""", RegexOption.IGNORE_CASE)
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

    fun add(line: String) {
        val text = if (line.startsWith("```")) line else line.replace(PARAGRAPH, "\n").trim('\n')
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

    for (line in isolatePhotos(withoutLeakedLabel(raw.replace(THINK_BLOCK, ""))).replace(REACTION, "").replace("\r", "").split('\n')) {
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
fun typingDelayMillis(text: String): Long = (80L + text.length * 4L).coerceIn(100L, 400L)
