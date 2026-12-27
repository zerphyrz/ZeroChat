package me.rerere.rikkahub.service.zero

import kotlinx.serialization.Serializable

/** How much the contacts write. [prompt] is added after the texting style, which describes [NATURAL]. */
@Serializable
enum class ReplyLength(val label: String, private val rule: String?) {
    VERY_SHORT("Very short", "Keep nearly every reply to one bubble of one to eight words. Two bubbles at most. Go longer only when they ask for it."),
    SHORT("Short", "Keep replies to one or two bubbles of a single sentence each. A story or a serious moment gets three or four sentences."),
    NATURAL("Natural (mixed)", null),
    LONG("Long", "Usually write one bubble of three to six full sentences. Stories, feelings, rants and deep questions get 150 to 300 words, with paragraphs. A tiny reply is a rare exception."),
    VERY_LONG("Very long", "Write a long, detailed text of 200 to 400 words nearly every time, in paragraphs inside one bubble, full of specifics, feelings and tangents. Only a plain yes or no question may get less.");

    val prompt: String?
        get() = rule?.let { "<reply_length>\nThey chose how long your texts are. This replaces the length guidance above, whatever length your earlier replies had.\n$it\n</reply_length>" }
}
