package me.rerere.rikkahub.ui.pages.zero

import android.content.Context
import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import me.rerere.rikkahub.R
import me.rerere.rikkahub.RouteActivity
import me.rerere.rikkahub.service.zero.DEFAULT_APP_NAME

/** Renames the app, then offers a home screen icon with that name, which Android only allows as a second icon. */
@Composable
internal fun AppNameDialog(current: String, onDismiss: () -> Unit, onRename: (String) -> Unit) {
    val context = LocalContext.current
    var renamed by remember { mutableStateOf<String?>(null) }
    val name = renamed
    if (name == null) {
        TextDialog(
            "App name", current, DEFAULT_APP_NAME, onDismiss = { if (renamed == null) onDismiss() },
            onConfirm = { text ->
                val new = text.ifBlank { DEFAULT_APP_NAME }
                onRename(new)
                if (ShortcutManagerCompat.isRequestPinShortcutSupported(context)) renamed = new else onDismiss()
            },
            closeFirst = false,
        )
    } else {
        ConfirmDialog(
            "Add a \"$name\" icon?",
            "Android won't let an app rename its own icon, but it can add a new one to your home screen with this name. " +
                "You can then take the old one off your home screen.",
            "Add icon", danger = false, onDismiss = onDismiss, onConfirm = { context.pinIcon(name) },
        )
    }
}

private fun Context.pinIcon(name: String) {
    val open = Intent(this, RouteActivity::class.java).setAction(Intent.ACTION_MAIN)
        .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
    val shortcut = ShortcutInfoCompat.Builder(this, "renamed_app_${name.hashCode()}")
        .setShortLabel(name).setLongLabel(name)
        .setIcon(IconCompat.createWithResource(this, R.mipmap.ic_launcher_lastchat))
        .setIntent(open).build()
    ShortcutManagerCompat.requestPinShortcut(this, shortcut, null)
}
