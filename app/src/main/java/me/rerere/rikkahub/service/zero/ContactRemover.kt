package me.rerere.rikkahub.service.zero

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import me.rerere.ai.ui.UIMessagePart
import me.rerere.rikkahub.data.datastore.DEFAULT_ASSISTANTS
import me.rerere.rikkahub.data.datastore.Settings
import me.rerere.rikkahub.data.datastore.SettingsStore
import me.rerere.rikkahub.data.model.Avatar
import me.rerere.rikkahub.data.model.Conversation
import me.rerere.rikkahub.data.repository.AppStorageRepository
import me.rerere.rikkahub.data.repository.ConversationRepository
import me.rerere.rikkahub.data.repository.MemoryRepository
import me.rerere.rikkahub.service.ChatService
import java.io.File
import kotlin.uuid.Uuid

/** Deletes contacts with everything that belongs to them. Outlives the screen it was started from. */
class ContactRemover(
    private val scope: CoroutineScope,
    private val settingsStore: SettingsStore,
    private val conversations: ConversationRepository,
    private val chatService: ChatService,
    private val memories: MemoryRepository,
    private val storage: AppStorageRepository,
    private val store: ZeroChatStore,
    private val photos: ContactPhotos,
) {
    fun remove(contacts: Set<Uuid>) {
        scope.launch(Dispatchers.IO) {
            val gone = settingsStore.settingsFlow.first { !it.init }.assistants.filter { it.id in contacts }
            settingsStore.update { it.withoutContacts(contacts) }
            val chats = conversations.getConversationHeads().first().filter { it.assistantId in contacts }
            store.update { it.without(contacts.strings(), chats.map { chat -> chat.id }.strings()) }
            chats.forEach { chat ->
                conversations.getConversationById(chat.id)?.let { photos.remove(it.contactPhotos()) }
                chatService.deleteConversation(chat)
            }
            contacts.forEach { memories.deleteMemoriesOfAssistant(it.toString()) }
            storage.deleteFilesIfUnreferenced(gone.flatMap { listOfNotNull((it.avatar as? Avatar.Image)?.url, it.background) })
        }
    }

    private fun Iterable<Uuid>.strings() = mapTo(mutableSetOf()) { it.toString() }
}

/** The app always needs someone to talk to, so deleting everyone brings back the contact it came with. */
internal fun Settings.withoutContacts(contacts: Set<Uuid>): Settings {
    val kept = assistants.filterNot { it.id in contacts }.ifEmpty { DEFAULT_ASSISTANTS }
    return copy(assistants = kept, assistantId = if (kept.any { it.id == assistantId }) assistantId else kept.first().id)
}

internal fun Conversation.contactPhotos(): List<File> = messageNodes.flatMap { it.messages }.flatMap { message ->
    message.parts.filterIsInstance<UIMessagePart.Text>().flatMap { photosIn(it.text) }.map { PhotoFiles.of(message.id, it) }
}
