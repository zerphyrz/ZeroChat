package me.rerere.rikkahub.ui.pages.zero

import android.app.Activity
import android.app.KeyguardManager
import android.content.ActivityNotFoundException
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoStories
import androidx.compose.material.icons.outlined.Extension
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.People
import androidx.compose.material.icons.outlined.Psychology
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import me.rerere.rikkahub.Screen
import me.rerere.rikkahub.ui.components.ui.ToastType
import me.rerere.rikkahub.ui.context.LocalNavController
import me.rerere.rikkahub.ui.context.LocalToaster
import me.rerere.rikkahub.utils.base64Encode
import me.rerere.rikkahub.utils.navigateToChatPage
import org.koin.androidx.compose.koinViewModel
import java.io.File
import kotlin.uuid.Uuid

@Composable
fun ZeroHomePage(vm: ZeroHomeVM = koinViewModel()) {
    val nav = LocalNavController.current
    val context = LocalContext.current
    val toaster = LocalToaster.current
    val state by vm.state.collectAsStateWithLifecycle()
    val found by vm.found.collectAsStateWithLifecycle()
    var query by rememberSaveable { mutableStateOf<String?>(null) }
    var renaming by remember { mutableStateOf(false) }
    var naming by remember { mutableStateOf(false) }
    var editingThought by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf<List<HomeChat>>(emptyList()) }
    // Deliberately not saved: leaving the list or the app locks it again.
    var unlocked by remember { mutableStateOf(false) }
    var afterUnlock by remember { mutableStateOf<(() -> Unit)?>(null) }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { unlocked = false }

    val keyguard = remember(context) { context.getSystemService(KeyguardManager::class.java) }
    val credential = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK) afterUnlock?.invoke()
        afterUnlock = null
    }
    fun withScreenLock(action: () -> Unit) {
        @Suppress("DEPRECATION")
        val intent = keyguard.createConfirmDeviceCredentialIntent("Locked chats", "Confirm it's you")
        if (intent == null) {
            toaster.show("Set a screen lock on this phone first", ToastType.Warning)
        } else {
            afterUnlock = action
            credential.launch(intent)
        }
    }

    val camera = rememberCamera { nav.navigate(Screen.ZeroNewChat(files = listOf(it.toString()))) }
    val currentState by rememberUpdatedState(state)
    val actions = remember(vm, nav) {
        object : ZeroHomeActions {
            override fun open(chat: HomeChat) = nav.openChat(vm, chat)
            override fun openFound(message: FoundMessage) =
                vm.openFound(message) { navigateToChatPage(nav, it, searchQuery = vm.query.value) }

            override fun ask(text: String) {
                val main = currentState.main ?: return
                vm.open(main.contactId, main.conversationId) { id ->
                    navigateToChatPage(nav, id, initText = text.takeIf { it.isNotBlank() }?.base64Encode())
                }
            }

            override fun camera() = camera()
            override fun newChat() = nav.navigate(Screen.ZeroNewChat())
            override fun newContact() { naming = true }
            override fun starred() = nav.navigate(Screen.ZeroStarred)
            override fun readAll() = vm.readAll()
            override fun rename() { renaming = true }
            override fun updatesSeen() = vm.updatesSeen()
            override fun settings() = nav.navigate(Screen.Setting)
            override fun openLocked() = withScreenLock { unlocked = true }
            override fun flag(chats: List<HomeChat>, flag: ContactFlag) {
                if (flag == ContactFlag.LOCKED) withScreenLock { vm.toggle(chats, flag) } else vm.toggle(chats, flag)
            }

            override fun delete(chats: List<HomeChat>) { deleting = chats }
            override fun contactInfo(chat: HomeChat) = nav.navigate(Screen.AssistantDetail(chat.contactId))
        }
    }

    if (unlocked) {
        BackHandler { unlocked = false }
        ChatListPage("Locked chats", state.chats.filter { it.locked }, "Hold a chat, then choose Lock chat to hide it here", { unlocked = false },
            onLongClick = { vm.toggle(listOf(it), ContactFlag.LOCKED); toaster.show("${it.name} unlocked") },
        ) { nav.openChat(vm, it) }
    } else {
        ZeroHomeScreen(state, query, { query = it; vm.query.value = it.orEmpty() }, found, actions) { tab ->
            HomeOtherTab(tab, state, nav::navigate) { editingThought = true }
        }
    }

    if (renaming) AppNameDialog(state.appName, { renaming = false }, vm::setAppName)
    if (naming) {
        TextDialog("New contact", "", "Name", "Create", { naming = false }) { name ->
            if (name.isNotBlank()) vm.addContact(name) { nav.navigate(Screen.AssistantDetail(it)) }
        }
    }
    if (editingThought) ThoughtDialog(state.thought, { editingThought = false }, vm::setThought)
    if (deleting.isNotEmpty()) {
        val chats = deleting
        DeleteContactsDialog(chats, state.chats.size, { deleting = emptyList() }, { vm.deleteContacts(chats) }) { vm.deleteChats(chats) }
    }
}

@Composable
internal fun DeleteContactsDialog(
    chosen: List<HomeChat>, total: Int, onDismiss: () -> Unit, onContact: () -> Unit, onChat: () -> Unit,
) = DeleteChatDialog(
    if (chosen.size == 1) "Delete ${chosen.single().name}?" else "Delete ${chosen.size} contacts?",
    if (chosen.size == 1) "Delete contact" else "Delete contacts",
    (if (chosen.size == 1) "Delete chats only" else "Delete their chats only").takeIf { chosen.any { it.conversationId != null } },
    "Deleting the contact also deletes their chats, photos and memories." +
        if (chosen.size >= total) " The app needs at least one contact, so a new Zero will take their place." else "",
    onDismiss, onContact, onChat,
)

@Composable
internal fun ThoughtDialog(thought: String, onDismiss: () -> Unit, onSave: (String) -> Unit) =
    TextDialog("Share a thought", thought, "Your contacts will know about it", "Share", onDismiss, onConfirm = onSave)

internal fun NavHostController.openChat(vm: ZeroHomeVM, chat: HomeChat, text: String? = null, files: List<String> = emptyList()) =
    vm.open(chat.contactId, chat.conversationId) { id ->
        navigateToChatPage(this, id, initText = text, initFiles = files.map(android.net.Uri::parse))
    }

@Composable
internal fun ChatListPage(
    title: String, chats: List<HomeChat>, empty: String, onBack: () -> Unit,
    onLongClick: (HomeChat) -> Unit = {}, header: (@Composable () -> Unit)? = null, onClick: (HomeChat) -> Unit,
) = Column(Modifier.fillMaxSize().background(zero.background)) {
    ZeroTopBar(title, onBack)
    if (chats.isEmpty() && header == null) EmptyNote(empty)
    LazyColumn(Modifier.weight(1f)) {
        if (header != null) item("header") { header() }
        items(chats, key = { it.contactId }) { ChatRowItem(it, false, { onLongClick(it) }) { onClick(it) } }
    }
}

@Composable
internal fun EmptyNote(text: String) = Box(Modifier.fillMaxSize().padding(40.dp), contentAlignment = Alignment.Center) {
    ZText(text, 15.sp, color = zero.secondary, maxLines = 5)
}

@Composable
internal fun HomeOtherTab(tab: HomeTab, state: ZeroHomeState, go: (Screen) -> Unit, onThought: () -> Unit) {
    if (tab == HomeTab.CALLS) return EmptyNote("Calls aren't available yet")
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.Top) {
        if (tab == HomeTab.UPDATES) {
            Section("Status")
            ZeroRow("My status", state.thought.ifBlank { "Share a thought with your contacts" }, icon = {
                ZeroAvatar(state.myName, state.myAvatar, "me", 48.dp)
            }, onClick = onThought)
            Section("Create")
            Link(Icons.Outlined.Image, "Images", "Make pictures with an image model") { go(Screen.ImageGen) }
        } else {
            Link(Icons.Outlined.People, "Characters", "Personalities, memory and tools") { go(Screen.Assistant) }
            Link(Icons.Outlined.Psychology, "Skills", "Things your contacts know how to do") { go(Screen.SettingSkills()) }
            Link(Icons.Outlined.AutoStories, "Lorebooks", "Background knowledge for characters") { go(Screen.SettingLorebooks) }
            Link(Icons.Outlined.Tune, "Additional context", "Extra instructions and files") { go(Screen.SettingAdditionalContext) }
            Link(Icons.Outlined.Extension, "MCP tools", "Connect outside services") { go(Screen.SettingMcp) }
            Link(Icons.Outlined.Terminal, "Workspaces", "A Linux sandbox on this phone") { go(Screen.Workspaces) }
        }
    }
}

@Composable
private fun Section(title: String) =
    ZText(title, 18.sp, modifier = Modifier.padding(start = 16.dp, top = 16.dp, bottom = 6.dp))

@Composable
private fun Link(icon: ImageVector, title: String, subtitle: String, onClick: () -> Unit) =
    ZeroRow(title, subtitle, icon = { RowGlyph(icon) }, onClick = onClick)

/** Takes a photo into the cache; the chat copies it when it is attached. */
@Composable
internal fun rememberCamera(onPhoto: (android.net.Uri) -> Unit): () -> Unit {
    val context = LocalContext.current
    val toaster = LocalToaster.current
    var path by rememberSaveable { mutableStateOf<String?>(null) }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { taken ->
        val file = path?.let(::File)
        path = null
        if (taken && file != null) onPhoto(context.shareable(file)) else file?.delete()
    }
    fun open() {
        val file = context.cacheDir.resolve("camera_${Uuid.random()}.jpg")
        path = file.path
        try {
            camera.launch(context.shareable(file))
        } catch (_: ActivityNotFoundException) {
            toaster.show("No camera app found", ToastType.Warning)
        }
    }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) open() else toaster.show("Allow the camera to take photos", ToastType.Warning)
    }
    return {
        val granted = context.checkSelfPermission(android.Manifest.permission.CAMERA) == android.content.pm.PackageManager.PERMISSION_GRANTED
        if (granted) open() else permission.launch(android.Manifest.permission.CAMERA)
    }
}
