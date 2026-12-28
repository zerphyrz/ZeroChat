package me.rerere.rikkahub.service.zero

import android.content.Context
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import me.rerere.ai.provider.ImageGenerationParams
import me.rerere.ai.provider.ProviderManager
import me.rerere.ai.ui.ImageAspectRatio
import me.rerere.common.platform.PlatformHttpClient
import me.rerere.common.platform.PlatformHttpRequest
import me.rerere.rikkahub.data.datastore.SecretKeyManager
import me.rerere.rikkahub.data.datastore.SettingsStore
import me.rerere.rikkahub.data.datastore.findModelById
import me.rerere.rikkahub.data.datastore.findProvider
import java.io.File
import java.security.MessageDigest
import kotlin.io.encoding.Base64
import kotlin.uuid.Uuid

@Serializable
enum class PhotoSource(val label: String) {
    OFF("Off"),
    FREE("Free, slow (AI Horde, no key)"),
    POLLINATIONS("Fast (Pollinations, free key)"),
    PERCHANCE("Perchance (free, you press generate)"),
    OWN_MODEL("My own image model"),
}

/** Tells the contact how to send a photo. [look] is what the user said the contact looks like. */
internal fun photoPrompt(look: String?): String = """
    <photos>
    You can send photos of yourself or of what you're doing. Write a line with only [pic: description]. The app turns it into a photo and sends it.
    - Send one when they ask for a pic. Now and then send one unasked when it fits. One per reply. Text around it like a person would, and don't describe the photo in your texts.
    - The description goes to an image generator that knows nothing about you. In English, 50 to 100 words, on one line: the kind of photo (selfie at arm's length, blurry snapshot, picture of a desk), then how you look (adult age, hair, face, build, style), then clothes, what you're doing, the place and the light. Fit it to what you two are talking about.
    - Look the same in every photo. Reuse the appearance from your earlier [pic: ...] lines.${look?.let { "\n    - This is how you look. Put every detail of it in each photo of you, only the clothes may change with the moment: $it" }.orEmpty()}
    - Keep the wording plain and innocent, since a filter reads it: say what they wear, and leave out bodies, skin, beds and sleepwear. For "just woke up", write messy hair, an oversized hoodie and morning light.
    - Everyone in it is an adult, clothed, and invented. Never put names, or anything private about the person you're texting, in the description.
    - Their own photos arrive as pictures, never as [pic: ...] lines.
    </photos>
""".trimIndent()

private val PIC = Regex("""\[pic:\s*([^]\n]{3,1200})]""", RegexOption.IGNORE_CASE)

/** Puts every photo line on a line of its own, wherever the model wrote it. */
internal fun isolatePhotos(text: String): String = PIC.replace(text) { "\n${it.value}\n" }

/** The description when [line] is a photo. */
internal fun photoIn(line: String): String? = PIC.matchEntire(line.trim())?.groupValues?.get(1)?.trim()

/** Every photo description in a message. */
internal fun photosIn(text: String): List<String> = PIC.findAll(text).map { it.groupValues[1].trim() }.toList()

/** What a photo that isn't there yet shows in its bubble. */
data class PhotoState(val loading: Boolean, val note: String? = null)

/** Where contact photos live. Plain files, so a bubble can name its photo before it exists. */
object PhotoFiles {
    @Volatile
    var directory: File = File("contact_photos")

    /** Changes whenever a photo starts, arrives or fails. */
    internal val mutableStates = MutableStateFlow<Map<String, PhotoState>>(emptyMap())
    val states: StateFlow<Map<String, PhotoState>> = mutableStates.asStateFlow()

    fun of(message: Uuid, description: String): File {
        val hash = MessageDigest.getInstance("SHA-256").digest("$message|$description".toByteArray())
        return File(directory, hash.take(12).joinToString("") { "%02x".format(it) } + ".img")
    }
}

/** Creates the photos contacts send. */
class ContactPhotos(
    context: Context,
    private val scope: CoroutineScope,
    private val settingsStore: SettingsStore,
    private val store: ZeroChatStore,
    private val providers: ProviderManager,
    private val client: PlatformHttpClient,
    private val secrets: SecretKeyManager,
) {
    private val horde = HordePhotos(client, key = { secrets.getPhotoKey(PhotoSource.FREE.name) })

    init {
        PhotoFiles.directory = File(context.filesDir, "contact_photos")
    }

    /** @param again true when the user tapped a photo that failed or was never made. Nothing is sent while photos are off. */
    fun request(file: File, description: String, again: Boolean = false) {
        val source = store.state.value.photoSource
        if (file.exists() || source == PhotoSource.OFF || source == PhotoSource.PERCHANCE) return
        val states = PhotoFiles.mutableStates
        synchronized(this) {
            val state = states.value[file.name]
            if (state != null && (state.loading || !again)) return
            states.update { it + (file.name to PhotoState(loading = true)) }
        }
        scope.launch(Dispatchers.IO) {
            try {
                val bytes = when (source) {
                    PhotoSource.OWN_MODEL -> ownModel(description)
                    PhotoSource.POLLINATIONS -> PollinationsPhotos(client).create(
                        secrets.getPhotoKey(source.name) ?: error("Add your free Pollinations key in Settings, Photos from contacts"),
                        description,
                    )
                    else -> horde.create(description) { note -> states.update { it + (file.name to PhotoState(true, note)) } }
                }
                file.parentFile?.mkdirs()
                val partial = File(file.path + ".tmp")
                partial.writeBytes(bytes)
                check(partial.renameTo(file)) { "Couldn't save the photo" }
                states.update { it - file.name }
            } catch (e: Throwable) {
                states.update { it + (file.name to PhotoState(loading = false, note = e.message?.take(140))) }
                if (e is CancellationException) throw e
                android.util.Log.w("ContactPhotos", "No photo: ${e.message}")
            }
        }
    }

    fun setKey(source: PhotoSource, key: String) = secrets.setPhotoKey(source.name, key)

    /** Puts a picture the user made themselves in the place of the photo. */
    fun save(file: File, image: String, done: (Boolean) -> Unit) {
        scope.launch(Dispatchers.IO) {
            val saved = runCatching {
                val bytes = if (image.startsWith("data:image/")) Base64.Mime.decode(image.substringAfter("base64,")) else client.download(image)
                check(isPicture(bytes)) { "Not a picture" }
                file.parentFile?.mkdirs()
                file.writeBytes(bytes)
                PhotoFiles.mutableStates.update { it + (file.name to PhotoState(loading = false)) }
            }.isSuccess
            withContext(Dispatchers.Main) { done(saved) }
        }
    }

    fun remove(files: List<File>) {
        if (files.isNotEmpty()) scope.launch(Dispatchers.IO) { files.forEach { it.delete() } }
    }

    private suspend fun ownModel(description: String): ByteArray {
        val settings = settingsStore.settingsFlow.value
        val model = settings.findModelById(settings.imageGenerationModelId) ?: error("No image model selected")
        val provider = model.findProvider(settings.providers) ?: error("The image model has no provider")
        val item = providers.getProviderByType(provider).generateImage(
            provider,
            ImageGenerationParams(
                model = model, prompt = description, aspectRatio = ImageAspectRatio.PORTRAIT,
                customHeaders = model.customHeaders, customBody = model.customBodies,
            ),
        ).items.firstOrNull() ?: error("The image model sent nothing")
        return when {
            item.data.startsWith("http") -> client.download(item.data)
            item.data.startsWith("file:") -> File(java.net.URI(item.data)).readBytes()
            else -> Base64.Mime.decode(item.data.substringAfter("base64,"))
        }
    }
}

internal fun isPicture(bytes: ByteArray): Boolean {
    val head = bytes.take(12).toByteArray().toString(Charsets.ISO_8859_1)
    return head.startsWith("\u00ff\u00d8\u00ff") || head.startsWith("\u0089PNG") || (head.startsWith("RIFF") && head.endsWith("WEBP"))
}

internal suspend fun PlatformHttpClient.download(url: String): ByteArray {
    val response = execute(PlatformHttpRequest(method = "GET", url = url))
    check(response.statusCode in 200..299 && response.body.isNotEmpty()) { "Download failed: ${response.statusCode}" }
    return response.body
}
