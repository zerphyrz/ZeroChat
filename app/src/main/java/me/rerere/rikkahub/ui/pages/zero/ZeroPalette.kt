package me.rerere.rikkahub.ui.pages.zero

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.graphics.Color
import me.rerere.rikkahub.ui.theme.LocalDarkMode

@Immutable
data class ZeroPalette(
    val background: Color,
    val chatBackground: Color,
    val doodle: Color,
    val menu: Color,
    val divider: Color,
    val field: Color,
    val incoming: Color,
    val incomingQuote: Color,
    val text: Color,
    val secondary: Color,
    val disabled: Color,
    val accent: Color,
    val onAccent: Color,
    val selected: Color,
    val onSelected: Color,
    val jump: Color,
    val outMeta: Color,
    val danger: Color,
)

data class BubbleTheme(val name: String, val dark: Color, val darkQuote: Color, val light: Color, val lightQuote: Color)

internal val BUBBLE_THEMES = listOf(
    BubbleTheme("Green", Color(0xFF134D37), Color(0xFF134333), Color(0xFFD9FDD3), Color(0xFFCDF1C7)),
    BubbleTheme("Blue", Color(0xFF123F66), Color(0xFF123757), Color(0xFFD3E9FD), Color(0xFFC6DDF3)),
    BubbleTheme("Purple", Color(0xFF43306F), Color(0xFF3A2A60), Color(0xFFE6DEFC), Color(0xFFD9CFF4)),
    BubbleTheme("Rose", Color(0xFF692B42), Color(0xFF5A2539), Color(0xFFFDDDE7), Color(0xFFF3CFDB)),
    BubbleTheme("Graphite", Color(0xFF3A4248), Color(0xFF30373C), Color(0xFFE4E7E9), Color(0xFFD6DADD)),
)

/** Colours sampled from the reference screens. */
private val DarkPalette = ZeroPalette(
    background = Color(0xFF0B1014),
    chatBackground = Color(0xFF0B1014),
    doodle = Color(0xFF23282C),
    menu = Color(0xFF13181C),
    divider = Color(0xFF191E22),
    field = Color(0xFF23282C),
    incoming = Color(0xFF1F272A),
    incomingQuote = Color(0xFF1C2329),
    text = Color(0xFFF7F8FA),
    secondary = Color(0xFF8D9598),
    disabled = Color(0xFF3B4348),
    accent = Color(0xFF21C063),
    onAccent = Color(0xFF0B1014),
    selected = Color(0xFF103629),
    onSelected = Color(0xFFD9FDD3),
    jump = Color(0xFF28343A),
    outMeta = Color(0xFF9DBBAE),
    danger = Color(0xFFF15C6D),
)

private val LightPalette = ZeroPalette(
    background = Color.White,
    chatBackground = Color(0xFFF5F1EB),
    doodle = Color(0xFFE6DFD5),
    menu = Color.White,
    divider = Color(0xFFE9E7E5),
    field = Color(0xFFF6F5F4),
    incoming = Color.White,
    incomingQuote = Color(0xFFF6F5F4),
    text = Color(0xFF0A0A0A),
    secondary = Color(0xFF636261),
    disabled = Color(0xFFBDBBB9),
    accent = Color(0xFF1DAA61),
    onAccent = Color.White,
    selected = Color(0xFFD8FDD2),
    onSelected = Color(0xFF15603E),
    jump = Color.White,
    outMeta = Color(0xFF5B7A62),
    danger = Color(0xFFB80531),
)

internal val zero: ZeroPalette
    @Composable @ReadOnlyComposable get() = if (LocalDarkMode.current) DarkPalette else LightPalette

@Composable
@ReadOnlyComposable
internal fun outgoingColors(theme: Int): Pair<Color, Color> {
    val chosen = BUBBLE_THEMES.getOrElse(theme) { BUBBLE_THEMES.first() }
    return if (LocalDarkMode.current) chosen.dark to chosen.darkQuote else chosen.light to chosen.lightQuote
}
