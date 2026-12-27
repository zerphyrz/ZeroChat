package me.rerere.rikkahub.service.zero

import me.rerere.ai.provider.Modality
import me.rerere.ai.provider.Model
import me.rerere.ai.provider.ProviderSetting
import me.rerere.ai.ui.UIMessage
import me.rerere.ai.ui.UIMessagePart
import me.rerere.rikkahub.data.datastore.Settings
import me.rerere.rikkahub.data.datastore.findProvider
import org.junit.Assert.assertEquals
import org.junit.Test

class PhotoModelTest {
    private val text = Model(modelId = "deepseek-v4-flash")
    private val other = Model(modelId = "some-vl", inputModalities = listOf(Modality.TEXT, Modality.IMAGE))
    private val seeing = Model(modelId = "deepseek-v4.1-flash", inputModalities = listOf(Modality.TEXT, Modality.IMAGE))
    private val photo = listOf(UIMessage.user("look").let { it.copy(parts = it.parts + UIMessagePart.Image("file:///a.jpg")) })

    private fun settings(url: String, vararg models: Model) =
        Settings(providers = listOf(ProviderSetting.OpenAI(baseUrl = url, models = models.toList())))

    @Test
    fun photosGoToASeeingModelOfTheSameProvider() {
        val settings = settings("https://gateway.example/v1", text, other, seeing)
        assertEquals(seeing, settings.modelForPhotos(text, photo).second)
        assertEquals(text, settings.modelForPhotos(text, listOf(UIMessage.user("hi"))).second)
        assertEquals(other, settings.modelForPhotos(other, photo).second)
    }

    @Test
    fun deepSeekGetsItsSeeingModelEvenWhenItIsNotListed() {
        val (settings, model) = settings("https://api.deepseek.com", text).modelForPhotos(text, photo)
        assertEquals("deepseek-flash", model.modelId)
        assertEquals(settings.providers.single().id, model.findProvider(settings.providers)?.id)
    }

    @Test
    fun anUnknownGatewayKeepsItsModel() =
        assertEquals(text, settings("https://gateway.example/v1", text).modelForPhotos(text, photo).second)
}
