package me.rerere.rikkahub.ui.pages.zero

import android.content.Context
import android.text.format.DateFormat
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import me.rerere.rikkahub.R
import me.rerere.rikkahub.data.model.Avatar
import me.rerere.rikkahub.ui.components.ui.UIAvatar
import me.rerere.rikkahub.ui.hooks.HapticPattern
import me.rerere.rikkahub.ui.hooks.PremiumHaptics
import me.rerere.rikkahub.ui.hooks.rememberPremiumHaptics
import java.text.SimpleDateFormat
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Date
import java.util.Locale

/** Messenger text always uses the phone's own font, like the reference app. */
@Composable
internal fun ZText(
    text: String,
    size: TextUnit,
    color: Color = zero.text,
    modifier: Modifier = Modifier,
    weight: FontWeight = FontWeight.Normal,
    maxLines: Int = 1,
    align: androidx.compose.ui.text.style.TextAlign? = null,
) = Text(
    text = text,
    textAlign = align,
    modifier = modifier,
    maxLines = maxLines,
    overflow = TextOverflow.Ellipsis,
    style = zeroStyle(size, color, weight),
)

internal fun zeroStyle(size: TextUnit, color: Color, weight: FontWeight = FontWeight.Normal) =
    TextStyle(fontFamily = FontFamily.Default, fontSize = size, color = color, fontWeight = weight, letterSpacing = 0.sp)

/** Lets previews and render tests supply haptics without the app's settings. */
internal val LocalZeroHaptics = staticCompositionLocalOf<PremiumHaptics?> { null }

@Composable
internal fun zeroHaptics(): PremiumHaptics = LocalZeroHaptics.current ?: rememberPremiumHaptics()

/** 48dp touch target with a plain glyph. */
@Composable
internal fun BarIcon(
    icon: ImageVector,
    description: String,
    modifier: Modifier = Modifier,
    tint: Color = zero.text,
    size: Dp = 24.dp,
    onClick: () -> Unit,
) {
    val haptics = zeroHaptics()
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(48.dp)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = ripple(bounded = false, radius = 22.dp),
                role = Role.Button,
                onClick = { haptics.perform(HapticPattern.Tick); onClick() },
            ),
    ) { Icon(icon, description, tint = tint, modifier = Modifier.size(size)) }
}

/** Plain title bar for secondary screens. */
@Composable
internal fun ZeroTopBar(title: String, onBack: () -> Unit, actions: @Composable RowScope.() -> Unit = {}) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .background(zero.background)
            .statusBarsPadding()
            .height(56.dp),
    ) {
        BarIcon(Icons.AutoMirrored.Rounded.ArrowBack, "Back", onClick = onBack)
        Spacer(Modifier.width(8.dp))
        ZText(title, 20.sp, modifier = Modifier.weight(1f))
        actions()
    }
}

/** Overflow menu card: 16dp corners, 12dp vertical inset, 48dp rows. */
@Composable
internal fun ZeroMenu(
    expanded: Boolean,
    onDismiss: () -> Unit,
    minWidth: Dp,
    content: @Composable ColumnScope.() -> Unit,
) = DropdownMenu(
    expanded = expanded,
    onDismissRequest = onDismiss,
    shape = RoundedCornerShape(16.dp),
    containerColor = zero.menu,
    tonalElevation = 0.dp,
    shadowElevation = 6.dp,
    offset = DpOffset(0.dp, 0.dp),
    modifier = Modifier.widthIn(min = minWidth),
) {
    Spacer(Modifier.height(4.dp))
    content()
    Spacer(Modifier.height(4.dp))
}

@Composable
internal fun ZeroMenuItem(
    text: String,
    inset: Dp = 16.dp,
    enabled: Boolean = true,
    trailing: (@Composable () -> Unit)? = null,
    onClick: () -> Unit,
) {
    val haptics = zeroHaptics()
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .height(48.dp)
            .clickable(enabled = enabled) { haptics.perform(HapticPattern.Tick); onClick() }
            .padding(horizontal = inset),
    ) {
        ZText(text, 16.sp, color = if (enabled) zero.text else zero.disabled, modifier = Modifier.weight(1f, fill = trailing != null))
        trailing?.invoke()
    }
}

@Composable
internal fun ZeroMenuDivider() =
    HorizontalDivider(Modifier.padding(vertical = 4.dp), thickness = 1.dp, color = zero.field)

private val AVATAR_COLORS = listOf(
    Color(0xFF092743) to Color(0xFF52A6FE),
    Color(0xFF362C20) to Color(0xFFFFD179),
    Color(0xFF103629) to Color(0xFF21C063),
    Color(0xFF2C2550) to Color(0xFFA791FE),
    Color(0xFF3B1D22) to Color(0xFFFF8596),
)

@Composable
internal fun ZeroAvatar(name: String, avatar: Avatar, seed: String, size: Dp, modifier: Modifier = Modifier) {
    when (avatar) {
        is Avatar.Dummy -> {
            val (back, front) = AVATAR_COLORS[Math.floorMod(seed.hashCode(), AVATAR_COLORS.size)]
            Box(modifier.size(size).clip(CircleShape).background(back), contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.Person, null, tint = front, modifier = Modifier.size(size * 0.46f))
            }
        }

        is Avatar.Image -> AsyncImage(
            model = avatar.url,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = modifier.size(size).clip(CircleShape).background(zero.incoming),
        )

        else -> UIAvatar(name = name, value = avatar, modifier = modifier.size(size))
    }
}

/** Tiled doodle wallpaper; the tile is drawn at a fixed physical scale of 2.75 px per dp. */
@Composable
internal fun Modifier.doodleWallpaper(): Modifier {
    val tile = ImageBitmap.imageResource(R.drawable.zero_wallpaper)
    val brush = remember(tile) { ShaderBrush(ImageShader(tile, TileMode.Repeated, TileMode.Repeated)) }
    val palette = zero
    val tint = remember(palette) { ColorFilter.tint(palette.doodle) }
    return background(palette.chatBackground).drawBehind {
        val scale = density / 2.75f
        withTransform({ clipRect(); scale(scale, scale, androidx.compose.ui.geometry.Offset.Zero) }) {
            drawRect(brush, size = size / scale, colorFilter = tint)
        }
    }
}

/** One icon + title + subtitle row, 76dp tall. */
@Composable
internal fun ZeroRow(
    title: String,
    subtitle: String?,
    icon: @Composable BoxScope.() -> Unit,
    height: Dp = 76.dp,
    onLongClick: (() -> Unit)? = null,
    onClick: () -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .height(height)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick),
    ) {
        Box(Modifier.width(72.dp), contentAlignment = Alignment.Center, content = icon)
        Column(Modifier.weight(1f).padding(end = 16.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            ZText(title, 16.sp)
            if (subtitle != null) ZText(subtitle, 14.sp, color = zero.secondary)
        }
    }
}

/** Glyph centred the way list icons sit in the 72dp gutter. */
@Composable
internal fun RowGlyph(icon: ImageVector) =
    Icon(icon, null, tint = zero.secondary, modifier = Modifier.size(24.dp))

/** "5:20 PM" or "17:20", following the phone's setting. */
internal fun clockTime(context: Context, millis: Long): String =
    SimpleDateFormat(if (DateFormat.is24HourFormat(context)) "HH:mm" else "h:mm a", Locale.getDefault()).format(Date(millis))

internal fun listTime(context: Context, millis: Long): String {
    val day = Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).toLocalDate()
    val today = LocalDate.now()
    return when (day) {
        today -> clockTime(context, millis)
        today.minusDays(1) -> "Yesterday"
        else -> day.format(DateTimeFormatter.ofPattern("M/d/yy"))
    }
}

internal fun dayLabel(day: LocalDate): String {
    val today = LocalDate.now()
    return when {
        day == today -> "Today"
        day == today.minusDays(1) -> "Yesterday"
        day.isAfter(today.minusDays(7)) -> day.format(DateTimeFormatter.ofPattern("EEEE"))
        else -> day.format(DateTimeFormatter.ofPattern("MMMM d, yyyy"))
    }
}

internal fun kotlinx.datetime.LocalDateTime.epochMillis(): Long =
    toInstant(TimeZone.currentSystemDefault()).toEpochMilliseconds()
