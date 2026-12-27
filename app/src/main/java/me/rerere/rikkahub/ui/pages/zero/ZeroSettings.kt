package me.rerere.rikkahub.ui.pages.zero

import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.Contacts
import androidx.compose.material.icons.outlined.DataUsage
import androidx.compose.material.icons.outlined.DriveFileRenameOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Extension
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Laptop
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.NotificationsNone
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.outlined.Psychology
import androidx.compose.material.icons.outlined.ShortText
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material.icons.outlined.TravelExplore
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.VpnKey
import androidx.compose.material.icons.rounded.QrCode
import androidx.compose.material.icons.rounded.Search
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import me.rerere.rikkahub.Screen
import me.rerere.rikkahub.ui.components.ui.UIAvatar
import me.rerere.rikkahub.ui.context.LocalNavController
import org.koin.androidx.compose.koinViewModel

private class SettingRow(
    val icon: ImageVector, val title: String, val subtitle: String, val screen: Screen?, val action: SettingAction? = null,
)

internal enum class SettingAction { NAME, LENGTH, PHOTOS }

private val SETTING_ROWS = listOf(
    SettingRow(Icons.Outlined.VpnKey, "Account", "API keys and providers", Screen.SettingProvider),
    SettingRow(Icons.Outlined.Tune, "Core instructions", "Rules every contact follows", Screen.ZeroCoreInstructions),
    SettingRow(Icons.Outlined.ShortText, "Reply length", "Shorter or longer texts", null, SettingAction.LENGTH),
    SettingRow(Icons.Outlined.PhotoCamera, "Photos from contacts", "Ask them for a pic", null, SettingAction.PHOTOS),
    SettingRow(Icons.Outlined.Lock, "Privacy", "Permissions, phone integration", Screen.SettingAndroidIntegration),
    SettingRow(Icons.Outlined.Contacts, "Lists", "Manage people and lists", Screen.Assistant),
    SettingRow(ZeroIcons.ChatsOutline, "Chats", "Chat history, backup", Screen.Backup()),
    SettingRow(Icons.Outlined.Palette, "Appearance", "Theme, language, fonts", Screen.SettingDisplay),
    SettingRow(Icons.Outlined.DriveFileRenameOutline, "App name", "Call it anything you like", null, SettingAction.NAME),
    SettingRow(Icons.Outlined.NotificationsNone, "Notifications", "Message tones", null),
    SettingRow(Icons.Outlined.DataUsage, "Storage and data", "Files, chat storage", Screen.SettingChatStorage),
    SettingRow(Icons.Outlined.Memory, "AI models", "Who answers, titles and summaries", Screen.SettingModels),
    SettingRow(Icons.Outlined.Mic, "Voice", "Speech and dictation", Screen.SettingTTS),
    SettingRow(Icons.Outlined.TravelExplore, "Web search", "Search services", Screen.SettingSearch),
    SettingRow(Icons.Outlined.Psychology, "Skills and prompts", "Skills, lorebooks, context", Screen.SettingPromptInjections),
    SettingRow(Icons.Outlined.Extension, "MCP tools", "Connected services", Screen.SettingMcp),
    SettingRow(Icons.Outlined.Terminal, "Workspaces", "Linux sandbox on this phone", Screen.Workspaces),
    SettingRow(Icons.Outlined.Laptop, "Linked devices", "Use it in a browser", Screen.SettingWeb),
    SettingRow(Icons.Outlined.Info, "Help", "About and credits", Screen.SettingAbout),
)

@Composable
fun ZeroSettingsPage(vm: ZeroHomeVM = koinViewModel()) {
    val nav = LocalNavController.current
    val context = LocalContext.current
    val state by vm.state.collectAsStateWithLifecycle()
    var action by remember { mutableStateOf<SettingAction?>(null) }
    var editing by remember { mutableStateOf(false) }
    var sharing by remember { mutableStateOf(false) }
    when (action) {
        SettingAction.NAME -> AppNameDialog(state.appName, { action = null }, vm::setAppName)
        SettingAction.LENGTH -> ReplyLengthDialog(state.replyLength, { action = null }, vm::setReplyLength)
        SettingAction.PHOTOS -> PhotoSourceDialog(state.photoSource, { action = null }, vm::setPhotoSource, vm::setPhotoKey)
        null -> Unit
    }
    ZeroSettingsScreen(
        state, onAction = { action = it }, onBack = { nav.popBackStack() }, onEdit = { editing = true }, onThought = { sharing = true },
        go = { screen ->
            if (screen != null) nav.navigate(screen) else context.startActivity(
                Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
            )
        },
    ) {
        // Invisible on top of the picture: it brings the app's existing picture picker and cropper.
        UIAvatar(state.myName, state.myAvatar, Modifier.size(120.dp).alpha(0f), onUpdate = vm::setAvatar)
    }
    if (editing) TextDialog("Your name", state.myName, "Name", onDismiss = { editing = false }, onConfirm = vm::setProfileName)
    if (sharing) ThoughtDialog(state.thought, { sharing = false }, vm::setThought)
}

@Composable
internal fun ZeroSettingsScreen(
    state: ZeroHomeState,
    onAction: (SettingAction) -> Unit,
    onBack: () -> Unit,
    onEdit: () -> Unit,
    onThought: () -> Unit,
    go: (Screen?) -> Unit,
    avatarPicker: @Composable BoxScope.() -> Unit = {},
) {
    var query by remember { mutableStateOf<String?>(null) }
    val rows = SETTING_ROWS.filter { row -> query.isNullOrBlank() || "${row.title} ${row.subtitle}".contains(query.orEmpty(), true) }
    Column(Modifier.fillMaxSize().background(zero.background)) {
        if (query != null) {
            Row(Modifier.fillMaxWidth().statusBarsPadding().height(56.dp), verticalAlignment = Alignment.CenterVertically) {
                BarIcon(Icons.AutoMirrored.Rounded.ArrowBack, "Close search") { query = null }
                ZeroField(query.orEmpty(), { query = it }, "Search settings", Modifier.weight(1f).padding(horizontal = 8.dp))
            }
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            if (query == null) Profile(state, onBack, onEdit, onThought, { query = "" }, go, avatarPicker)
            rows.forEach { row -> ZeroRow(row.title, row.subtitle, icon = { RowGlyph(row.icon) }) { row.action?.let(onAction) ?: go(row.screen) } }
            Spacer(Modifier.navigationBarsPadding().height(24.dp))
        }
    }
}

@Composable
private fun Profile(
    state: ZeroHomeState, onBack: () -> Unit, onEdit: () -> Unit, onThought: () -> Unit, onSearch: () -> Unit,
    go: (Screen?) -> Unit, avatarPicker: @Composable BoxScope.() -> Unit,
) = Box(Modifier.fillMaxWidth()) {
    Box(Modifier.fillMaxWidth().doodleWallpaper().statusBarsPadding().height(166.dp))
    Box(Modifier.fillMaxWidth().statusBarsPadding().height(311.dp)) {
        Row(Modifier.fillMaxWidth().height(56.dp), verticalAlignment = Alignment.CenterVertically) {
            BarIcon(Icons.AutoMirrored.Rounded.ArrowBack, "Back", onClick = onBack)
            Spacer(Modifier.weight(1f))
            BarIcon(Icons.Rounded.Search, "Search settings", onClick = onSearch)
            BarIcon(Icons.Rounded.QrCode, "Link a browser") { go(Screen.SettingWeb) }
            BarIcon(Icons.Outlined.Edit, "Edit name", onClick = onEdit)
        }
        Box(Modifier.align(Alignment.TopCenter).padding(top = 104.dp)) {
            ZeroAvatar(state.myName, state.myAvatar, "me", 120.dp)
            avatarPicker()
        }
        val shape = RoundedCornerShape(21.dp)
        Box(
            Modifier.align(Alignment.TopCenter).padding(top = 62.dp).widthIn(max = 260.dp).height(43.dp).clip(shape)
                .background(zero.field).border(1.dp, zero.divider, shape).clickable(onClick = onThought).padding(horizontal = 12.dp),
            contentAlignment = Alignment.Center,
        ) { ZText(state.thought.ifBlank { "Share a thought!" }, 14.5.sp, color = zero.secondary) }
        Box(Modifier.align(Alignment.TopCenter).padding(top = 235.dp).height(32.dp).clip(CircleShape).clickable(onClick = onEdit).padding(horizontal = 12.dp), contentAlignment = Alignment.Center) {
            ZText(state.myName.ifBlank { "Add your name" }, 22.sp)
        }
        Row(Modifier.align(Alignment.TopCenter).padding(top = 290.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            ZText("Runs on your own API key.", 14.sp, color = zero.secondary)
            ZText("Manage", 14.sp, color = zero.accent, modifier = Modifier.clickable { go(Screen.SettingProvider) })
        }
    }
}
