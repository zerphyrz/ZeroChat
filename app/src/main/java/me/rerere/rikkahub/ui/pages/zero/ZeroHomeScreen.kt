package me.rerere.rikkahub.ui.pages.zero

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.Call
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.NotificationsOff
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import me.rerere.rikkahub.R
import me.rerere.rikkahub.ui.hooks.HapticPattern

internal enum class HomeTab(val label: String, val icon: ImageVector, val selectedIcon: ImageVector) {
    CHATS("Chats", ZeroIcons.ChatsOutline, ZeroIcons.ChatsFilled),
    UPDATES("Updates", ZeroIcons.Updates, ZeroIcons.Updates),
    COMMUNITIES("Communities", ZeroIcons.Communities, ZeroIcons.Communities),
    CALLS("Calls", Icons.Outlined.Call, Icons.Rounded.Call),
}

private val TITLE_FONT = FontFamily(Font(R.font.zero_title, FontWeight.Normal))

internal const val FILTER_ALL = "all"
internal const val FILTER_UNREAD = "unread"
internal const val FILTER_FAVORITES = "favorites"

/** Everything the chat list can ask for. */
internal interface ZeroHomeActions {
    fun open(chat: HomeChat) = Unit
    fun openFound(message: FoundMessage) = Unit
    fun ask(text: String) = Unit
    fun camera() = Unit
    fun newChat() = Unit
    fun newContact() = Unit
    fun starred() = Unit
    fun readAll() = Unit
    fun rename() = Unit
    fun updatesSeen() = Unit
    fun settings() = Unit
    fun openLocked() = Unit
    fun flag(chats: List<HomeChat>, flag: ContactFlag) = Unit
    fun delete(chats: List<HomeChat>) = Unit
    fun contactInfo(chat: HomeChat) = Unit
}

@Composable
internal fun ZeroHomeScreen(
    state: ZeroHomeState,
    query: String?,
    onQuery: (String?) -> Unit,
    found: List<FoundMessage>,
    actions: ZeroHomeActions,
    otherTab: @Composable (HomeTab) -> Unit = {},
) {
    var tab by rememberSaveable { mutableStateOf(HomeTab.CHATS) }
    var filter by rememberSaveable { mutableStateOf(FILTER_ALL) }
    var archive by rememberSaveable { mutableStateOf(false) }
    var selected by remember { mutableStateOf(emptySet<String>()) }
    val listState = rememberLazyListState()
    val chosen = state.chats.filter { it.contactId in selected }
    val unreadChats = state.open.count { it.unread > 0 }

    BackHandler(selected.isNotEmpty() || query != null || archive || tab != HomeTab.CHATS) {
        when {
            selected.isNotEmpty() -> selected = emptySet()
            query != null -> onQuery(null)
            archive -> archive = false
            else -> tab = HomeTab.CHATS
        }
    }

    Column(Modifier.fillMaxSize().background(zero.background)) {
        Box(Modifier.weight(1f)) {
            Column(Modifier.fillMaxSize()) {
                when {
                    selected.isNotEmpty() -> HomeSelectionBar(chosen, actions) { selected = emptySet() }
                    archive -> ZeroTopBar("Archived", onBack = { archive = false })
                    query != null -> Unit
                    else -> HomeBar(tab, state.appName, actions)
                }
                if (tab != HomeTab.CHATS) {
                    Box(Modifier.weight(1f)) { otherTab(tab) }
                } else {
                    val shown = when {
                        archive -> state.chats.filter { it.archived && !it.locked }
                        !query.isNullOrBlank() -> state.chats.filter { !it.locked && it.name.contains(query, ignoreCase = true) }
                        filter == FILTER_UNREAD -> state.open.filter { it.unread > 0 }
                        filter == FILTER_FAVORITES -> state.open.filter { it.favorite }
                        filter == FILTER_ALL -> state.open
                        else -> state.open.filter { filter in it.tags }
                    }
                    if (query != null) SearchPill(state.mainName, query, onQuery, { actions.ask(it) }, Modifier.statusBarsPadding().padding(top = 8.dp))
                    LazyColumn(Modifier.weight(1f), listState, contentPadding = PaddingValues(bottom = 88.dp)) {
                        if (!archive && query == null) {
                            item("search") { SearchPill(state.mainName, null, onQuery, {}, Modifier.padding(top = 3.5.dp)) }
                            item("filters") { Filters(state, unreadChats, filter) { filter = it } }
                            if (filter == FILTER_ALL) {
                                item("locked") { FolderRow(ZeroIcons.LockedChat, "Locked chats", 0, onClick = actions::openLocked) }
                                item("archived") {
                                    FolderRow(Icons.Outlined.Archive, "Archived", state.chats.count { it.archived && !it.locked }, cut = 3.dp) { archive = true }
                                }
                            }
                        }
                        if (!query.isNullOrBlank()) {
                            item("ask") {
                                ZeroRow("Ask ${state.mainName}", query, icon = { PetalRing(26) }) { actions.ask(query) }
                            }
                        }
                        items(shown, key = { it.contactId }) { chat ->
                            ChatRowItem(
                                chat, chat.contactId in selected,
                                onLongClick = { selected = selected + chat.contactId },
                                onClick = {
                                    if (selected.isEmpty()) actions.open(chat)
                                    else selected = if (chat.contactId in selected) selected - chat.contactId else selected + chat.contactId
                                },
                            )
                        }
                        if (query != null && found.isNotEmpty()) {
                            item("messages") {
                                ZText("Messages", 14.sp, color = zero.secondary, modifier = Modifier.padding(start = 16.dp, top = 14.dp, bottom = 6.dp))
                            }
                            items(found, key = { "found:${it.conversationId}" }) { FoundRow(it) { actions.openFound(it) } }
                        }
                        if (shown.isEmpty() && state.loaded && query == null) {
                            item("empty") {
                                Box(Modifier.fillMaxWidth().padding(top = 48.dp), contentAlignment = Alignment.Center) {
                                    ZText("Nothing here yet", 15.sp, color = zero.secondary)
                                }
                            }
                        }
                    }
                }
            }
            if (tab == HomeTab.CHATS && !archive && query == null && selected.isEmpty()) {
                val scrolled by remember { derivedStateOf { listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 40 } }
                Column(
                    Modifier.align(Alignment.BottomEnd).padding(bottom = 16.dp),
                    horizontalAlignment = Alignment.End,
                    verticalArrangement = Arrangement.spacedBy(20.dp),
                ) {
                    AskButton(state.mainName, collapsed = scrolled) { actions.ask("") }
                    NewChatButton(actions::newChat)
                }
            }
        }
        if (query == null && !archive) BottomBar(tab, unreadChats, !state.updatesSeen) {
            tab = it
            selected = emptySet()
            if (it == HomeTab.UPDATES) actions.updatesSeen()
        }
    }
}

@Composable
private fun HomeBar(tab: HomeTab, appName: String, actions: ZeroHomeActions) {
    var menu by remember { mutableStateOf(false) }
    Row(
        Modifier.fillMaxWidth().statusBarsPadding().height(56.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            if (tab == HomeTab.CHATS) appName else tab.label,
            modifier = Modifier.weight(1f).padding(start = 16.6.dp)
                .combinedClickable(remember { MutableInteractionSource() }, null, onLongClick = actions::rename) {},
            style = zeroStyle(22.sp, zero.text).copy(fontFamily = TITLE_FONT, letterSpacing = (-0.025).em),
            maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
        BarIcon(Icons.Outlined.CameraAlt, "Camera", onClick = actions::camera)
        Box {
            BarIcon(Icons.Rounded.MoreVert, "More options", Modifier.width(41.dp)) { menu = true }
            ZeroMenu(menu, { menu = false }, minWidth = 195.dp) {
                fun act(action: () -> Unit): () -> Unit = { menu = false; action() }
                ZeroMenuItem("New chat", 24.dp, onClick = act(actions::newChat))
                ZeroMenuItem("New contact", 24.dp, onClick = act(actions::newContact))
                ZeroMenuItem("Starred", 24.dp, onClick = act(actions::starred))
                ZeroMenuItem("Read all", 24.dp, onClick = act(actions::readAll))
                ZeroMenuItem("Settings", 24.dp, onClick = act(actions::settings))
            }
        }
        Spacer(Modifier.width(2.dp))
    }
}

@Composable
private fun HomeSelectionBar(chosen: List<HomeChat>, actions: ZeroHomeActions, onClose: () -> Unit) {
    var menu by remember { mutableStateOf(false) }
    fun act(action: () -> Unit): () -> Unit = { menu = false; action(); onClose() }
    Row(
        Modifier.fillMaxWidth().statusBarsPadding().height(56.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BarIcon(Icons.AutoMirrored.Rounded.ArrowBack, "Cancel selection", onClick = onClose)
        ZText(chosen.size.toString(), 20.sp, modifier = Modifier.weight(1f).padding(start = 8.dp))
        BarIcon(Icons.Outlined.PushPin, "Pin or unpin", onClick = act { actions.flag(chosen, ContactFlag.PINNED) })
        BarIcon(Icons.Outlined.Delete, "Delete chats", onClick = act { actions.delete(chosen) })
        BarIcon(Icons.Outlined.NotificationsOff, "Mute or unmute", onClick = act { actions.flag(chosen, ContactFlag.MUTED) })
        BarIcon(Icons.Outlined.Archive, "Archive or unarchive", onClick = act { actions.flag(chosen, ContactFlag.ARCHIVED) })
        Box {
            BarIcon(Icons.Rounded.MoreVert, "More options", Modifier.width(44.dp)) { menu = true }
            ZeroMenu(menu, { menu = false }, minWidth = 195.dp) {
                val single = chosen.singleOrNull()
                if (single != null) ZeroMenuItem("View contact", onClick = act { actions.contactInfo(single) })
                ZeroMenuItem(
                    if (chosen.all { it.favorite }) "Remove from favorites" else "Add to favorites",
                    onClick = act { actions.flag(chosen, ContactFlag.FAVORITE) },
                )
                ZeroMenuItem(if (chosen.all { it.locked }) "Unlock chat" else "Lock chat", onClick = act { actions.flag(chosen, ContactFlag.LOCKED) })
            }
        }
    }
}

@Composable
private fun SearchPill(name: String, query: String?, onQuery: (String?) -> Unit, onAsk: (String) -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier.padding(horizontal = 12.dp).fillMaxWidth().height(48.dp).clip(CircleShape).background(zero.field)
            .then(if (query == null) Modifier.clickable { onQuery("") } else Modifier),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (query == null) {
            Icon(Icons.Rounded.Search, null, tint = zero.secondary, modifier = Modifier.padding(start = 23.dp, end = 8.dp).size(25.dp))
            ZText("Ask $name or Search", 16.sp, color = zero.secondary)
        } else {
            val focus = remember { FocusRequester() }
            LaunchedEffect(Unit) { focus.requestFocus() }
            BarIcon(Icons.AutoMirrored.Rounded.ArrowBack, "Close search", Modifier.padding(start = 8.dp)) { onQuery(null) }
            ZeroField(query, { onQuery(it) }, "Ask $name or Search", Modifier.weight(1f).focusRequester(focus))
            if (query.isNotBlank()) {
                Box(Modifier.padding(end = 12.dp).clip(CircleShape).clickable { onAsk(query) }.padding(8.dp)) { PetalRing(22) }
            }
        }
    }
}

@Composable
private fun Filters(state: ZeroHomeState, unread: Int, selected: String, onSelect: (String) -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(top = 25.dp, bottom = 20.dp).horizontalScroll(rememberScrollState())
            .padding(horizontal = 16.6.dp),
        horizontalArrangement = Arrangement.spacedBy(7.3.dp),
    ) {
        FilterChip("All", selected == FILTER_ALL) { onSelect(FILTER_ALL) }
        FilterChip("Unread", selected == FILTER_UNREAD, unread) { onSelect(FILTER_UNREAD) }
        FilterChip("Favorites", selected == FILTER_FAVORITES) { onSelect(FILTER_FAVORITES) }
        state.lists.forEach { (id, name) -> FilterChip(name, selected == id) { onSelect(id) } }
    }
}

@Composable
private fun FilterChip(label: String, selected: Boolean, count: Int = 0, onClick: () -> Unit) {
    val color = if (selected) zero.onSelected else zero.secondary
    Row(
        Modifier.height(30.5.dp).clip(CircleShape)
            .then(if (selected) Modifier.background(zero.selected) else Modifier.border(1.dp, zero.field, CircleShape))
            .clickable(onClick = onClick).padding(horizontal = 11.4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        ZText(label, 14.sp, color = color)
        if (count > 0) ZText(count.toString(), 12.5.sp, color = color)
    }
}

@Composable
private fun FolderRow(icon: ImageVector, label: String, count: Int, cut: Dp = 0.dp, onClick: () -> Unit) {
    // [cut] trims the bottom without moving the label: the chats sit closer than the folders do.
    Row(
        Modifier.fillMaxWidth().height(54.dp - cut).clickable(onClick = onClick).padding(top = cut),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.width(72.dp), contentAlignment = Alignment.Center) { RowGlyph(icon) }
        ZText(label, 16.sp, color = zero.secondary, modifier = Modifier.weight(1f))
        if (count > 0) ZText(count.toString(), 12.sp, color = zero.secondary, modifier = Modifier.padding(end = 24.dp))
    }
}

@Composable
internal fun ChatRowItem(chat: HomeChat, selected: Boolean, onLongClick: () -> Unit, onClick: () -> Unit) {
    val context = LocalContext.current
    val haptics = zeroHaptics()
    Row(
        Modifier.fillMaxWidth().height(76.dp)
            .background(if (selected) zero.field else Color.Transparent)
            .combinedClickable(onLongClick = { haptics.perform(HapticPattern.Pop); onLongClick() }, onClick = onClick)
            .padding(start = 12.dp, end = 16.5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box {
            ZeroAvatar(chat.name, chat.avatar, chat.contactId, 48.dp)
            if (selected) {
                Icon(
                    Icons.Rounded.Check, "Selected", tint = zero.onAccent,
                    modifier = Modifier.align(Alignment.BottomEnd).size(20.dp).clip(CircleShape).background(zero.accent).padding(2.dp),
                )
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                ZText(chat.name, 16.sp, modifier = Modifier.weight(1f))
                if (chat.time > 0) {
                    ZText(listTime(context, chat.time), 12.sp, color = if (chat.unread > 0) zero.accent else zero.secondary, modifier = Modifier.padding(start = 8.dp))
                }
            }
            Row(Modifier.height(22.dp), verticalAlignment = Alignment.CenterVertically) {
                PreviewLine(chat, Modifier.weight(1f))
                if (chat.muted) Icon(ZeroIcons.Muted, "Muted", tint = zero.secondary, modifier = Modifier.padding(start = 6.dp))
                if (chat.pinned) Icon(ZeroIcons.Pin, "Pinned", tint = zero.secondary, modifier = Modifier.padding(start = 6.5.dp))
                if (chat.unread > 0) Badge(chat.unread, Modifier.padding(start = 8.dp))
            }
        }
    }
}

@Composable
private fun PreviewLine(chat: HomeChat, modifier: Modifier) {
    val last = chat.last
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        when {
            chat.typing -> ZText("typing…", 14.sp, color = zero.accent)
            chat.draft.isNotBlank() -> {
                ZText("Draft: ", 14.sp, color = zero.accent)
                ZText(chat.draft.replace('\n', ' '), 14.sp, color = zero.secondary)
            }

            last == null -> ZText("Tap to say hi", 14.sp, color = zero.secondary)
            else -> {
                last.delivery?.let {
                    Icon(
                        when (it) {
                            Delivery.PENDING -> Icons.Outlined.Schedule
                            Delivery.SENT -> ZeroIcons.Tick
                            Delivery.READ -> ZeroIcons.DoubleTick
                        },
                        it.name.lowercase(), tint = zero.secondary,
                        modifier = Modifier.padding(end = 5.dp).then(if (it == Delivery.PENDING) Modifier.size(13.dp) else Modifier),
                    )
                }
                val kind = if (last.image != null) Icons.Outlined.Image else if (last.file != null) Icons.Outlined.Description else null
                if (kind != null) Icon(kind, null, tint = zero.secondary, modifier = Modifier.padding(end = 3.dp).size(15.dp))
                ZText(last.summary.replace('\n', ' '), 14.sp, color = zero.secondary)
            }
        }
    }
}

@Composable
private fun FoundRow(message: FoundMessage, onClick: () -> Unit) {
    val context = LocalContext.current
    Column(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 11.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Row {
            ZText(message.name, 16.sp, modifier = Modifier.weight(1f))
            ZText(listTime(context, message.time), 12.sp, color = zero.secondary)
        }
        ZText(message.text, 14.sp, color = zero.secondary, maxLines = 2)
    }
}

@Composable
private fun Badge(count: Int, modifier: Modifier = Modifier) {
    Box(
        modifier.defaultMinSize(minWidth = 20.dp).height(20.dp).clip(CircleShape).background(zero.accent).padding(horizontal = 6.dp),
        contentAlignment = Alignment.Center,
    ) { ZText(count.toString(), 11.5.sp, color = zero.onAccent) }
}

@Composable
private fun AskButton(name: String, collapsed: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.padding(end = 24.dp).height(40.dp).shadow(3.dp, RoundedCornerShape(12.dp)).background(zero.incoming)
            .clickable(onClick = onClick).animateContentSize().padding(horizontal = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PetalRing(22)
        AnimatedVisibility(!collapsed) { ZText("Ask $name", 15.sp, modifier = Modifier.padding(start = 9.dp)) }
    }
}

@Composable
private fun NewChatButton(onClick: () -> Unit) {
    val haptics = zeroHaptics()
    Box(
        Modifier.padding(end = 16.dp).size(56.dp).clip(RoundedCornerShape(16.dp)).background(zero.accent)
            .clickable { haptics.perform(HapticPattern.Pop); onClick() },
        contentAlignment = Alignment.Center,
    ) { Icon(ZeroIcons.NewChat, "New chat", tint = zero.onAccent, modifier = Modifier.size(24.dp)) }
}

private class Petal(val x: Float, val y: Float, val tilt: Float, val from: Color, val to: Color)

/** Seven petals, pink at the top and blue at the bottom. Positions are fractions of the ring's size. */
private val PETALS = listOf(
    Petal(0.50f, 0.15f, 57f, Color(0xFFE66BFF), Color(0xFFD24BFF)),
    Petal(0.77f, 0.28f, 108f, Color(0xFFE64BF5), Color(0xFFA95BFF)),
    Petal(0.84f, 0.58f, 160f, Color(0xFFC04BF0), Color(0xFF5B48F5)),
    Petal(0.65f, 0.83f, 31f, Color(0xFF5F48FA), Color(0xFF7058FF)),
    Petal(0.34f, 0.83f, 83f, Color(0xFF6A48FF), Color(0xFF7E5CFF)),
    Petal(0.15f, 0.58f, 134f, Color(0xFFAC6CFF), Color(0xFF7355FF)),
    Petal(0.22f, 0.28f, 6f, Color(0xFFC95CFF), Color(0xFFD873FF)),
)

@Composable
internal fun PetalRing(sizeDp: Int) = Canvas(Modifier.size(sizeDp.dp)) {
    val petal = Size(size.width * 0.335f, size.width * 0.215f)
    PETALS.forEach { p ->
        val center = Offset(size.width * p.x, size.height * p.y)
        rotate(p.tilt, center) {
            val corner = Offset(center.x - petal.width / 2, center.y - petal.height / 2)
            // Undo the tilt for the colours, so every petal is lit from above.
            val turn = Math.toRadians(p.tilt.toDouble())
            val up = Offset(kotlin.math.sin(turn).toFloat(), kotlin.math.cos(turn).toFloat()) * (petal.width / 2)
            drawOval(Brush.linearGradient(listOf(p.from, p.to), center - up, center + up), corner, petal)
        }
    }
}

@Composable
private fun BottomBar(selected: HomeTab, unread: Int, updates: Boolean, onSelect: (HomeTab) -> Unit) {
    Column(Modifier.background(zero.background)) {
        HorizontalDivider(thickness = 1.dp, color = zero.divider.copy(alpha = 0.5f))
        Row(Modifier.fillMaxWidth().navigationBarsPadding().height(80.dp)) {
            HomeTab.entries.forEach { tab ->
                val active = tab == selected
                Column(
                    Modifier.weight(1f).height(80.dp)
                        .clickable(remember { MutableInteractionSource() }, indication = null) { onSelect(tab) }
                        .semantics { contentDescription = tab.label }
                        .padding(top = 12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Box(
                            Modifier.width(64.dp).height(32.dp).clip(CircleShape)
                                .background(if (active) zero.selected else Color.Transparent),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                if (active) tab.selectedIcon else tab.icon, null,
                                tint = if (active) zero.onSelected else zero.text,
                            )
                        }
                        if (tab == HomeTab.UPDATES && updates) {
                            Box(Modifier.offset(14.dp, (-9).dp).size(12.dp).clip(CircleShape).background(zero.accent))
                        }
                        if (tab == HomeTab.CHATS && unread > 0) {
                            Box(
                                Modifier.offset(11.dp, (-8).dp).defaultMinSize(minWidth = 16.dp).height(16.dp).clip(CircleShape)
                                    .background(zero.accent).padding(horizontal = 4.dp),
                                contentAlignment = Alignment.Center,
                            ) { ZText(unread.toString(), 10.sp, color = zero.onAccent) }
                        }
                    }
                    ZText(
                        tab.label, 13.sp, weight = if (active) FontWeight.Medium else FontWeight.Normal,
                        modifier = Modifier.padding(top = 6.dp),
                    )
                }
            }
        }
    }
}
