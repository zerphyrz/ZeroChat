package me.rerere.rikkahub.ui.pages.zero

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.graphics.vector.group
import androidx.compose.ui.unit.dp

/** The few glyphs Material does not have. */
internal object ZeroIcons {
    // Glyphs measured in screen pixels at 2.75 px per dp; [px] keeps those numbers readable.
    private const val BUBBLE = "M1,11H50a7,7 0 0 1 7,7V48a7,7 0 0 1 -7,7H11.5a7,7 0 0 1 -7,-7V24L-0.9,14.4C-2,12.6 -1,11 1,11Z"
    private const val LINES = "M18.7,25.3H42.2 M18.7,38.6H34"

    private fun icon(name: String, block: ImageVector.Builder.() -> Unit) =
        ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).apply(block).build()

    private fun ImageVector.Builder.fill(path: String, evenOdd: Boolean = false) = addPath(
        addPathNodes(path),
        pathFillType = if (evenOdd) PathFillType.EvenOdd else PathFillType.NonZero,
        fill = SolidColor(Color.Black),
    )

    private fun ImageVector.Builder.flat(path: String, width: Float) = addPath(
        addPathNodes(path), stroke = SolidColor(Color.Black), strokeLineWidth = width, strokeLineJoin = StrokeJoin.Round,
    )

    private fun ImageVector.Builder.line(path: String, width: Float = 1.8f) = addPath(
        addPathNodes(path),
        stroke = SolidColor(Color.Black),
        strokeLineWidth = width,
        strokeLineCap = StrokeCap.Round,
        strokeLineJoin = StrokeJoin.Round,
    )

    private fun px(name: String, width: Float, height: Float, x: Float, y: Float, block: ImageVector.Builder.() -> Unit) =
        ImageVector.Builder(name, (width / 2.75f).dp, (height / 2.75f).dp, width, height)
            .apply { group(translationX = x, translationY = y) { block() } }.build()

    private fun solidBubble(name: String, holes: String) = px(name, 66f, 66f, 5.25f, 0f) { fill("$BUBBLE $holes", evenOdd = true) }

    val ChatsFilled by lazy {
        solidBubble("ChatsFilled", "M18.7,22.6H42.2a2.7,2.7 0 0 1 0,5.4H18.7a2.7,2.7 0 0 1 0,-5.4Z M18.7,35.9H34a2.7,2.7 0 0 1 0,5.4H18.7a2.7,2.7 0 0 1 0,-5.4Z")
    }
    val NewChat by lazy {
        solidBubble(
            "NewChat",
            "M27.5,25a2.8,2.8 0 0 1 5.6,0V30.2H38.3a2.8,2.8 0 0 1 0,5.6H33.1V41a2.8,2.8 0 0 1 -5.6,0V35.8H22.3a2.8,2.8 0 0 1 0,-5.6H27.5Z",
        )
    }
    val ChatsOutline by lazy {
        px("ChatsOutline", 66f, 66f, 5.25f, 0f) {
            line("M3,13.5H48a6,6 0 0 1 6,6V46.5a6,6 0 0 1 -6,6H13a6,6 0 0 1 -6,-6V22.5L2,14.5Z", 5f)
            line(LINES, 5f)
        }
    }
    val Tick by lazy { px("Tick", 31f, 29f, 0f, 0f) { line("M2.3,16.8L10.6,26L28.2,2.5", 4.3f) } }
    val DoubleTick by lazy { px("DoubleTick", 45f, 29f, 0f, 0f) { line("M2.3,16.8L10.6,26L28.2,2.5 M22,23.6L24.4,26L42.4,2.5", 4.3f) } }
    val Pin by lazy {
        px("Pin", 48f, 48f, 0.7f, -11.8f) {
            fill("M12,13H34.6V17.5H32.4V31.5C32.4,34.5 37,36 37,38.6V42.6H9.6V38.6C9.6,36 14.2,34.5 14.2,31.5V17.5H12Z")
            line("M23.3,42.6V56", 5f)
        }
    }
    val Muted by lazy {
        px("Muted", 48f, 48f, -11.7f, -9.5f) {
            fill("M24,25V44.8H19.2V49.7H50Z")
            fill("M29.3,18.6C30.8,17.4 32.4,16.5 34.2,16.1V14.2a3.4,3.4 0 0 1 6.8,0V16.1C47,17.6 51,22.8 51,29V40.3Z")
            fill("M33,51.2H42a4.5,4.9 0 0 1 -9,0Z")
            line("M16.4,15.6L55.3,54.3", 4.9f)
        }
    }
    val Communities by lazy {
        px("Communities", 76f, 76f, 3f, 6f) {
            line("M35,12.8a8.3,8.3 0 1 1 0,16.6a8.3,8.3 0 1 1 0,-16.6Z", 5.3f)
            line("M11.5,20.9a5.6,5.6 0 1 1 0,11.2a5.6,5.6 0 1 1 0,-11.2Z M58.5,20.9a5.6,5.6 0 1 1 0,11.2a5.6,5.6 0 1 1 0,-11.2Z", 5.3f)
            line("M18.6,51.3V46C18.6,40 26.5,37.6 35,37.6S51.4,40 51.4,46V51.3Z", 5.3f)
            flat("M11,40.2C4.5,40.5 -0.4,42.5 -0.4,46.5V51.3H11 M59,40.2C65.5,40.5 70.4,42.5 70.4,46.5V51.3H59", 5.3f)
        }
    }
    val Updates by lazy {
        icon("Updates") {
            line("M12,7.6a4.4,4.4 0 1 1 0,8.8a4.4,4.4 0 1 1 0,-8.8Z", 2f)
            line("M9.2,3.4a9,9 0 0 1 7.4,0.9", 2f)
            line("M19.6,7.1a9,9 0 0 1 -1.2,11.3", 2f)
            line("M15.2,20.4a9,9 0 0 1 -7,-0.4L3.6,21l1,-4.4a9,9 0 0 1 0.9,-10.4", 2f)
        }
    }
    val Sticker by lazy {
        icon("Sticker") {
            line("M21,12.4V8a5,5 0 0 0 -5,-5H8a5,5 0 0 0 -5,5v8a5,5 0 0 0 5,5h4.6L21,12.4Z")
            line("M21,12.4h-3.4a5,5 0 0 0 -5,5V21")
            fill("M8.6,7.8a1.3,1.3 0 1 1 0,2.6a1.3,1.3 0 1 1 0,-2.6Z M15.2,7.8a1.3,1.3 0 1 1 0,2.6a1.3,1.3 0 1 1 0,-2.6Z")
            line("M7.6,13.6a5,5 0 0 0 3.6,2.4", 1.6f)
        }
    }
    val LockedChat by lazy {
        icon("LockedChat") {
            line("M5.6,7.8H18.4a1.8,1.8 0 0 1 1.8,1.8v7.4a1.8,1.8 0 0 1 -1.8,1.8H10L7,21.6V18.8H5.6a1.8,1.8 0 0 1 -1.8,-1.8V9.6a1.8,1.8 0 0 1 1.8,-1.8Z")
            line("M8,7.6V6a4,4 0 0 1 8,0v1.6")
            line("M7.8,11.6h8.4 M7.8,15h5.4", 1.6f)
        }
    }
    val Attach by lazy {
        icon("Attach") { line("M17,7v9.4a5,5 0 0 1 -10,0V6.4a3.4,3.4 0 0 1 6.8,0v9.4a1.8,1.8 0 0 1 -3.6,0V7.4", 1.7f) }
    }
}
