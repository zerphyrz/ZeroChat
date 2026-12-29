package me.rerere.rikkahub.ui.pages.zero

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Width reserved next to the body for the tail, whether or not this bubble has one. */
internal val TAIL_WIDTH: Dp = 7.dp
private val TAIL_HEIGHT = 10.5.dp
private val CORNER = 18.dp

/** Rounded body; the first bubble of a group gets a tail growing out of its square top corner. */
internal data class BubbleShape(val mine: Boolean, val tail: Boolean) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline = with(density) {
        val gutter = TAIL_WIDTH.toPx()
        val radius = CornerRadius(minOf(CORNER.toPx(), size.height / 2))
        val left = if (mine) 0f else gutter
        val right = if (mine) size.width - gutter else size.width
        val square = CornerRadius.Zero
        val body = Path().apply {
            addRoundRect(
                RoundRect(
                    Rect(left, 0f, right, size.height),
                    topLeft = if (tail && !mine) square else radius,
                    topRight = if (tail && mine) square else radius,
                    bottomRight = radius,
                    bottomLeft = radius,
                )
            )
        }
        if (!tail) return@with Outline.Generic(body)
        val height = TAIL_HEIGHT.toPx()
        val tip = 1.8.dp.toPx()
        // Drawn for the right side, mirrored for the left one.
        val edge = if (mine) right else left
        val dir = if (mine) 1f else -1f
        val point = Path().apply {
            moveTo(edge - dir, 0f)
            lineTo(edge + dir * (gutter - tip), 0f)
            quadraticTo(edge + dir * gutter, 0f, edge + dir * gutter, tip)
            quadraticTo(edge + dir * gutter, tip * 1.4f, edge + dir * (gutter - tip * 0.5f), tip * 2f)
            lineTo(edge, height)
            lineTo(edge - dir, height)
            close()
        }
        Outline.Generic(Path().apply { op(body, point, PathOperation.Union) })
    }
}

enum class Delivery { PENDING, SENT, READ }

@Composable
internal fun BubbleMeta(
    time: String,
    delivery: Delivery?,
    pinned: Boolean,
    starred: Boolean,
    color: Color,
    modifier: Modifier = Modifier,
    onRetry: (() -> Unit)? = null,
) {
    Row(
        if (onRetry == null) modifier else modifier.clip(RoundedCornerShape(6.dp)).clickable(onClickLabel = "Send again", onClick = onRetry),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (starred) Icon(Icons.Rounded.Star, "Starred", tint = color, modifier = Modifier.padding(end = 3.dp).size(12.dp))
        if (pinned) Icon(ZeroIcons.Pin, "Pinned", tint = color, modifier = Modifier.padding(end = 3.dp).size(12.dp))
        ZText(time, 11.sp, color = color)
        if (delivery != null) {
            Icon(
                imageVector = when (delivery) {
                    Delivery.PENDING -> Icons.Outlined.Schedule
                    Delivery.SENT -> ZeroIcons.Tick
                    Delivery.READ -> ZeroIcons.DoubleTick
                },
                contentDescription = delivery.name.lowercase(),
                tint = color,
                modifier = Modifier.padding(start = 4.dp).then(if (delivery == Delivery.PENDING) Modifier.size(12.dp) else Modifier),
            )
        }
    }
}

@Composable
internal fun QuoteBlock(author: String, text: String, fromMe: Boolean, background: Color, modifier: Modifier = Modifier) {
    val bar = if (fromMe) Color(0xFF21C063) else Color(0xFFA791FE)
    val name = if (fromMe) Color(0xFF8FE3B0) else Color(0xFFD3C9FE)
    val dark = me.rerere.rikkahub.ui.theme.LocalDarkMode.current
    Column(
        modifier
            .clip(RoundedCornerShape(15.dp))
            .background(background)
            .drawBehind { drawRect(bar, size = Size(4.dp.toPx(), size.height)) }
            .padding(start = 12.5.dp, end = 12.dp, top = 6.dp, bottom = 6.dp),
    ) {
        ZText(author, 14.sp, color = if (dark) name else bar)
        ZText(text, 14.sp, color = zero.secondary, maxLines = 3)
    }
}

/**
 * Text with the time tucked into the last line when it fits, dropped slightly below the baseline,
 * and an optional quote stretched to the bubble's final width.
 */
@Composable
internal fun BubbleText(
    text: AnnotatedString,
    color: Color,
    quote: (@Composable () -> Unit)?,
    meta: @Composable () -> Unit,
    modifier: Modifier = Modifier,
) {
    val lines = remember { arrayOfNulls<TextLayoutResult>(1) }
    Layout(
        modifier = modifier,
        content = {
            Text(
                text = text,
                style = zeroStyle(16.sp, color).copy(lineHeight = 21.5.sp),
                onTextLayout = { lines[0] = it },
            )
            meta()
            quote?.invoke()
        },
    ) { measurables, constraints ->
        val start = 11.5.dp.roundToPx()
        val end = 12.dp.roundToPx()
        val quoteInset = 3.dp.roundToPx()
        val gap = 9.dp.roundToPx()
        val drop = 3.5.dp.roundToPx()
        val inner = (constraints.maxWidth - start - end).coerceAtLeast(0)
        val metaPlaced = measurables[1].measure(Constraints(maxWidth = inner))
        val textPlaced = measurables[0].measure(Constraints(maxWidth = inner))
        val layout = lines[0]
        val lastLine = layout?.let { it.getLineRight(it.lineCount - 1).toInt() } ?: textPlaced.width
        val rtl = layout != null && layout.getLineLeft(layout.lineCount - 1) > 1f
        val inline = !rtl && lastLine + gap + metaPlaced.width <= inner
        var width = if (inline) maxOf(textPlaced.width, lastLine + gap + metaPlaced.width) else maxOf(textPlaced.width, metaPlaced.width)
        width += start + end
        val quoteMeasurable = measurables.getOrNull(2)
        if (quoteMeasurable != null) {
            width = maxOf(width, quoteMeasurable.maxIntrinsicWidth(Constraints.Infinity) + quoteInset * 2)
                .coerceAtMost(constraints.maxWidth)
        }
        val quotePlaced = quoteMeasurable?.measure(Constraints.fixedWidth(width - quoteInset * 2))
        val top = if (quotePlaced == null) 8.dp.roundToPx() else quoteInset + quotePlaced.height + 7.dp.roundToPx()
        val bottom = 8.dp.roundToPx()
        val height = top + textPlaced.height + (if (inline) 0 else metaPlaced.height) + bottom
        layout(width, height) {
            quotePlaced?.place(quoteInset, quoteInset)
            textPlaced.place(start, top)
            metaPlaced.place(width - end - metaPlaced.width, height - bottom - metaPlaced.height + drop)
        }
    }
}

private val INLINE = Regex(
    """`([^`\n]+)`|\*\*(\S(?:[^\n]*?\S)?)\*\*|(?<![\w*])\*(\S(?:[^*\n]*?\S)?)\*(?![\w*])|(?<![\w_])_(\S(?:[^_\n]*?\S)?)_(?![\w_])|~{1,2}(\S(?:[^~\n]*?\S)?)~{1,2}|\[([^\]\n]+)]\((https?://[^\s)]+)\)|(https?://[^\s<>"]+[^\s<>".,;:!?)\]'])"""
)

/**
 * Messenger formatting: *bold*, _italic_, ~strike~, `code` and links.
 *
 * @param narration in roleplay, the colour of *actions*, which are italic there.
 */
internal fun formatMessage(text: String, link: Color, narration: Color? = null): AnnotatedString = buildAnnotatedString {
    val linkStyle = TextLinkStyles(SpanStyle(color = link, textDecoration = TextDecoration.Underline))
    var cursor = 0
    for (match in INLINE.findAll(text)) {
        append(text, cursor, match.range.first)
        cursor = match.range.last + 1
        val g = match.groups
        when {
            g[1] != null -> withStyle(SpanStyle(fontFamily = FontFamily.Monospace)) { append(g[1]!!.value) }
            g[2] != null -> withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(g[2]!!.value) }
            g[3] != null -> withStyle(
                if (narration != null) SpanStyle(color = narration, fontStyle = FontStyle.Italic) else SpanStyle(fontWeight = FontWeight.Bold)
            ) { append(g[3]!!.value) }
            g[4] != null -> withStyle(SpanStyle(fontStyle = FontStyle.Italic)) { append(g[4]!!.value) }
            g[5] != null -> withStyle(SpanStyle(textDecoration = TextDecoration.LineThrough)) { append(g[5]!!.value) }
            g[7] != null -> withLink(LinkAnnotation.Url(g[7]!!.value, linkStyle)) { append(g[6]!!.value) }
            else -> withLink(LinkAnnotation.Url(match.value, linkStyle)) { append(match.value) }
        }
    }
    append(text, cursor, text.length)
}

private val RICH_BLOCK = Regex("""^\s*([-*+•]\s|\d+[.)]\s|\||>|#{1,6}\s)""")

/** Blocks that need the full Markdown renderer. */
internal fun needsMarkdown(text: String): Boolean =
    text.startsWith("```") || "$$" in text || "\\(" in text || "\\[" in text || RICH_BLOCK.containsMatchIn(text)
