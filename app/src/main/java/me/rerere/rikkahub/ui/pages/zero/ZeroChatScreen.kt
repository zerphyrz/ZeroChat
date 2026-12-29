package me.rerere.rikkahub.ui.pages.zero

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowRight
import androidx.compose.material.icons.automirrored.rounded.Reply
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.outlined.Call
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Keyboard
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.KeyboardDoubleArrowDown
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import me.rerere.ai.ui.UIMessagePart
import me.rerere.rikkahub.ui.components.ui.EmojiPicker
import me.rerere.rikkahub.ui.hooks.HapticPattern

/** Everything the chat screen can ask for. */
internal interface ZeroChatActions {
    fun back() = Unit
    fun call(video: Boolean) = Unit
    fun openContact() = Unit
    fun newChat() = Unit
    fun openMedia() = Unit
    fun openPastChats() = Unit
    fun openCoreInstructions() = Unit
    fun toggleMute() = Unit
    fun chooseDisappearing() = Unit
    fun chooseTheme() = Unit
    fun toggleTexting() = Unit
    fun toggleThinking() = Unit
    fun chooseTextsFirst() = Unit
    fun chooseLength() = Unit
    fun toggleRoleplay() = Unit
    fun editScene() = Unit
    fun describeLook() = Unit
    fun loadPhoto(bubble: ChatBubble) = Unit
    fun stop() = Unit
    fun clear() = Unit
    fun deleteChat() = Unit
    fun retry() = Unit
    fun resend(bubble: ChatBubble) = Unit
    fun answer(approval: BubbleApproval, approved: Boolean) = Unit
    fun open(file: BubbleFile) = Unit
    fun send(text: String, replyTo: ChatBubble?, editing: ChatBubble?) = Unit
    fun typing() = Unit
    fun dictate() = Unit
    fun pickImages() = Unit
    fun pasteImage(image: android.net.Uri, done: () -> Unit) = Unit
    fun takePhoto() = Unit
    fun pickFiles() = Unit
    fun removeAttachment(part: UIMessagePart) = Unit
    fun star(bubbles: List<ChatBubble>) = Unit
    fun pin(bubble: ChatBubble) = Unit
    fun delete(bubbles: List<ChatBubble>) = Unit
    fun copy(bubbles: List<ChatBubble>) = Unit
    fun share(bubbles: List<ChatBubble>) = Unit
    fun regenerate(bubble: ChatBubble) = Unit
    fun canEdit(bubble: ChatBubble): Boolean = false

    /** Goes back to [bubble]: everything after it is deleted. */
    fun rewind(bubble: ChatBubble) = Unit
}

@Composable
internal fun ZeroChatScreen(
    state: ZeroChatUiState,
    text: TextFieldValue,
    onText: (TextFieldValue) -> Unit,
    attachments: List<UIMessagePart>,
    actions: ZeroChatActions,
    searchQuery: String? = null,
) {
    val rows = remember(state.bubbles) { chatRows(state.bubbles) }
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    var selected by remember { mutableStateOf(emptySet<String>()) }
    var replyKey by remember { mutableStateOf<String?>(null) }
    var editing by remember { mutableStateOf<ChatBubble?>(null) }
    var highlighted by remember { mutableStateOf<String?>(null) }
    var search by remember { mutableStateOf(searchQuery?.ifBlank { null }) }
    var searchHit by remember { mutableIntStateOf(0) }
    val chosen = state.bubbles.filter { it.key in selected }
    val replyTo = replyKey?.let { key -> state.bubbles.firstOrNull { it.key == key } }
    val hits = remember(rows, search) {
        search?.takeIf { it.isNotBlank() }?.let { query ->
            rows.filterIsInstance<ChatRow.Message>().filter { it.bubble.summary.contains(query, ignoreCase = true) }.map { it.key }
        }.orEmpty()
    }

    suspend fun reveal(key: String) {
        val index = rows.indexOfFirst { it.key == key }
        if (index < 0) return
        listState.animateScrollToItem(index, -120)
        highlighted = key
        delay(900)
        highlighted = null
    }

    LaunchedEffect(search, searchHit, hits.size) { hits.getOrNull(searchHit)?.let { reveal(it) } }
    // Your own message always brings the list back down; replies only when you are already there.
    val newest = rows.firstOrNull { it is ChatRow.Message }?.let { (it as ChatRow.Message).bubble }
    LaunchedEffect(newest?.key) {
        if (newest != null && (newest.mine || listState.firstVisibleItemIndex <= 2)) listState.animateScrollToItem(0)
    }
    LaunchedEffect(state.bubbles) { selected = selected.filterTo(mutableSetOf()) { key -> state.bubbles.any { it.key == key } } }

    BackHandler(enabled = selected.isNotEmpty() || search != null) {
        if (selected.isNotEmpty()) selected = emptySet() else search = null
    }

    Column(Modifier.fillMaxSize().background(zero.background)) {
        when {
            selected.isNotEmpty() -> SelectionBar(
                state, chosen, actions,
                onClose = { selected = emptySet() },
                onReply = { replyKey = it.key; editing = null },
                onEdit = {
                    editing = it
                    replyKey = null
                    onText(TextFieldValue(it.text, TextRange(it.text.length)))
                },
            )

            search != null -> SearchBar(
                search.orEmpty(), hits.size, searchHit,
                onChange = { search = it; searchHit = 0 },
                onMove = { step -> if (hits.isNotEmpty()) searchHit = (searchHit + step).mod(hits.size) },
                onClose = { search = null; searchHit = 0 },
            )

            else -> ChatBar(state, actions) { search = ""; searchHit = 0 }
        }
        HorizontalDivider(thickness = 1.dp, color = zero.divider)
        state.pinned?.let { pinned -> PinnedBar(pinned) { scope.launch { reveal(pinned.key) } } }

        Column(Modifier.weight(1f).fillMaxWidth().clipToBounds().doodleWallpaper()) {
            Box(Modifier.weight(1f).fillMaxWidth()) {
                ChatList(
                    state, rows, listState, selected, highlighted, actions,
                    onSelect = { bubble -> selected = if (bubble.key in selected) selected - bubble.key else selected + bubble.key },
                    onReply = { replyKey = it.key; editing = null },
                    onQuote = { key -> scope.launch { reveal(key) } },
                )
                val away by remember { derivedStateOf { listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 160 } }
                androidx.compose.animation.AnimatedVisibility(
                    visible = away,
                    enter = scaleIn() + fadeIn(),
                    exit = scaleOut() + fadeOut(),
                    modifier = Modifier.align(Alignment.BottomEnd).padding(end = 12.dp, bottom = 19.dp),
                ) {
                    Box(
                        Modifier.size(32.dp).clip(CircleShape).background(zero.jump)
                            .clickable { scope.launch { listState.animateScrollToItem(0) } },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            Icons.Rounded.KeyboardDoubleArrowDown, "Jump to latest",
                            tint = zero.text.copy(alpha = 0.75f), modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }
            InputArea(
                text, onText, attachments, state.name, replyTo, editing, actions,
                onCancelContext = {
                    if (editing != null) onText(TextFieldValue(""))
                    replyKey = null
                    editing = null
                },
                onSent = { replyKey = null; editing = null },
            )
        }
    }
}

@Composable
private fun ChatBar(state: ZeroChatUiState, actions: ZeroChatActions, onSearch: () -> Unit) {
    var menu by remember { mutableStateOf(false) }
    var more by remember { mutableStateOf(false) }
    Row(
        Modifier.fillMaxWidth().statusBarsPadding().height(56.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BarIcon(Icons.AutoMirrored.Rounded.ArrowBack, "Back", onClick = actions::back)
        Row(
            Modifier.weight(1f).height(56.dp).clickable(onClick = actions::openContact).padding(start = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ZeroAvatar(state.name, state.avatar, state.contactId.toString(), 36.dp)
            Column(Modifier.padding(start = 12.dp)) {
                ZText(state.name, 18.sp)
                if (state.typing) ZText("typing…", 13.sp, color = zero.secondary)
            }
        }
        BarIcon(Icons.Outlined.Videocam, "Video call", Modifier.width(48.dp), size = 27.dp) { actions.call(true) }
        BarIcon(Icons.Outlined.Call, "Voice call", Modifier.width(48.dp)) { actions.call(false) }
        Box(Modifier.padding(end = 0.dp)) {
            BarIcon(Icons.Rounded.MoreVert, "More options", Modifier.width(44.dp)) { menu = true }
            ZeroMenu(menu, { menu = false }, minWidth = 211.dp) {
                ChatMenuItems(state, actions, { action -> { menu = false; action() } }, onSearch) { more = true }
            }
            ZeroMenu(more, { more = false }, minWidth = 211.dp) {
                fun act(action: () -> Unit): () -> Unit = { more = false; action() }
                val check = @Composable { Icon(Icons.Rounded.Check, "On", tint = zero.accent, modifier = Modifier.size(20.dp)) }
                if (state.typing) ZeroMenuItem("Stop typing", onClick = act(actions::stop))
                ZeroMenuItem("Core instructions", onClick = act(actions::openCoreInstructions))
                ZeroMenuItem("Past chats", onClick = act(actions::openPastChats))
                if (state.roleplay) ZeroMenuItem("Scene", onClick = act(actions::editScene))
                else ZeroMenuItem("Text like a person", trailing = check.takeIf { state.textLikeAPerson }, onClick = act(actions::toggleTexting))
                ZeroMenuItem("Reply length", onClick = act(actions::chooseLength))
                ZeroMenuItem("Look in photos", onClick = act(actions::describeLook))
                ZeroMenuItem("Texts me first", trailing = check.takeIf { state.textsFirst != 0 }, onClick = act(actions::chooseTextsFirst))
                ZeroMenuItem("Think before replying", trailing = check.takeIf { state.thinks }, onClick = act(actions::toggleThinking))
                ZeroMenuDivider()
                ZeroMenuItem("Clear chat", onClick = act(actions::clear))
                ZeroMenuItem("Delete chat", onClick = act(actions::deleteChat))
            }
        }
    }
}

@Composable
internal fun ChatMenuItems(
    state: ZeroChatUiState, actions: ZeroChatActions, act: (() -> Unit) -> () -> Unit, onSearch: () -> Unit, onMore: () -> Unit,
) {
    ZeroMenuItem("New chat", onClick = act(actions::newChat))
    ZeroMenuDivider()
    ZeroMenuItem(
        "Roleplay mode",
        trailing = if (state.roleplay) ({ Icon(Icons.Rounded.Check, "On", tint = zero.accent, modifier = Modifier.size(20.dp)) }) else null,
        onClick = act(actions::toggleRoleplay),
    )
    ZeroMenuItem("View contact", onClick = act(actions::openContact))
    ZeroMenuItem("Search", onClick = act(onSearch))
    ZeroMenuItem("Media, links and docs", onClick = act(actions::openMedia))
    ZeroMenuItem(if (state.muted) "Unmute notifications" else "Mute notifications", onClick = act(actions::toggleMute))
    ZeroMenuItem("Disappearing messages", onClick = act(actions::chooseDisappearing))
    ZeroMenuItem("Chat theme", onClick = act(actions::chooseTheme))
    ZeroMenuDivider()
    ZeroMenuItem(
        "More",
        trailing = { Icon(Icons.AutoMirrored.Rounded.ArrowRight, null, tint = zero.secondary) },
        onClick = act(onMore),
    )
}

@Composable
private fun SelectionBar(
    state: ZeroChatUiState,
    chosen: List<ChatBubble>,
    actions: ZeroChatActions,
    onClose: () -> Unit,
    onReply: (ChatBubble) -> Unit,
    onEdit: (ChatBubble) -> Unit,
) {
    var menu by remember { mutableStateOf(false) }
    val single = chosen.singleOrNull()
    fun act(action: () -> Unit): () -> Unit = { action(); onClose() }
    Row(
        Modifier.fillMaxWidth().statusBarsPadding().height(56.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BarIcon(Icons.AutoMirrored.Rounded.ArrowBack, "Cancel selection", onClick = onClose)
        ZText(chosen.size.toString(), 20.sp, modifier = Modifier.weight(1f).padding(start = 8.dp))
        val slot = Modifier.width(if (single == null) 44.dp else 40.dp) // seven icons still fit a narrow phone
        if (single != null) {
            if (actions.canEdit(single)) BarIcon(Icons.Outlined.Edit, "Edit", slot, size = 22.dp, onClick = act { onEdit(single) })
            BarIcon(Icons.Rounded.History, "Rewind chat to here", slot, onClick = act { actions.rewind(single) })
            BarIcon(Icons.AutoMirrored.Rounded.Reply, "Reply", slot, onClick = act { onReply(single) })
        }
        BarIcon(Icons.Outlined.StarOutline, "Star", slot, onClick = act { actions.star(chosen) })
        BarIcon(Icons.Outlined.Delete, "Delete", slot, onClick = act { actions.delete(chosen) })
        BarIcon(Icons.Outlined.ContentCopy, "Copy", slot, size = 22.dp, onClick = act { actions.copy(chosen) })
        Box {
            BarIcon(Icons.Rounded.MoreVert, "More options", Modifier.width(44.dp)) { menu = true }
            ZeroMenu(menu, { menu = false }, minWidth = 180.dp) {
                fun pick(action: () -> Unit): () -> Unit = { menu = false; action(); onClose() }
                if (single != null) {
                    ZeroMenuItem(if (state.pinnedKey == single.key) "Unpin" else "Pin", onClick = pick { actions.pin(single) })
                    if (!single.mine) ZeroMenuItem("Ask for another reply", onClick = pick { actions.regenerate(single) })
                }
                ZeroMenuItem("Share", onClick = pick { actions.share(chosen) })
            }
        }
    }
}

@Composable
private fun SearchBar(
    query: String, count: Int, current: Int, onChange: (String) -> Unit, onMove: (Int) -> Unit, onClose: () -> Unit,
) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    Row(
        Modifier.fillMaxWidth().statusBarsPadding().height(56.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BarIcon(Icons.AutoMirrored.Rounded.ArrowBack, "Close search", onClick = onClose)
        ZeroField(query, onChange, "Search…", Modifier.weight(1f).focusRequester(focus))
        if (query.isNotBlank()) ZText(if (count == 0) "0" else "${current + 1}/$count", 13.sp, color = zero.secondary)
        BarIcon(Icons.Rounded.KeyboardArrowUp, "Previous match", Modifier.width(44.dp)) { onMove(1) }
        BarIcon(Icons.Rounded.KeyboardArrowDown, "Next match", Modifier.width(44.dp)) { onMove(-1) }
    }
}

/** Single-line field without any chrome. */
@Composable
internal fun ZeroField(value: String, onChange: (String) -> Unit, hint: String, modifier: Modifier = Modifier) {
    BasicTextField(
        value = value,
        onValueChange = onChange,
        singleLine = true,
        textStyle = zeroStyle(16.sp, zero.text),
        cursorBrush = SolidColor(zero.accent),
        modifier = modifier,
        decorationBox = { field ->
            Box(contentAlignment = Alignment.CenterStart) {
                if (value.isEmpty()) ZText(hint, 16.sp, color = zero.secondary)
                field()
            }
        },
    )
}

@Composable
private fun PinnedBar(pinned: ChatBubble, onClick: () -> Unit) {
    Column(Modifier.background(zero.background)) {
        Row(Modifier.fillMaxWidth().height(48.dp).clickable(onClick = onClick), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.padding(start = 18.dp).size(27.5.dp).clip(RoundedCornerShape(7.dp)).background(zero.field),
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.Outlined.PushPin, "Pinned message", tint = zero.secondary, modifier = Modifier.size(19.dp)) }
            Row(Modifier.weight(1f).padding(start = 10.dp, end = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                if (pinned.image != null) {
                    Icon(Icons.Outlined.Image, null, tint = zero.secondary, modifier = Modifier.padding(end = 3.dp).size(14.dp))
                }
                ZText(pinned.summary.replace('\n', ' '), 15.sp)
            }
            pinned.image?.let { AsyncImage(it, null, Modifier.size(48.dp), contentScale = ContentScale.Crop) }
        }
        HorizontalDivider(thickness = 1.dp, color = zero.divider)
    }
}

private enum class Panel { NONE, EMOJI, ATTACH }

@Composable
private fun InputArea(
    text: TextFieldValue,
    onText: (TextFieldValue) -> Unit,
    attachments: List<UIMessagePart>,
    contact: String,
    replyTo: ChatBubble?,
    editing: ChatBubble?,
    actions: ZeroChatActions,
    onCancelContext: () -> Unit,
    onSent: () -> Unit,
) {
    val haptics = zeroHaptics()
    val keyboard = LocalSoftwareKeyboardController.current
    val focus = remember { FocusRequester() }
    var panel by remember { mutableStateOf(Panel.NONE) }
    val canSend = text.text.isNotBlank() || attachments.isNotEmpty()
    LaunchedEffect(replyTo?.key, editing?.key) {
        if (replyTo != null || editing != null) {
            focus.requestFocus()
            keyboard?.show()
        }
    }
    BackHandler(enabled = panel != Panel.NONE) { panel = Panel.NONE }

    Column(Modifier.fillMaxWidth().navigationBarsPadding().imePadding()) {
        if (panel == Panel.ATTACH) {
            AttachPanel { action ->
                panel = Panel.NONE
                action(actions)
            }
        }
        Row(
            Modifier.fillMaxWidth().padding(start = 8.dp, end = 9.7.dp, bottom = 4.dp),
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Column(Modifier.weight(1f).clip(RoundedCornerShape(24.dp)).background(zero.incoming)) {
                val context = editing ?: replyTo
                if (context != null) {
                    Box(Modifier.padding(start = 4.dp, end = 4.dp, top = 4.dp)) {
                        QuoteBlock(
                            author = if (editing != null) "Edit message" else if (context.mine) "You" else contact,
                            text = context.summary, fromMe = context.mine, background = zero.incomingQuote,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Icon(
                            Icons.Rounded.Close, "Cancel", tint = zero.secondary,
                            modifier = Modifier.align(Alignment.TopEnd).padding(6.dp).size(18.dp)
                                .clip(CircleShape).clickable(onClick = onCancelContext),
                        )
                    }
                }
                if (attachments.isNotEmpty()) AttachmentStrip(attachments, actions::removeAttachment)
                Row(verticalAlignment = Alignment.Bottom) {
                    BarIcon(
                        if (panel == Panel.EMOJI) Icons.Outlined.Keyboard else ZeroIcons.Sticker, "Emoji", tint = zero.secondary,
                    ) {
                        if (panel == Panel.EMOJI) {
                            panel = Panel.NONE
                            focus.requestFocus()
                            keyboard?.show()
                        } else {
                            keyboard?.hide()
                            panel = Panel.EMOJI
                        }
                    }
                    Box(Modifier.weight(1f)) { ImagePaste(actions::pasteImage) {
                        BasicTextField(
                            value = text,
                            onValueChange = {
                                if (it.text != text.text) actions.typing()
                                onText(it)
                            },
                            textStyle = zeroStyle(16.5.sp, zero.text).copy(lineHeight = 22.sp),
                            cursorBrush = SolidColor(zero.accent),
                            maxLines = 6,
                            modifier = Modifier.fillMaxWidth().padding(vertical = 13.dp).focusRequester(focus),
                            decorationBox = { field ->
                                Box {
                                    if (text.text.isEmpty()) ZText("Message", 16.5.sp, color = zero.secondary)
                                    field()
                                }
                            },
                        )
                    } }
                    BarIcon(ZeroIcons.Attach, "Attach", tint = zero.secondary) {
                        keyboard?.hide()
                        panel = if (panel == Panel.ATTACH) Panel.NONE else Panel.ATTACH
                    }
                    if (text.text.isEmpty()) {
                        BarIcon(Icons.Outlined.CameraAlt, "Camera", tint = zero.secondary, onClick = actions::takePhoto)
                    }
                }
            }
            Box(
                Modifier.size(48.dp).clip(CircleShape).background(zero.accent).clickable {
                    if (canSend) {
                        haptics.perform(HapticPattern.Send)
                        actions.send(text.text, replyTo, editing)
                        onSent()
                    } else {
                        haptics.perform(HapticPattern.Pop)
                        actions.dictate()
                    }
                },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    if (canSend) Icons.AutoMirrored.Rounded.Send else Icons.Rounded.Mic,
                    if (canSend) "Send" else "Speak",
                    tint = zero.onAccent, modifier = Modifier.size(24.dp),
                )
            }
        }
        if (panel == Panel.EMOJI) {
            EmojiPicker(
                modifier = Modifier.fillMaxWidth().background(zero.background),
                height = 280,
                showSearch = false,
                onEmojiSelected = { emoji ->
                    val at = text.selection
                    val next = text.text.replaceRange(at.min, at.max, emoji.emoji)
                    onText(TextFieldValue(next, TextRange(at.min + emoji.emoji.length)))
                    actions.typing()
                },
            )
        }
    }
}

@Composable
private fun AttachmentStrip(attachments: List<UIMessagePart>, onRemove: (UIMessagePart) -> Unit) {
    LazyRow(
        Modifier.fillMaxWidth().padding(top = 8.dp),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items(attachments) { part ->
            Box {
                if (part is UIMessagePart.Image) {
                    AsyncImage(part.url, null, Modifier.size(64.dp).clip(RoundedCornerShape(12.dp)), contentScale = ContentScale.Crop)
                } else {
                    Row(
                        Modifier.height(64.dp).clip(RoundedCornerShape(12.dp)).background(zero.field).padding(start = 10.dp, end = 30.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Rounded.Description, null, tint = zero.secondary)
                        Spacer(Modifier.width(6.dp))
                        ZText((part as? UIMessagePart.Document)?.fileName ?: "File", 13.sp, modifier = Modifier.width(110.dp), maxLines = 2)
                    }
                }
                Icon(
                    Icons.Rounded.Close, "Remove", tint = Color.White,
                    modifier = Modifier.align(Alignment.TopEnd).padding(3.dp).size(20.dp).clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.6f)).clickable { onRemove(part) }.padding(3.dp),
                )
            }
        }
    }
}

@Composable
private fun AttachPanel(onPick: (ZeroChatActions.() -> Unit) -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp).clip(RoundedCornerShape(24.dp))
            .background(zero.incoming).padding(vertical = 18.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
    ) {
        AttachItem("Gallery", Icons.Rounded.PhotoLibrary, Color(0xFF2D8CFF)) { onPick { pickImages() } }
        AttachItem("Camera", Icons.Rounded.PhotoCamera, Color(0xFFFF2E74)) { onPick { takePhoto() } }
        AttachItem("Document", Icons.Rounded.Description, Color(0xFF7F66FF)) { onPick { pickFiles() } }
    }
}

@Composable
private fun AttachItem(label: String, icon: ImageVector, tint: Color, onClick: () -> Unit) {
    Column(
        Modifier.clip(RoundedCornerShape(16.dp)).clickable(onClick = onClick).padding(6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(Modifier.size(54.dp).clip(RoundedCornerShape(16.dp)).background(zero.background), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = tint, modifier = Modifier.size(26.dp))
        }
        ZText(label, 13.sp, color = zero.secondary, weight = FontWeight.Medium)
    }
}
