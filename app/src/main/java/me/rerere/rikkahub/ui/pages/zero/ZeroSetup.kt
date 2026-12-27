package me.rerere.rikkahub.ui.pages.zero

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import me.rerere.ai.provider.Model
import me.rerere.ai.provider.ModelAbility
import me.rerere.ai.provider.ModelType
import me.rerere.ai.provider.OpenAICompatibilityMode
import me.rerere.ai.provider.ProviderManager
import me.rerere.ai.provider.ProviderSetting
import me.rerere.rikkahub.R
import me.rerere.rikkahub.data.ai.models.ModelMetadataResolver
import me.rerere.rikkahub.data.datastore.SettingsStore
import me.rerere.rikkahub.ui.context.LocalNavController
import me.rerere.rikkahub.Screen
import org.koin.androidx.compose.koinViewModel
import kotlin.uuid.Uuid

private val DEEPSEEK_ID = Uuid.parse("448c27de-c5e0-4434-8efa-932d0613dd9b")
internal const val DEEPSEEK_URL = "https://api.deepseek.com"
internal const val DEEPSEEK_MODEL = "deepseek-v4-flash"
private const val ONE_MILLION = 1_000_000

data class SetupForm(val name: String, val key: String, val url: String, val model: String)

class ZeroSetupVM(
    private val settingsStore: SettingsStore,
    private val providers: ProviderManager,
    private val metadata: ModelMetadataResolver,
) : ViewModel() {
    var busy by mutableStateOf(false)
        private set
    var error by mutableStateOf<String?>(null)
        private set

    fun save(form: SetupForm, done: () -> Unit) {
        if (busy) return
        busy = true
        error = null
        viewModelScope.launch {
            try {
                val provider = deepSeekProvider(form)
                val listed = withContext(Dispatchers.IO) {
                    withTimeoutOrNull(12_000) { runCatching { providers.getProviderByType(provider).listModels(provider) } }
                }
                val failure = listed?.exceptionOrNull()
                if (failure != null && isRejectedKey(failure.message.orEmpty())) {
                    error = "DeepSeek didn't accept this key. Check it and try again."
                    return@launch
                }
                val models = setupModels(listed?.getOrNull().orEmpty(), form.model) { metadata.applyToModel(it, providerHint = provider) }
                val chat = models.first { it.modelId == form.model }
                settingsStore.update { current ->
                    current.copy(
                        setupCompleted = true,
                        providers = listOf(provider.copyProvider(models = models)) + current.providers.filterNot { it.id == provider.id },
                        chatModelId = chat.id,
                        titleModelId = chat.id,
                        summarizerModelId = chat.id,
                        displaySetting = current.displaySetting.copy(userNickname = form.name.ifBlank { current.displaySetting.userNickname }),
                    )
                }
                done()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                error = e.message ?: "Couldn't save. Try again."
            } finally {
                busy = false
            }
        }
    }
}

internal fun isRejectedKey(message: String) =
    Regex("\\b40[13]\\b|authentication|invalid.{0,12}key", RegexOption.IGNORE_CASE).containsMatchIn(message)

internal fun deepSeekProvider(form: SetupForm) = ProviderSetting.OpenAI(
    id = DEEPSEEK_ID,
    name = "DeepSeek",
    baseUrl = form.url.trim().trimEnd('/').ifBlank { DEEPSEEK_URL },
    apiKey = form.key.trim(),
    reasoningContentReplayMode = OpenAICompatibilityMode.ENABLED,
)

/** What the account offers plus the chosen model, which gets DeepSeek's 1M window when nothing better is known. */
internal fun setupModels(listed: List<Model>, chosen: String, resolve: (Model) -> Model): List<Model> {
    val ids = listed.map { it.modelId }
    val missing = listOf(chosen, "deepseek-v4-flash", "deepseek-v4-pro").distinct()
        .filter { it !in ids && (listed.isEmpty() || it == chosen) }
        .map { Model(modelId = it, displayName = it, type = ModelType.CHAT, abilities = listOf(ModelAbility.TOOL, ModelAbility.REASONING)) }
    return (listed + missing).map(resolve).map { model ->
        if (model.modelId.startsWith("deepseek-v4") && model.contextWindowTokens == null) model.copy(contextWindowTokens = ONE_MILLION) else model
    }.sortedByDescending { it.modelId == chosen }
}

@Composable
fun ZeroSetupPage(onOtherProviders: () -> Unit, vm: ZeroSetupVM = koinViewModel()) {
    val nav = LocalNavController.current
    val links = LocalUriHandler.current
    fun home() = nav.navigate(Screen.Home) { popUpTo(0) { inclusive = true } }
    val notifications = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { home() }
    ZeroSetupScreen(
        vm.busy, vm.error, onOtherProviders,
        onGetKey = { runCatching { links.openUri("https://platform.deepseek.com/api_keys") } },
    ) { form ->
        vm.save(form) {
            if (Build.VERSION.SDK_INT >= 33) notifications.launch(Manifest.permission.POST_NOTIFICATIONS) else home()
        }
    }
}

@Composable
internal fun ZeroSetupScreen(
    busy: Boolean, error: String?, onOtherProviders: () -> Unit, onGetKey: () -> Unit, onSave: (SetupForm) -> Unit,
) {
    var name by rememberSaveable { mutableStateOf("") }
    var key by remember { mutableStateOf("") }
    var url by rememberSaveable { mutableStateOf(DEEPSEEK_URL) }
    var model by rememberSaveable { mutableStateOf(DEEPSEEK_MODEL) }
    var advanced by rememberSaveable { mutableStateOf(false) }
    val ready = key.isNotBlank() && model.isNotBlank() && !busy
    Column(
        Modifier.fillMaxSize().background(zero.background).statusBarsPadding().navigationBarsPadding().imePadding()
            .verticalScroll(rememberScrollState()).padding(horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Image(
            painterResource(R.drawable.zero_mark), null, colorFilter = ColorFilter.tint(zero.text),
            modifier = Modifier.padding(top = 56.dp).size(104.dp),
        )
        ZText("Welcome to ZeroChat", 26.sp, weight = FontWeight.Medium, modifier = Modifier.padding(top = 8.dp))
        BasicNote("Add your DeepSeek API key to start texting. It's stored encrypted on this phone and only used to talk to DeepSeek.")
        ZeroInput(name, { name = it }, "Your name (optional)", Modifier.padding(top = 10.dp))
        SecretInput(key, { key = it }, "DeepSeek API key")
        if (advanced) {
            ZeroInput(url, { url = it }, "Address")
            ZeroInput(model, { model = it.trim() }, "Model")
        }
        if (error != null) ZText(error, 14.sp, color = zero.danger, maxLines = 4)
        Box(
            Modifier.padding(top = 6.dp).fillMaxWidth().height(48.dp).clip(CircleShape)
                .background(if (ready || busy) zero.accent else zero.field)
                .clickable(ready) { onSave(SetupForm(name.trim(), key, url, model)) },
            contentAlignment = Alignment.Center,
        ) {
            if (busy) CircularProgressIndicator(Modifier.size(22.dp), color = zero.onAccent, strokeWidth = 2.dp)
            else ZText("Start chatting", 15.sp, color = if (ready) zero.onAccent else zero.secondary, weight = FontWeight.Medium)
        }
        TextAction("Get a key from DeepSeek", onClick = onGetKey)
        TextAction(if (advanced) "Hide address and model" else "Change address or model") { advanced = !advanced }
        TextAction("Use another provider", zero.secondary, onOtherProviders)
    }
}

@Composable
private fun BasicNote(text: String) = androidx.compose.material3.Text(
    text, style = zeroStyle(15.sp, zero.secondary).copy(textAlign = TextAlign.Center, lineHeight = 21.sp),
)

@Composable
private fun SecretInput(value: String, onChange: (String) -> Unit, hint: String) = Box(
    Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(zero.field).padding(horizontal = 16.dp, vertical = 15.dp),
) {
    BasicTextField(
        value, onChange, Modifier.fillMaxWidth(), textStyle = zeroStyle(16.sp, zero.text), singleLine = true,
        cursorBrush = SolidColor(zero.accent), visualTransformation = PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, keyboardType = KeyboardType.Password),
    ) { field ->
        if (value.isEmpty()) ZText(hint, 16.sp, color = zero.secondary)
        field()
    }
}
