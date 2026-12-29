package me.rerere.rikkahub.ui.pages.zero

import android.content.ActivityNotFoundException
import android.content.Context
import android.Manifest
import android.annotation.SuppressLint
import android.content.Intent
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import android.net.Uri
import android.speech.RecognizerIntent
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.core.content.FileProvider
import androidx.core.net.toUri
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.NavHostController
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import me.rerere.ai.ui.UIMessagePart
import me.rerere.rikkahub.Screen
import me.rerere.rikkahub.navigation.ChatRouteTarget
import me.rerere.rikkahub.service.ChatPersistenceMode
import me.rerere.rikkahub.service.zero.MAX_UNANSWERED
import me.rerere.rikkahub.service.zero.NOW_AND_THEN
import me.rerere.rikkahub.service.zero.PhotoSource
import me.rerere.rikkahub.ui.components.ai.prepareImportedPickerFiles
import me.rerere.rikkahub.ui.components.ui.ToastType
import me.rerere.rikkahub.ui.context.LocalNavController
import me.rerere.rikkahub.ui.context.LocalToaster
import me.rerere.rikkahub.ui.pages.chat.decodeChatRouteText
import me.rerere.rikkahub.utils.navigateToChatPage
import me.rerere.rikkahub.utils.openAttachmentUri
import me.rerere.rikkahub.utils.writeClipboardText
import org.koin.androidx.compose.koinViewModel
import org.koin.core.parameter.parametersOf
import java.io.File
import kotlin.uuid.Uuid

private enum class ChatDialog { DISAPPEARING, THEME, CLEAR, DELETE_CHAT, LENGTH, LOOK, PHOTOS, SCENE, TEXTS_FIRST }

internal val DISAPPEARING = listOf(
    Choice(0L, "Off"), Choice(86_400L, "24 hours"), Choice(604_800L, "7 days"), Choice(7_776_000L, "90 days"),
)

private val TEXTS_FIRST = listOf(
    Choice(0, "Off"), Choice(1, "Every minute"), Choice(5, "Every 5 minutes"), Choice(15, "Every 15 minutes"),
    Choice(60, "Every hour"), Choice(NOW_AND_THEN, "Now and then"),
)

/** Asks for what texting on a schedule needs: notifications, and not being put to sleep by the phone. */
@Composable
private fun rememberStayAwake(): () -> Unit {
    val context = LocalContext.current
    val battery = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {}
    fun askBattery() {
        if (context.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(context.packageName)) return
        @SuppressLint("BatteryLife")
        val intent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, "package:${context.packageName}".toUri())
        runCatching { battery.launch(intent) }
    }
    val notifications = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { askBattery() }
    return {
        if (Build.VERSION.SDK_INT >= 33) notifications.launch(Manifest.permission.POST_NOTIFICATIONS) else askBattery()
    }
}

@Composable
fun ZeroChatPage(target: ChatRouteTarget) {
    val nav = LocalNavController.current
    val context = LocalContext.current
    val toaster = LocalToaster.current
    val scope = rememberCoroutineScope()
    val vm = koinViewModel<ZeroChatVM>(key = target.id) { parametersOf(target.id) }
    val state by vm.state.collectAsStateWithLifecycle()
    var text by rememberSaveable(target.id, stateSaver = TextFieldValue.Saver) {
        mutableStateOf(TextFieldValue(vm.draft, TextRange(vm.draft.length)))
    }
    var dialog by remember { mutableStateOf<ChatDialog?>(null) }
    var making by remember { mutableStateOf<ChatBubble?>(null) }
    var deleting by remember { mutableStateOf<List<ChatBubble>>(emptyList()) }
    var rewinding by remember { mutableStateOf<ChatBubble?>(null) }
    var resending by remember { mutableStateOf<ChatBubble?>(null) }
    val stayAwake = rememberStayAwake()

    fun import(uris: List<Uri>, done: () -> Unit = {}) {
        if (uris.isEmpty()) return
        scope.launch {
            runCatching { withContext(Dispatchers.IO) { context.prepareImportedPickerFiles(uris, isWorkspaceEnabled = false).also { it.imageUris.forEach(::shrinkPhoto) } } }
                .onSuccess { files ->
                    vm.attachments += files.imageUris.map { UIMessagePart.Image(it.toString()) } + files.documents
                    val refused = files.unsupportedFileNames + files.failedFileNames
                    if (refused.isNotEmpty()) toaster.show("Couldn't add ${refused.joinToString()}", ToastType.Warning)
                }
                .onFailure { toaster.show("Couldn't add that file", ToastType.Error) }
            done()
        }
    }

    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia()) { import(it) }
    val documents = rememberLauncherForActivityResult(ActivityResultContracts.GetMultipleContents()) { import(it) }
    val camera = rememberCamera { import(listOf(it)) }
    val speech = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()?.let { heard ->
            val joined = (text.text.trimEnd() + " " + heard).trim()
            text = TextFieldValue(joined, TextRange(joined.length))
        }
    }

    // Shared text and files arrive with the route, once.
    LaunchedEffect(target) {
        target.persistenceMode?.let(ChatPersistenceMode::fromRouteValue)?.let(vm::ensureMode)
        if (vm.consumedTarget == target) return@LaunchedEffect
        vm.consumedTarget = target
        decodeChatRouteText(target.text).takeIf { it.isNotBlank() }?.let { text = TextFieldValue(it, TextRange(it.length)) }
        import(target.files.map { it.toUri() })
    }
    LaunchedEffect(vm) { vm.errors.collect { toaster.show(it.message ?: "Something went wrong", ToastType.Error) } }
    val latestText by rememberUpdatedState(text.text)
    DisposableEffect(vm) { onDispose { vm.saveDraft(latestText) } }
    val lifecycle = LocalLifecycleOwner.current
    LaunchedEffect(vm, lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) { vm.state.collect { vm.markRead(it) } }
    }

    val actions = remember(vm, nav) {
        object : ZeroChatActions {
            override fun back() = nav.backToHome()
            override fun call(video: Boolean) {
                toaster.show(if (video) "Video calls aren't available yet" else "Voice calls aren't available yet")
            }

            override fun openContact() {
                vm.state.value.contactId?.let { nav.navigate(Screen.AssistantDetail(it.toString())) }
            }

            override fun newChat() = navigateToChatPage(nav, Uuid.random())
            override fun openMedia() = nav.navigate(Screen.ZeroMedia(target.id))
            override fun openCoreInstructions() = nav.navigate(Screen.ZeroCoreInstructions)
            override fun openPastChats() {
                vm.state.value.contactId?.let { nav.navigate(Screen.ZeroPastChats(it.toString())) }
            }

            override fun toggleMute() = vm.toggleMute()
            override fun chooseDisappearing() { dialog = ChatDialog.DISAPPEARING }
            override fun chooseTheme() { dialog = ChatDialog.THEME }
            override fun toggleTexting() = vm.toggleTexting()
            override fun toggleThinking() = vm.toggleThinking()
            override fun chooseTextsFirst() { dialog = ChatDialog.TEXTS_FIRST }
            override fun toggleRoleplay() { if (vm.state.value.roleplay) vm.setRoleplay(false) else dialog = ChatDialog.SCENE }
            override fun editScene() { dialog = ChatDialog.SCENE }
            override fun chooseLength() { dialog = ChatDialog.LENGTH }
            override fun describeLook() { dialog = ChatDialog.LOOK }
            override fun loadPhoto(bubble: ChatBubble) {
                when (vm.state.value.photoSource) {
                    PhotoSource.OFF -> dialog = ChatDialog.PHOTOS
                    PhotoSource.PERCHANCE -> making = bubble
                    else -> vm.loadPhoto(bubble)
                }
            }
            override fun stop() = vm.stop()
            override fun clear() { dialog = ChatDialog.CLEAR }
            override fun deleteChat() { dialog = ChatDialog.DELETE_CHAT }
            override fun retry() = vm.retry()
            override fun resend(bubble: ChatBubble) {
                val (_, losesMessages) = vm.state.value.bubbles.resendPoint(bubble) ?: return
                if (losesMessages) resending = bubble else vm.resend(bubble)
            }
            override fun answer(approval: BubbleApproval, approved: Boolean) = vm.answer(approval, approved)
            override fun open(file: BubbleFile) { context.openAttachmentUri(file.url.toUri(), file.mime) }

            override fun send(text: String, replyTo: ChatBubble?, editing: ChatBubble?) {
                if (editing != null) {
                    vm.edit(editing, text)
                } else {
                    vm.send(text, vm.attachments, replyTo)
                    vm.attachments = emptyList()
                }
                setText(TextFieldValue(""))
                vm.saveDraft("")
            }

            private fun setText(value: TextFieldValue) { text = value }
            override fun typing() = vm.typing()

            override fun dictate() {
                try {
                    speech.launch(
                        Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                    )
                } catch (_: ActivityNotFoundException) {
                    toaster.show("This phone has no voice typing app", ToastType.Warning)
                }
            }

            override fun pasteImage(image: Uri, done: () -> Unit) = import(listOf(image), done)
            override fun pickImages() =
                gallery.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))

            override fun takePhoto() = camera()
            override fun pickFiles() = documents.launch("*/*")
            override fun removeAttachment(part: UIMessagePart) { vm.attachments -= part }
            override fun star(bubbles: List<ChatBubble>) = vm.star(bubbles)
            override fun pin(bubble: ChatBubble) = vm.pin(bubble)
            override fun delete(bubbles: List<ChatBubble>) { deleting = bubbles }
            override fun copy(bubbles: List<ChatBubble>) {
                context.writeClipboardText(bubbles.joinToString("\n") { it.summary })
                toaster.show(if (bubbles.size == 1) "Message copied" else "${bubbles.size} messages copied")
            }

            override fun share(bubbles: List<ChatBubble>) = context.shareText(bubbles.joinToString("\n") { it.summary })
            override fun regenerate(bubble: ChatBubble) = vm.regenerate(bubble)
            override fun canEdit(bubble: ChatBubble) = vm.canEdit(bubble)
            override fun rewind(bubble: ChatBubble) { rewinding = bubble }
        }
    }

    // Opened straight from a notification there is no list underneath yet.
    BackHandler(nav.previousBackStackEntry == null) { nav.backToHome() }
    ZeroChatScreen(state, text, { text = it }, vm.attachments, actions, searchQuery = target.searchQuery)

    making?.let { bubble ->
        PerchanceDialog(bubble.photo.orEmpty(), { making = null }) { picture ->
            val failed = "Couldn't take that picture. Save it, then send it with the paperclip"
            if (picture == null) toaster.show(failed, ToastType.Warning)
            else vm.savePhoto(bubble, picture) { saved -> if (saved) making = null else toaster.show(failed, ToastType.Warning) }
        }
    }

    when (dialog) {
        ChatDialog.DISAPPEARING -> ChoiceDialog(
            "Disappearing messages",
            "Messages in this chat older than this are deleted when you open it.",
            DISAPPEARING, state.disappearingSeconds, { dialog = null }, vm::setDisappearing,
        )

        ChatDialog.THEME -> ChoiceDialog(
            "Chat theme", null,
            BUBBLE_THEMES.mapIndexed { index, theme -> Choice(index, theme.name, theme.dark) },
            state.theme, { dialog = null }, vm::setTheme,
        )

        ChatDialog.CLEAR -> ConfirmDialog(
            "Clear this chat?", "All messages in this chat will be deleted.", "Clear chat",
            onDismiss = { dialog = null }, onConfirm = vm::clear,
        )

        ChatDialog.DELETE_CHAT -> DeleteChatDialog(
            "Delete chat with ${state.name}?", "Delete contact", "Delete this chat only",
            onDismiss = { dialog = null },
            onContact = { vm.deleteContact(); nav.backToHome() },
            onChat = { vm.deleteChat(); nav.backToHome() },
        )

        ChatDialog.TEXTS_FIRST -> ChoiceDialog(
            "Texts me first",
            (if (state.bubbles.isEmpty()) "Send the first message yourself, then this starts. " else "") +
                "How long it stays quiet before ${state.name} writes. Every text uses your API credit. After $MAX_UNANSWERED texts without an answer they wait for you.",
            TEXTS_FIRST, state.textsFirst, { dialog = null },
        ) { minutes ->
            vm.setTextsFirst(minutes)
            if (minutes > 0) stayAwake()
        }

        ChatDialog.LENGTH -> ReplyLengthDialog(state.replyLength, { dialog = null }, vm::setReplyLength)
        ChatDialog.SCENE -> TextDialog(
            "Roleplay with ${state.name}", state.scene, "We meet at a gig in the rain…", confirm = if (state.roleplay) "Save" else "Start",
            text = "They'll write scenes with *actions* and dialogue. Where does the story start? You can leave it empty.",
            onDismiss = { dialog = null }, onConfirm = { vm.setRoleplay(true, it) },
        )
        ChatDialog.PHOTOS -> PhotoSourceDialog(state.photoSource, { dialog = null }, vm::setPhotoSource, vm::setPhotoKey)
        ChatDialog.LOOK -> TextDialog(
            "How ${state.name} looks", state.look, "Goth girl, 25, black bob…", onDismiss = { dialog = null }, onConfirm = vm::setLook,
        )

        null -> Unit
    }
    rewinding?.let { bubble ->
        ConfirmDialog(
            "Rewind to here?", "Everything after this message is deleted for good.", "Rewind",
            onDismiss = { rewinding = null }, onConfirm = { vm.rewind(bubble) },
        )
    }
    resending?.let { bubble ->
        ConfirmDialog(
            "Send this again?", "You get a new reply, and everything after this message is deleted for good.", "Send again",
            onDismiss = { resending = null }, onConfirm = { vm.resend(bubble) },
        )
    }
    if (deleting.isNotEmpty()) {
        val bubbles = deleting
        ConfirmDialog(
            if (bubbles.size == 1) "Delete message?" else "Delete ${bubbles.size} messages?", null, "Delete",
            onDismiss = { deleting = emptyList() }, onConfirm = { vm.delete(bubbles) },
        )
    }
}

/** Returns to the chat list, creating it when the chat was opened from a notification. */
internal fun NavHostController.backToHome() {
    if (!popBackStack<Screen.Home>(inclusive = false)) {
        navigate(Screen.Home) { popUpTo(0) { inclusive = true } }
    }
}

internal fun Context.shareable(file: File): Uri = FileProvider.getUriForFile(this, "$packageName.fileprovider", file)

internal fun Context.shareText(text: String) = startActivity(
    Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text), null)
)
