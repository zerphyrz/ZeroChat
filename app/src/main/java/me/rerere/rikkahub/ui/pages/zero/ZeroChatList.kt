package me.rerere.rikkahub.ui.pages.zero

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Reply
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import kotlinx.coroutines.launch
import me.rerere.rikkahub.service.zero.PhotoFiles
import me.rerere.rikkahub.service.zero.PhotoSource
import me.rerere.rikkahub.ui.components.richtext.MarkdownBlock
import me.rerere.rikkahub.ui.components.ui.ImagePreviewDialog
import me.rerere.rikkahub.ui.hooks.HapticPattern
import java.io.File
import java.time.LocalDate
import kotlin.math.roundToInt

private val PHOTO_WIDTH = 252.dp
private const val LONG_TEXT = 900

/** The start of a very long message, cut between words. */
internal fun collapsed(text: String): String =
    if (text.length <= LONG_TEXT) text else text.take(LONG_TEXT - 130).let { it.substring(0, it.lastIndexOfAny(charArrayOf(' ', '\n')).takeIf { i -> i > 0 } ?: it.length) }.trimEnd()

internal sealed interface ChatRow {
    val key: String

    data class Message(val bubble: ChatBubble, val first: Boolean) : ChatRow {
        override val key get() = bubble.key
    }

    data class Day(val date: LocalDate) : ChatRow {
        override val key get() = "day:$date"
    }
}

/** Newest first, ready for a reversed list. */
internal fun chatRows(bubbles: List<ChatBubble>): List<ChatRow> = buildList {
    var previous: ChatBubble? = null
    val days = mutableSetOf<LocalDate>()
    for (bubble in bubbles) {
        val day = bubble.day()
        val newDay = days.add(day)
        if (newDay) add(ChatRow.Day(day))
        add(ChatRow.Message(bubble, first = newDay || previous?.mine != bubble.mine))
        previous = bubble
    }
}.asReversed()

@Composable
internal fun ChatList(
    state: ZeroChatUiState,
    rows: List<ChatRow>,
    listState: LazyListState,
    selected: Set<String>,
    highlighted: String?,
    actions: ZeroChatActions,
    onSelect: (ChatBubble) -> Unit,
    onReply: (ChatBubble) -> Unit,
    onQuote: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyColumn(
        state = listState,
        reverseLayout = true,
        contentPadding = PaddingValues(top = 8.dp, bottom = 6.dp),
        modifier = modifier.fillMaxSize().tinyScrollbar(listState),
    ) {
        items(rows, key = { it.key }, contentType = { it::class }) { row ->
            when (row) {
                is ChatRow.Day -> Box(
                    Modifier.fillMaxWidth().padding(top = 11.dp), contentAlignment = Alignment.Center,
                ) { Chip(dayLabel(row.date)) }

                is ChatRow.Message -> MessageRow(
                    state, row, row.key in selected, selected.isNotEmpty(), row.key == highlighted,
                    actions, onSelect, onReply, onQuote,
                    Modifier.animateItem(fadeInSpec = tween(140), fadeOutSpec = tween(100)),
                )
            }
        }
    }
}

@Composable
private fun Chip(text: String) {
    Box(
        Modifier
            .clip(RoundedCornerShape(9.dp))
            .background(zero.menu)
            .padding(horizontal = 11.dp, vertical = 6.dp)
    ) { ZText(text, 12.5.sp, color = zero.secondary) }
}

/** The barely visible sliver on the right edge that fades out when scrolling stops. */
@Composable
private fun Modifier.tinyScrollbar(state: LazyListState): Modifier {
    val alpha by animateFloatAsState(
        targetValue = if (state.isScrollInProgress) 1f else 0f,
        animationSpec = if (state.isScrollInProgress) tween(80) else tween(450, delayMillis = 900),
        label = "scrollbar",
    )
    val color = zero.text.copy(alpha = 0.25f)
    return drawWithContent {
        drawContent()
        val info = state.layoutInfo
        val visible = info.visibleItemsInfo
        if (alpha == 0f || visible.isEmpty() || info.totalItemsCount <= visible.size) return@drawWithContent
        val average = visible.sumOf { it.size }.toFloat() / visible.size
        val total = (average * info.totalItemsCount).coerceAtLeast(size.height)
        val height = (size.height * size.height / total).coerceAtLeast(8.dp.toPx())
        val scrolled = state.firstVisibleItemIndex * average + state.firstVisibleItemScrollOffset
        val fraction = (scrolled / (total - size.height).coerceAtLeast(1f)).coerceIn(0f, 1f)
        val width = 4.dp.toPx()
        drawRoundRect(
            color = color,
            topLeft = Offset(size.width - width, (size.height - height) * (1f - fraction)),
            size = Size(width, height),
            cornerRadius = CornerRadius(width / 2),
            alpha = alpha,
        )
    }
}

@Composable
private fun MessageRow(
    state: ZeroChatUiState,
    row: ChatRow.Message,
    selected: Boolean,
    selecting: Boolean,
    highlighted: Boolean,
    actions: ZeroChatActions,
    onSelect: (ChatBubble) -> Unit,
    onReply: (ChatBubble) -> Unit,
    onQuote: (String) -> Unit,
    modifier: Modifier,
) {
    val bubble = row.bubble
    val haptics = zeroHaptics()
    val scope = rememberCoroutineScope()
    val offset = remember { Animatable(0f) }
    var drag by remember { mutableFloatStateOf(0f) }
    val reply by rememberUpdatedState(onReply)
    val flash by animateFloatAsState(if (selected || highlighted) 1f else 0f, tween(250), label = "highlight")
    val accent = zero.accent

    Box(
        modifier
            .fillMaxWidth()
            .padding(top = if (row.first) 11.dp else 2.7.dp)
            .drawWithContent {
                drawContent()
                if (flash > 0f) drawRect(accent, alpha = 0.22f * flash)
            }
            .pointerInput(bubble.key, selecting) {
                if (selecting || bubble.messageId == null) return@pointerInput
                val trigger = 56.dp.toPx()
                fun settle() {
                    if (drag >= trigger) reply(bubble)
                    drag = 0f
                    scope.launch { offset.animateTo(0f, spring(dampingRatio = 0.75f, stiffness = 500f)) }
                }
                detectHorizontalDragGestures(
                    onDragEnd = ::settle,
                    onDragCancel = { drag = 0f; settle() },
                ) { change, amount ->
                    val before = drag
                    drag = (drag + amount).coerceIn(0f, trigger * 1.5f)
                    if (drag > 0f) change.consume()
                    if (before < trigger && drag >= trigger) haptics.perform(HapticPattern.Tick)
                    scope.launch { offset.snapTo(drag.coerceAtMost(trigger * 1.15f)) }
                }
            }
            .combinedClickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onLongClick = { if (bubble.messageId != null) { haptics.perform(HapticPattern.Pop); onSelect(bubble) } },
                onClick = {
                    if (selecting && bubble.messageId != null) onSelect(bubble)
                    // The tick alone is a small target, so the whole unanswered message asks again.
                    else if (!selecting && state.unanswered && bubble.delivery == Delivery.SENT) actions.retry()
                },
            ),
    ) {
        if (offset.value > 1f) {
            Box(
                Modifier
                    .align(Alignment.CenterStart)
                    .padding(start = 10.dp)
                    .alpha((offset.value / 120f).coerceIn(0f, 1f))
                    .size(30.dp)
                    .background(zero.jump, CircleShape),
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.AutoMirrored.Rounded.Reply, null, tint = zero.text, modifier = Modifier.size(18.dp)) }
        }
        Bubble(
            state, bubble, row.first, selecting, actions, onSelect, onQuote,
            Modifier
                .align(if (bubble.mine) Alignment.CenterEnd else Alignment.CenterStart)
                .offset { IntOffset(offset.value.roundToInt(), 0) }
                .padding(bottom = if (bubble.reaction != null) 21.dp else 0.dp),
        )
        bubble.reaction?.let { emoji ->
            Box(
                Modifier
                    .align(if (bubble.mine) Alignment.BottomEnd else Alignment.BottomStart)
                    .padding(horizontal = 26.dp)
                    .background(zero.background, CircleShape)
                    .padding(1.5.dp)
                    .background(zero.incoming, CircleShape)
                    .padding(horizontal = 7.dp, vertical = 3.dp),
            ) { ZText(emoji, 14.sp) }
        }
    }
}

@Composable
private fun Bubble(
    state: ZeroChatUiState,
    bubble: ChatBubble,
    first: Boolean,
    selecting: Boolean,
    actions: ZeroChatActions,
    onSelect: (ChatBubble) -> Unit,
    onQuote: (String) -> Unit,
    modifier: Modifier,
) {
    val context = LocalContext.current
    val mine = bubble.mine
    val (fill, quoteFill) = if (mine) outgoingColors(state.theme) else zero.incoming to zero.incomingQuote
    val time = remember(bubble.time) { clockTime(context, bubble.time) }
    val metaColor = if (mine) zero.outMeta else zero.secondary
    val pinned = state.pinnedKey == bubble.key
    val starred = bubble.key in state.starred
    // Tapping the ticks sends the message again: for the missing reply, or for a different one.
    val retry: (() -> Unit)? = when {
        selecting || bubble.messageId == null -> null
        bubble.delivery == Delivery.READ -> ({ actions.resend(bubble) })
        state.unanswered && bubble.delivery == Delivery.SENT -> actions::retry
        else -> null
    }
    val meta = @Composable { BubbleMeta(time, bubble.delivery, pinned, starred, metaColor, onRetry = retry) }

    // The 10dp outer margin plus the tail gutter puts the body 17dp from the edge.
    Column(
        modifier
            .padding(start = if (mine) 60.dp else 10.dp, end = if (mine) 10.dp else 60.dp)
            // A caption wraps under its photo instead of stretching the bubble past it.
            .widthIn(max = if (bubble.image != null) PHOTO_WIDTH + TAIL_WIDTH else 322.dp)
            .clip(BubbleShape(mine, first))
            .background(fill)
            .padding(start = if (mine) 0.dp else TAIL_WIDTH, end = if (mine) TAIL_WIDTH else 0.dp),
    ) {
        val image = bubble.image
        if (image != null) ImageContent(bubble, image, first, time, pinned, starred, selecting, onSelect, state.photoSource == PhotoSource.PERCHANCE, retry) { actions.loadPhoto(bubble) }
        bubble.file?.let { FileContent(it, selecting, { onSelect(bubble) }, { actions.open(it) }) }
        bubble.approval?.let { ApprovalContent(it, actions) }

        val body = bubble.text
        when {
            image != null && body.isEmpty() -> Unit
            body.isEmpty() -> Box(Modifier.align(Alignment.End).padding(end = 12.dp, bottom = 5.dp)) { meta() }
            !mine && needsMarkdown(body) -> {
                bubble.quote?.let { QuoteOf(it, quoteFill, selecting, onQuote, Modifier.padding(3.dp)) }
                Column(Modifier.padding(start = 11.5.dp, end = 12.dp, top = 7.dp, bottom = 5.dp)) {
                    MarkdownBlock(body, style = zeroStyle(16.sp, zero.text).copy(lineHeight = 21.5.sp))
                    Box(Modifier.align(Alignment.End)) { meta() }
                }
            }

            else -> {
                val link = if (zero.accent.green > 0.7f) Color(0xFF53BDEB) else Color(0xFF027EB5)
                var full by rememberSaveable(bubble.key) { mutableStateOf(false) }
                val narration = metaColor.takeIf { state.roleplay }
                val shown = if (full || state.roleplay) body else collapsed(body)
                val text = remember(shown, link, narration) {
                    if (shown.length == body.length) formatMessage(body, link, narration) else buildAnnotatedString {
                        append(formatMessage(shown, link))
                        append("… ")
                        withLink(LinkAnnotation.Clickable("more", TextLinkStyles(SpanStyle(color = link))) { full = true }) { append("Read more") }
                    }
                }
                val quote = bubble.quote
                BubbleText(
                    text = text,
                    color = zero.text,
                    quote = if (quote != null) {
                        { QuoteOf(quote, quoteFill, selecting, onQuote) }
                    } else null,
                    meta = meta,
                )
            }
        }
    }
}

@Composable
private fun QuoteOf(
    quote: BubbleQuote, fill: Color, selecting: Boolean, onQuote: (String) -> Unit, modifier: Modifier = Modifier,
) {
    val target = quote.targetKey
    QuoteBlock(
        quote.author, quote.text, quote.mine, fill,
        modifier.then(if (target != null && !selecting) Modifier.clickable { onQuote(target) } else Modifier),
    )
}

@Composable
private fun ImageContent(
    bubble: ChatBubble, image: String, first: Boolean, time: String, pinned: Boolean, starred: Boolean,
    selecting: Boolean, onSelect: (ChatBubble) -> Unit, perchance: Boolean, onRetry: (() -> Unit)?, onLoad: () -> Unit,
) {
    val making by PhotoFiles.states.collectAsState()
    val file = remember(image) { File(image.removePrefix("file://")) }
    val missing = bubble.photo != null && remember(making, file) { !file.exists() }
    var ratio by remember(image) { mutableStateOf(if (bubble.photo != null) 832f / 1216f else 1f) }
    var viewing by remember { mutableStateOf(false) }
    Box {
        if (missing) {
            val state = making[file.name]
            Box(
                Modifier.width(PHOTO_WIDTH).aspectRatio(ratio).combinedClickable(
                    onLongClick = { onSelect(bubble) },
                    onClick = { if (selecting) onSelect(bubble) else if (state?.loading != true) onLoad() },
                ),
                contentAlignment = Alignment.Center,
            ) {
                Column(
                    Modifier.padding(horizontal = 20.dp), horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    if (state?.loading == true) {
                        CircularProgressIndicator(Modifier.size(38.dp), color = zero.secondary, strokeWidth = 2.5.dp)
                    } else {
                        ZText(if (perchance) "Tap to make this photo on Perchance" else if (state != null) "Photo didn't send. Tap to try again" else "Tap to load photo", 14.sp, color = zero.text, maxLines = 2, align = TextAlign.Center)
                    }
                    state?.note?.takeUnless { perchance }?.let { ZText(it, 13.sp, color = zero.secondary, maxLines = 5, align = TextAlign.Center) }
                }
            }
        } else AsyncImage(
            model = image, contentDescription = bubble.text.ifBlank { "Photo" },
            contentScale = androidx.compose.ui.layout.ContentScale.Crop,
            onSuccess = { loaded ->
                val size = loaded.painter.intrinsicSize
                if (size.isSpecifiedAndPositive()) ratio = (size.width / size.height).coerceIn(0.62f, 1.8f)
            },
            modifier = Modifier.width(PHOTO_WIDTH).aspectRatio(ratio).combinedClickable(
                onLongClick = { if (bubble.messageId != null) onSelect(bubble) },
                onClick = { if (selecting) onSelect(bubble) else viewing = true },
            ),
        )
        if (viewing && !missing) ImagePreviewDialog(images = listOf(image), onDismissRequest = { viewing = false })
        if (bubble.text.isEmpty()) {
            Box(
                Modifier
                    .align(Alignment.BottomCenter)
                    .width(PHOTO_WIDTH)
                    .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.55f))))
                    .padding(end = 12.dp, top = 18.dp, bottom = 6.dp),
                contentAlignment = Alignment.CenterEnd,
            ) { BubbleMeta(time, bubble.delivery, pinned, starred, Color.White, onRetry = onRetry) }
        }
    }
}

private fun Size.isSpecifiedAndPositive() = this != Size.Unspecified && width > 0f && height > 0f

@Composable
private fun FileContent(file: BubbleFile, selecting: Boolean, onSelect: () -> Unit, onOpen: () -> Unit) {
    Row(
        Modifier
            .padding(3.dp)
            .clip(RoundedCornerShape(15.dp))
            .background(Color.Black.copy(alpha = 0.14f))
            .clickable(onClick = if (selecting) onSelect else onOpen)
            .padding(horizontal = 12.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(Icons.Outlined.Description, null, tint = zero.text, modifier = Modifier.size(28.dp))
        Column(Modifier.widthIn(min = 120.dp)) {
            ZText(file.name, 15.sp, maxLines = 2)
            ZText(file.name.substringAfterLast('.', file.mime.substringBefore('/')).uppercase(), 12.sp, color = zero.secondary)
        }
    }
}

@Composable
private fun ApprovalContent(approval: BubbleApproval, actions: ZeroChatActions) {
    Column(Modifier.padding(start = 11.5.dp, end = 12.dp, top = 8.dp, bottom = 2.dp).widthIn(min = 180.dp)) {
        if (approval.question) {
            ZText(remember(approval) { questionText(approval.details) }, 16.sp, maxLines = 12)
            ZText("Type your answer below", 13.sp, color = zero.secondary, modifier = Modifier.padding(top = 4.dp))
        } else {
            ZText("Can I use ${approval.toolName.replace('_', ' ')}?", 16.sp, maxLines = 3)
            Box(Modifier.padding(top = 4.dp).heightIn(max = 160.dp)) {
                ZText(approval.details.take(600), 13.sp, color = zero.secondary, maxLines = 8)
            }
            Row(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                TextAction("Allow", zero.accent) { actions.answer(approval, true) }
                TextAction("Don't allow", zero.danger) { actions.answer(approval, false) }
            }
        }
    }
}

@Composable
internal fun TextAction(text: String, color: Color = zero.accent, onClick: () -> Unit) {
    Box(Modifier.clip(RoundedCornerShape(12.dp)).clickable(onClick = onClick).padding(horizontal = 8.dp, vertical = 12.dp)) {
        ZText(text, 15.sp, color = color, weight = androidx.compose.ui.text.font.FontWeight.Medium)
    }
}
