package me.rerere.rikkahub.service.zero

import me.rerere.ai.provider.Modality
import me.rerere.ai.provider.Model
import me.rerere.ai.provider.ModelAbility
import me.rerere.ai.provider.ModelType
import me.rerere.ai.provider.ProviderSetting
import me.rerere.ai.ui.UIMessage
import me.rerere.ai.ui.UIMessagePart
import me.rerere.common.http.urlHostOrNull
import me.rerere.rikkahub.data.datastore.Settings
import me.rerere.rikkahub.data.datastore.findProvider
import kotlin.uuid.Uuid

private const val RECENT_MESSAGES = 20
private val DEEPSEEK_VISION = Model(
    modelId = "deepseek-flash",
    displayName = "DeepSeek Flash",
    id = Uuid.parse("5d0c7f5e-2f0b-4c0e-9c53-6a1f0e6f7b11"),
    type = ModelType.CHAT,
    inputModalities = listOf(Modality.TEXT, Modality.IMAGE),
    abilities = listOf(ModelAbility.TOOL, ModelAbility.REASONING),
    contextWindowTokens = 1_048_576,
)

/**
 * Picks who answers. While there is a recent photo in the chat, a text-only [model] hands over to a
 * model of the same provider that can see. Photos never go to a provider the user didn't pick.
 */
internal fun Settings.modelForPhotos(model: Model, messages: List<UIMessage>): Pair<Settings, Model> {
    val unchanged = this to model
    if (Modality.IMAGE in model.inputModalities) return unchanged
    if (messages.takeLast(RECENT_MESSAGES).none { m -> m.parts.any { it is UIMessagePart.Image } }) return unchanged
    val provider = model.findProvider(providers, checkOverwrite = false) ?: return unchanged
    val seeing = provider.models.filter { it.type == ModelType.CHAT && Modality.IMAGE in it.inputModalities }
    val family = model.modelId.substringAfterLast('/').substringBefore('-')
    seeing.minByOrNull { if (it.modelId.contains(family, ignoreCase = true)) 0 else 1 }?.let { return this to it }
    if ((provider as? ProviderSetting.OpenAI)?.baseUrl?.urlHostOrNull() != "api.deepseek.com") return unchanged
    val extended = provider.copyProvider(models = provider.models + DEEPSEEK_VISION)
    return copy(providers = providers.map { if (it.id == provider.id) extended else it }) to DEEPSEEK_VISION
}
