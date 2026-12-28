package me.rerere.rikkahub.ui.pages.zero

import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.clickable
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.PersonAdd
import androidx.compose.material3.HorizontalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.net.toUri
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import me.rerere.rikkahub.Screen
import me.rerere.rikkahub.service.zero.StarredMessage
import me.rerere.rikkahub.ui.context.LocalNavController
import me.rerere.rikkahub.utils.navigateToChatPage
import me.rerere.rikkahub.utils.openAttachmentUri
import org.koin.androidx.compose.koinViewModel
import kotlin.uuid.Uuid

/** Picks who to write to; shared text and files travel along. [text] is base64, as chat routes expect. */
@Composable
fun ZeroNewChatPage(text: String?, files: List<String>, vm: ZeroHomeVM = koinViewModel()) {
    val nav = LocalNavController.current
    val state by vm.state.collectAsStateWithLifecycle()
    var naming by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf<HomeChat?>(null) }
    ChatListPage(
        if (text == null && files.isEmpty()) "Select contact" else "Send to…",
        state.chats.filterNot { it.locked }.sortedBy { it.name.lowercase() }, "", { nav.popBackStack() },
        onLongClick = { deleting = it },
        header = { ZeroRow("New contact", "Create a new character", icon = { RowGlyph(Icons.Outlined.PersonAdd) }) { naming = true } },
    ) { nav.openChat(vm, it, text, files) }
    deleting?.let { chat ->
        DeleteContactsDialog(listOf(chat), state.chats.size, { deleting = null }, { vm.deleteContacts(listOf(chat)) }) { vm.deleteChats(listOf(chat)) }
    }
    if (naming) {
        TextDialog("New contact", "", "Name", "Create", { naming = false }) { name ->
            if (name.isNotBlank()) vm.addContact(name) { nav.navigate(Screen.AssistantDetail(it)) }
        }
    }
}

@Composable
fun ZeroStarredPage(vm: ZeroHomeVM = koinViewModel()) {
    val nav = LocalNavController.current
    val context = LocalContext.current
    val state by vm.state.collectAsStateWithLifecycle()
    var removing by remember { mutableStateOf<StarredMessage?>(null) }
    Column(Modifier.fillMaxSize().background(zero.background)) {
        ZeroTopBar("Starred messages", { nav.popBackStack() })
        if (state.loaded && state.starred.isEmpty()) EmptyNote("Hold a message and tap the star to find it here later")
        LazyColumn {
            items(state.starred.sortedByDescending { it.time }, key = { it.key }) { message ->
                Column(
                    Modifier.fillMaxWidth().combinedClickable(
                        onLongClick = { removing = message },
                        onClick = {
                            vm.openFound(FoundMessage(message.conversationId, message.sender, message.text, message.time)) { navigateToChatPage(nav, it) }
                        },
                    ).padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Row {
                        ZText(message.sender, 14.sp, color = zero.secondary, modifier = Modifier.weight(1f))
                        ZText(listTime(context, message.time), 12.sp, color = zero.secondary)
                    }
                    ZText(message.text, 16.sp, maxLines = 8)
                }
                HorizontalDivider(color = zero.divider)
            }
        }
    }
    removing?.let { message ->
        ConfirmDialog("Unstar this message?", null, "Unstar", danger = false, onDismiss = { removing = null }) { vm.unstar(message) }
    }
}

@Composable
fun ZeroPastChatsPage(contactId: String, vm: ZeroHomeVM = koinViewModel()) {
    val nav = LocalNavController.current
    val context = LocalContext.current
    val chats by remember(contactId) { vm.pastChats(contactId) }.collectAsStateWithLifecycle(emptyList())
    var deleting by remember { mutableStateOf<PastChat?>(null) }
    Column(Modifier.fillMaxSize().background(zero.background)) {
        ZeroTopBar("Past chats", { nav.popBackStack() })
        LazyColumn {
            items(chats, key = { it.id }) { chat ->
                Row(
                    Modifier.fillMaxWidth()
                        .combinedClickable(onLongClick = { deleting = chat }, onClick = { vm.open(contactId, chat.id) { navigateToChatPage(nav, it) } })
                        .padding(horizontal = 16.dp, vertical = 18.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ZText(chat.title, 16.sp, modifier = Modifier.weight(1f))
                    ZText(if (chat.current) "Current" else listTime(context, chat.time), 12.sp, color = if (chat.current) zero.accent else zero.secondary)
                }
            }
        }
    }
    deleting?.let { chat ->
        ConfirmDialog("Delete this chat?", chat.title, "Delete", onDismiss = { deleting = null }) { vm.deletePast(chat.id) }
    }
}

@Composable
fun ZeroMediaPage(conversationId: String, vm: ZeroHomeVM = koinViewModel()) {
    val nav = LocalNavController.current
    val context = LocalContext.current
    val links = LocalUriHandler.current
    var tab by rememberSaveable { mutableIntStateOf(0) }
    val bubbles by produceState(emptyList<ChatBubble>(), conversationId) { value = vm.media(conversationId).asReversed() }
    Column(Modifier.fillMaxSize().background(zero.background)) {
        ZeroTopBar("Media, links and docs", { nav.popBackStack() })
        Row(Modifier.fillMaxWidth()) {
            listOf("Media", "Docs", "Links").forEachIndexed { index, label ->
                Box(Modifier.weight(1f).clickable { tab = index }.padding(vertical = 14.dp), contentAlignment = Alignment.Center) {
                    ZText(label, 14.sp, color = if (tab == index) zero.accent else zero.secondary)
                }
            }
        }
        HorizontalDivider(color = zero.divider)
        when (tab) {
            0 -> {
                val images = bubbles.mapNotNull { it.image }
                if (images.isEmpty()) EmptyNote("No media") else LazyVerticalGrid(GridCells.Fixed(3)) {
                    items(images) { url ->
                        AsyncImage(
                            url, null, contentScale = ContentScale.Crop,
                            modifier = Modifier.padding(1.dp).aspectRatio(1f).background(zero.field)
                                .clickable { context.openAttachmentUri(url.toUri(), "image/*") },
                        )
                    }
                }
            }

            1 -> {
                val docs = bubbles.mapNotNull { it.file }
                if (docs.isEmpty()) EmptyNote("No docs") else LazyColumn {
                    items(docs) { doc ->
                        ZeroRow(doc.name, doc.mime, icon = { RowGlyph(Icons.Outlined.Description) }) { context.openAttachmentUri(doc.url.toUri(), doc.mime) }
                    }
                }
            }

            else -> {
                val found = remember(bubbles) { bubbles.flatMap { WEB_LINK.findAll(it.text).map { link -> link.value } }.distinct() }
                if (found.isEmpty()) EmptyNote("No links") else LazyColumn {
                    items(found) { link ->
                        ZeroRow(link.toUri().host ?: link, link, icon = { RowGlyph(Icons.Outlined.Link) }) { runCatching { links.openUri(link) } }
                    }
                }
            }
        }
    }
}
