package me.rerere.rikkahub.ui.pages.zero

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import me.rerere.rikkahub.service.zero.PhotoSource
import me.rerere.rikkahub.service.zero.ReplyLength

@Composable
private fun DialogCard(onDismiss: () -> Unit, content: @Composable () -> Unit) = Dialog(onDismissRequest = onDismiss) {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(zero.incoming)
            .padding(start = 24.dp, end = 16.dp, top = 22.dp, bottom = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) { content() }
}

@Composable
internal fun ConfirmDialog(
    title: String, text: String?, confirm: String, danger: Boolean = true, onDismiss: () -> Unit, onConfirm: () -> Unit,
) = DialogCard(onDismiss) {
    ZText(title, 20.sp, maxLines = 4)
    if (text != null) ZText(text, 15.sp, color = zero.secondary, maxLines = 12)
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
        TextAction("Cancel", onClick = onDismiss)
        TextAction(confirm, if (danger) zero.danger else zero.accent) { onDismiss(); onConfirm() }
    }
}

/** Deleting a chat leaves the contact, which is easy to mistake for nothing happening, so both are offered. */
@Composable
internal fun DeleteChatDialog(
    title: String, contact: String, chat: String?, text: String = "Deleting the contact also deletes their chats, photos and memories.",
    onDismiss: () -> Unit, onContact: () -> Unit, onChat: () -> Unit,
) = DialogCard(onDismiss) {
    ZText(title, 20.sp, maxLines = 4)
    ZText(text, 15.sp, color = zero.secondary, maxLines = 6)
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.End) {
        TextAction(contact, zero.danger) { onDismiss(); onContact() }
        if (chat != null) TextAction(chat, zero.danger) { onDismiss(); onChat() }
        TextAction("Cancel", onClick = onDismiss)
    }
}

data class Choice<T>(val value: T, val label: String, val swatch: Color? = null)

@Composable
internal fun <T> ChoiceDialog(
    title: String, text: String?, choices: List<Choice<T>>, selected: T, onDismiss: () -> Unit, onPick: (T) -> Unit,
) = DialogCard(onDismiss) {
    ZText(title, 20.sp)
    if (text != null) ZText(text, 14.sp, color = zero.secondary, maxLines = 6)
    Column(Modifier.heightIn(max = 400.dp).verticalScroll(rememberScrollState())) {
        choices.forEach { choice ->
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { onDismiss(); onPick(choice.value) },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RadioButton(
                    selected = choice.value == selected, onClick = null, modifier = Modifier.padding(12.dp),
                    colors = RadioButtonDefaults.colors(selectedColor = zero.accent, unselectedColor = zero.secondary),
                )
                ZText(choice.label, 16.sp, modifier = Modifier.weight(1f))
                choice.swatch?.let { Box(Modifier.padding(end = 8.dp).size(24.dp).clip(CircleShape).background(it)) }
            }
        }
    }
}

@Composable
internal fun TextDialog(
    title: String, initial: String, hint: String, confirm: String = "Save",
    onDismiss: () -> Unit, closeFirst: Boolean = true, text: String? = null, onConfirm: (String) -> Unit,
) = DialogCard(onDismiss) {
    var value by remember { mutableStateOf(initial) }
    ZText(title, 20.sp)
    if (text != null) ZText(text, 14.sp, color = zero.secondary, maxLines = 6)
    ZeroInput(value, { value = it }, hint)
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
        TextAction("Cancel", onClick = onDismiss)
        TextAction(confirm) { if (closeFirst) onDismiss(); onConfirm(value.trim()) }
    }
}

/** Filled, rounded single-line input. */
@Composable
internal fun ZeroInput(
    value: String, onChange: (String) -> Unit, hint: String, modifier: Modifier = Modifier,
) = Box(modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(zero.field).padding(horizontal = 16.dp, vertical = 15.dp)) {
    ZeroField(value, onChange, hint, Modifier.fillMaxWidth())
}

@Composable
internal fun ReplyLengthDialog(selected: ReplyLength, onDismiss: () -> Unit, onPick: (ReplyLength) -> Unit) = ChoiceDialog(
    "Reply length", "How much your contacts write. Applies to every chat, from the next reply.",
    ReplyLength.entries.map { Choice(it, it.label) }, selected, onDismiss, onPick,
)

/** Picks where photos come from, then asks for that service's key. */
@Composable
internal fun PhotoSourceDialog(
    selected: PhotoSource, onDismiss: () -> Unit, onPick: (PhotoSource) -> Unit, onKey: (PhotoSource, String) -> Unit,
) {
    var keyFor by remember { mutableStateOf<PhotoSource?>(null) }
    when (val source = keyFor) {
        null -> DialogCard(onDismiss) {
            ZText("Photos from contacts", 20.sp)
            ZText(
                "Ask for a pic and they'll send one. A description of the photo goes to the service you pick (AI Horde runs on " +
                    "volunteers' computers), never your messages. Your own model is the one under AI models and may cost credit.",
                14.sp, color = zero.secondary, maxLines = 10,
            )
            PhotoSource.entries.forEach { option ->
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable {
                        onPick(option)
                        if (option == PhotoSource.FREE || option == PhotoSource.POLLINATIONS) keyFor = option else onDismiss()
                    },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RadioButton(
                        selected = option == selected, onClick = null, modifier = Modifier.padding(12.dp),
                        colors = RadioButtonDefaults.colors(selectedColor = zero.accent, unselectedColor = zero.secondary),
                    )
                    ZText(option.label, 16.sp, modifier = Modifier.weight(1f))
                }
            }
        }

        else -> TextDialog(
            if (source == PhotoSource.FREE) "AI Horde key (optional)" else "Pollinations key", "", "Paste key",
            text = if (source == PhotoSource.FREE) "Works without one. A free key from aihorde.net/register gets you ahead in line. Leave empty to keep things as they are."
            else "Get a free one at enter.pollinations.ai/keys. It starts with sk_. Leave empty to keep the saved one.",
            onDismiss = onDismiss, onConfirm = { if (it.isNotEmpty()) onKey(source, it) },
        )
    }
}
