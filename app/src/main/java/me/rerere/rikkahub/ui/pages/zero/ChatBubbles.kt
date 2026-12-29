package me.rerere.rikkahub.ui.pages.zero

import me.rerere.ai.core.MessageRole
import me.rerere.ai.ui.ToolApprovalState
import me.rerere.ai.ui.UIMessage
import me.rerere.ai.ui.UIMessagePart
import me.rerere.rikkahub.data.ai.tools.ASK_USER_TOOL_NAME
import me.rerere.rikkahub.data.model.Conversation
import me.rerere.rikkahub.service.zero.OutgoingMessage
import me.rerere.rikkahub.service.zero.PhotoFiles
import me.rerere.rikkahub.service.zero.isolatePhotos
import me.rerere.rikkahub.service.zero.parseBubble
import me.rerere.rikkahub.service.zero.withReplyQuote
import me.rerere.rikkahub.service.zero.photoIn
import me.rerere.rikkahub.service.zero.reactionIn
import me.rerere.rikkahub.service.zero.splitIntoBubbles
import me.rerere.rikkahub.service.zero.withoutLeakedLabel
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.uuid.Uuid

data class BubbleQuote(val author: String, val text: String, val mine: Boolean, val targetKey: String?)

data class BubbleFile(val name: String, val url: String, val mime: String)

data class BubbleApproval(val toolCallId: String, val toolName: String, val details: String, val question: Boolean)

data class ChatBubble(
    val key: String,
    /** Null while the message is still waiting in the outbox. */
    val messageId: Uuid?,
    /** Position inside the message, in the order [bubblePieces] lists them. */
    val index: Int,
    val mine: Boolean,
    val text: String,
    val time: Long,
    val quote: BubbleQuote? = null,
    val image: String? = null,
    val file: BubbleFile? = null,
    val approval: BubbleApproval? = null,
    val delivery: Delivery? = null,
    /** Emoji the contact put on this message. */
    val reaction: String? = null,
    /** Description of a photo the contact sent; [image] is where it will be once it is made. */
    val photo: String? = null,
) {
    /** One-line description used for quotes, the pinned bar, previews and copying. */
    val summary: String
        get() = when {
            text.isNotBlank() -> text
            image != null -> "Photo"
            file != null -> file.name
            approval != null -> "Waiting for your answer"
            else -> ""
        }
}

/** Where a bubble's content sits inside its message. */
internal data class BubblePiece(
    val part: Int,
    val segment: Int,
    val text: String = "",
    val image: String? = null,
    val file: BubbleFile? = null,
    val approval: BubbleApproval? = null,
    val photo: String? = null,
)

private val MARKDOWN_IMAGE = Regex("""!\[([^\]\n]*)]\(\s*<?([^)\s>]+)>?(?:\s+"[^"]*")?\s*\)""")

internal fun UIMessage.bubblePieces(split: Boolean): List<BubblePiece> = buildList {
    val assistant = role == MessageRole.ASSISTANT
    parts.forEachIndexed { index, part ->
        when (part) {
            is UIMessagePart.Text -> textSegments(part.text, assistant, split).forEachIndexed { segment, text ->
                val photo = if (assistant) photoIn(text) else null
                val picture = MARKDOWN_IMAGE.matchEntire(text.trim()).takeIf { assistant }
                add(
                    if (photo != null) {
                        BubblePiece(index, segment, image = "file://" + PhotoFiles.of(id, photo).absolutePath, photo = photo)
                    } else if (picture != null) {
                        BubblePiece(index, segment, text = picture.groupValues[1], image = picture.groupValues[2])
                    } else {
                        BubblePiece(index, segment, text = text)
                    }
                )
            }

            is UIMessagePart.Image -> add(BubblePiece(index, 0, image = part.url))
            is UIMessagePart.Document -> add(BubblePiece(index, 0, file = BubbleFile(part.fileName, part.url, part.mime)))
            is UIMessagePart.Video -> add(BubblePiece(index, 0, file = BubbleFile("Video", part.url, "video/*")))
            is UIMessagePart.Audio -> add(BubblePiece(index, 0, file = BubbleFile("Audio", part.url, "audio/*")))
            is UIMessagePart.ToolCall -> if (part.approvalState is ToolApprovalState.Pending) {
                add(
                    BubblePiece(
                        index, 0,
                        approval = BubbleApproval(
                            part.toolCallId, part.toolName, part.arguments, question = part.toolName == ASK_USER_TOOL_NAME,
                        ),
                    )
                )
            }

            else -> Unit
        }
    }
}

/** A photo or reaction line that is still being written. */
private val UNFINISHED_TAG = Regex("""\[(?:pic|react):[^]]*$""", RegexOption.IGNORE_CASE)

private fun textSegments(text: String, assistant: Boolean, split: Boolean): List<String> = when {
    !assistant -> listOf(text.trim()).filter { it.isNotEmpty() }
    !split && UNFINISHED_TAG.containsMatchIn(text) -> textSegments(UNFINISHED_TAG.replace(text, ""), true, false)
    !split && isolatePhotos(text) != text -> isolatePhotos(text).lines().fold(mutableListOf(StringBuilder())) { blocks, line ->
        if (photoIn(line) != null) blocks += listOf(StringBuilder(line), StringBuilder()) else blocks.last().append(line).append('\n')
        blocks
    }.flatMap { textSegments(it.toString(), assistant = photoIn(it.toString()) == null, split = false) }
    !split -> listOf(withoutLeakedLabel(text).lineSequence().filterNot { it.isReactionLine() }.joinToString("\n").trim()).filter { it.isNotEmpty() }
    // A picture always gets its own bubble, even in the middle of a paragraph.
    else -> splitIntoBubbles(MARKDOWN_IMAGE.replace(text) { "\n\n${it.value}\n\n" })
}

private fun String.isReactionLine() = trimStart().startsWith("[react:", ignoreCase = true) && trimEnd().endsWith(']')

internal fun UIMessage.reaction(): String? = parts.filterIsInstance<UIMessagePart.Text>().firstNotNullOfOrNull { reactionIn(it.text) }

internal fun bubbleKey(messageId: Uuid, index: Int) = "$messageId#$index"

/**
 * Flattens the conversation into bubbles, oldest first.
 *
 * @param shown how many bubbles of a message are visible yet; null means all of them.
 */
internal fun buildBubbles(
    messages: List<UIMessage>,
    contact: String,
    outbox: List<OutgoingMessage>,
    split: Boolean,
    replying: Boolean,
    shown: (UIMessage) -> Int?,
): List<ChatBubble> {
    val result = mutableListOf<ChatBubble>()
    val lastReply = messages.indexOfLast { it.role == MessageRole.ASSISTANT || it.role == MessageRole.TOOL }

    fun add(message: UIMessage, id: Uuid?, keyId: Uuid, time: Long, delivery: Delivery?) {
        val mine = message.role == MessageRole.USER
        val pieces = message.bubblePieces(split)
        val limit = if (mine) pieces.size else shown(message) ?: pieces.size
        // A single picture carries the text as its caption, as it would when sent from the gallery.
        val caption = pieces.takeIf { mine && it.count { p -> p.image != null } == 1 && it.size == 2 }
            ?.firstOrNull { it.image == null && it.file == null && it.approval == null }
        pieces.take(limit).forEachIndexed { index, piece ->
            if (piece === caption) return@forEachIndexed
            val parsed = parseBubble(caption?.text ?: piece.text)
            val quote = parsed.quote?.let { quoted -> resolveQuote(quoted, result, mine, contact) }
            result += ChatBubble(
                key = bubbleKey(keyId, index),
                messageId = id,
                index = index,
                mine = mine,
                text = parsed.body,
                time = time,
                quote = quote,
                image = piece.image,
                photo = piece.photo,
                file = piece.file,
                approval = piece.approval,
                delivery = delivery,
            )
        }
    }

    messages.forEachIndexed { index, message ->
        when (message.role) {
            MessageRole.USER -> add(
                message, message.id, message.id, message.createdAt.epochMillis(),
                if (index < lastReply || replying) Delivery.READ else Delivery.SENT,
            )

            MessageRole.ASSISTANT -> {
                message.reaction()?.let { emoji ->
                    val target = result.indexOfLast { it.mine }
                    if (target >= 0) result[target] = result[target].copy(reaction = emoji)
                }
                add(message, message.id, message.id, message.createdAt.epochMillis(), null)
            }
            else -> Unit
        }
    }
    outbox.forEach { waiting ->
        add(UIMessage(role = MessageRole.USER, parts = waiting.parts), null, waiting.id, waiting.createdAt, Delivery.PENDING)
    }
    return result
}

/** Finds the quoted bubble, preferring the newest match. */
private fun resolveQuote(quoted: String, earlier: List<ChatBubble>, mine: Boolean, contact: String): BubbleQuote {
    val needle = quoted.trim().trimEnd('…', '.').trim()
    val target = earlier.lastOrNull { needle.isNotEmpty() && it.summary.replace('\n', ' ').contains(needle, ignoreCase = true) }
    val fromMe = target?.mine ?: !mine
    return BubbleQuote(if (fromMe) "You" else contact, target?.summary ?: quoted, fromMe, target?.key)
}

/** Removes one bubble without touching the rest of its message. */
internal fun Conversation.withoutBubbles(bubbles: List<ChatBubble>, split: Boolean): Conversation {
    val byMessage = bubbles.filter { it.messageId != null }.groupBy { it.messageId }
    if (byMessage.isEmpty()) return this
    val nodes = messageNodes.mapNotNull { node ->
        val current = node.currentMessage
        val removed = byMessage[current.id] ?: return@mapNotNull node
        val pieces = current.bubblePieces(split)
        val gone = removed.mapNotNull { pieces.getOrNull(it.index) }.toMutableSet()
        // The caption shares its picture's bubble, so it goes with it.
        if (removed.any { it.mine && it.image != null && it.text.isNotEmpty() }) gone += pieces.filter { it.text.isNotEmpty() }
        val parts = current.parts.mapIndexedNotNull { index, part ->
            val own = pieces.filter { it.part == index }
            val left = own.filterNot { it in gone }
            when {
                own.isEmpty() || left.size == own.size -> part
                left.isEmpty() -> null
                part is UIMessagePart.Text -> part.copy(text = left.joinToString("\n\n") { it.source(split) })
                else -> part
            }
        }
        val stillThere = parts.any { it !is UIMessagePart.Reasoning && it !is UIMessagePart.Thinking }
        if (!stillThere) return@mapNotNull null
        node.copy(messages = node.messages.map { if (it.id == current.id) it.copy(parts = parts) else it })
    }
    return copy(messageNodes = nodes, updateAt = Instant.now())
}

/** Changes the words of one bubble and nothing else. */
internal fun Conversation.withEditedBubble(bubble: ChatBubble, text: String, split: Boolean): Conversation {
    val at = messageNodes.indexOfFirst { it.currentMessage.id == bubble.messageId }
    val node = messageNodes.getOrNull(at) ?: return this
    val current = node.currentMessage
    val parts = if (bubble.mine) {
        current.parts.filterNot { it is UIMessagePart.Text } + UIMessagePart.Text(withReplyQuote(bubble.quote?.text, text.trim()))
    } else {
        val pieces = current.bubblePieces(split)
        val piece = pieces.getOrNull(bubble.index) ?: return this
        val part = current.parts[piece.part] as? UIMessagePart.Text ?: return this
        val words = piece.copy(text = withReplyQuote(parseBubble(piece.text).quote, text.trim()))
        val lines = listOfNotNull(reactionIn(part.text)?.let { "[react: $it]" }) +
            pieces.filter { it.part == piece.part }.map { (if (it === piece) words else it).source(split) }
        current.parts.mapIndexed { index, old -> if (index == piece.part) part.copy(text = lines.joinToString("\n\n")) else old }
    }
    val edited = copy(
        messageNodes = messageNodes.toMutableList().also { nodes ->
            nodes[at] = node.copy(messages = node.messages.map { if (it.id == current.id) it.copy(parts = parts) else it })
        },
        updateAt = Instant.now(),
    )
    // A summary written from the old words would keep them alive.
    return if (at <= contextSummaryUpToIndex) edited.forgetSummary() else edited
}

/** Ends the conversation at [bubble]; later bubbles of the same message go too. */
internal fun Conversation.rewoundTo(bubble: ChatBubble, split: Boolean): Conversation {
    val at = messageNodes.indexOfFirst { it.currentMessage.id == bubble.messageId }
    if (at < 0) return this
    val cut = copy(messageNodes = messageNodes.take(at + 1)).forgetSummary()
    if (bubble.mine) return cut
    val last = messageNodes[at].currentMessage
    val later = (bubble.index + 1 until last.bubblePieces(split).size).map { bubble.copy(index = it) }
    return cut.withoutBubbles(later, split).let { shorter ->
        // The result of a tool call is gone, so the call has to go as well.
        shorter.copy(messageNodes = shorter.messageNodes.map { node ->
            if (node.currentMessage.id != last.id) node else node.copy(messages = node.messages.map { message ->
                if (message.id == last.id) message.copy(parts = message.parts.filterNot { it is UIMessagePart.ToolCall }) else message
            })
        })
    }
}

private fun BubblePiece.source(split: Boolean) = when {
    photo != null -> "[pic: $photo]"
    image != null -> "![$text]($image)"
    !split || needsMarkdown(text) -> text
    else -> text.replace("\n", "<br>") // still one bubble after it is split again
}

/** Drops messages older than [seconds]; returns null when nothing expired. */
internal fun Conversation.withoutExpired(seconds: Long, now: Long): Conversation? {
    val limit = now - seconds * 1000
    val kept = messageNodes.dropWhile { it.currentMessage.createdAt.epochMillis() < limit }
        // Never leave a tool result without the call it answers.
        .dropWhile { it.role == MessageRole.TOOL }
    return if (kept.size == messageNodes.size) null else copy(messageNodes = kept).forgetSummary()
}

/** Message positions changed, so anything that refers to them has to go. */
internal fun Conversation.forgetSummary(): Conversation = copy(
    truncateIndex = -1,
    contextSummary = null,
    contextSummaryUpToIndex = -1,
    updateAt = Instant.now(),
)

internal fun ChatBubble.day(): LocalDate = Instant.ofEpochMilli(time).atZone(ZoneId.systemDefault()).toLocalDate()

internal val WEB_LINK = Regex("""https?://[^\s<>()\[\]"]+""")

/**
 * Where sending [bubble] again picks up: the last of the own messages sent together with it, since those
 * were answered together. The second value tells whether own messages after that would be lost.
 */
internal fun List<ChatBubble>.resendPoint(bubble: ChatBubble): Pair<ChatBubble, Boolean>? {
    val start = indexOfFirst { it.key == bubble.key }
    if (start < 0) return null
    val together = drop(start).takeWhile { it.mine && it.messageId != null }
    val last = together.lastOrNull() ?: return null
    return last to drop(start + together.size).any { it.mine && it.messageId != null }
}
