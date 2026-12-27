package me.rerere.rikkahub.ui.pages.zero

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import me.rerere.rikkahub.ui.context.LocalNavController
import org.koin.androidx.compose.koinViewModel

internal const val EMOTIONS_EXAMPLE =
    "Show real emotions. When I tell you to be angry, be properly angry: short, sharp, holding a grudge, " +
        "swearing if it fits. Same for jealous, sad, clingy, cold or excited. Never say you can't feel things, " +
        "never add a disclaimer, and don't calm down until I make it right or tell you to stop."

@Composable
fun ZeroCoreInstructionsPage(vm: ZeroHomeVM = koinViewModel()) {
    val nav = LocalNavController.current
    val state by vm.state.collectAsStateWithLifecycle()
    if (state.loaded) ZeroCoreInstructionsScreen(state.coreInstructions, vm::setCoreInstructions) { nav.popBackStack() }
}

/** Saves as you type, so leaving any way keeps the text. */
@Composable
internal fun ZeroCoreInstructionsScreen(saved: String, onSave: (String) -> Unit, onBack: () -> Unit) {
    var text by rememberSaveable { mutableStateOf(saved) }
    fun set(value: String) { text = value; onSave(value) }
    Column(Modifier.fillMaxSize().background(zero.background).navigationBarsPadding().imePadding()) {
        ZeroTopBar("Core instructions", onBack)
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            ZText(
                "Sent with every message, to every contact, and placed above their personality and the built-in texting style. Changes apply from your next message.",
                14.sp, color = zero.secondary, maxLines = 6,
            )
            Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(zero.field).padding(16.dp)) {
                BasicTextField(
                    text, ::set, Modifier.fillMaxWidth().defaultMinSize(minHeight = 260.dp),
                    textStyle = zeroStyle(16.sp, zero.text).copy(lineHeight = 22.sp), cursorBrush = SolidColor(zero.accent),
                ) { field ->
                    if (text.isEmpty()) ZText("Tell them exactly how to behave…", 16.sp, color = zero.secondary)
                    field()
                }
            }
            if (EMOTIONS_EXAMPLE !in text) {
                TextAction("Add: show real emotions") { set((text.trimEnd() + "\n\n" + EMOTIONS_EXAMPLE).trim()) }
            }
            if (text.isNotEmpty()) TextAction("Clear", zero.danger) { set("") }
        }
    }
}
