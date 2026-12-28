package me.rerere.ai.provider.providers

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.runBlocking
import me.rerere.ai.provider.ImageGenerationParams
import me.rerere.ai.provider.Model
import me.rerere.ai.provider.ProviderSetting
import me.rerere.common.platform.PlatformHttpClient
import me.rerere.common.platform.PlatformHttpRequest
import me.rerere.common.platform.PlatformHttpResponse
import me.rerere.common.platform.PlatformMediaEncoder
import me.rerere.common.platform.PlatformServerEvent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class OpenAIImageTest {
    private class Server(val answer: (PlatformHttpRequest) -> Pair<Int, String>) : PlatformHttpClient {
        val seen = mutableListOf<PlatformHttpRequest>()
        override suspend fun execute(request: PlatformHttpRequest): PlatformHttpResponse {
            seen += request
            val (code, body) = answer(request)
            return PlatformHttpResponse(code, body = body.encodeToByteArray())
        }

        override fun streamEvents(request: PlatformHttpRequest): Flow<PlatformServerEvent> = emptyFlow()
    }

    private val media = object : PlatformMediaEncoder {
        override fun encodeImage(url: String, withPrefix: Boolean) = Result.success(url)
        override fun encodeVideo(url: String, withPrefix: Boolean) = Result.success(url)
        override fun encodeAudio(url: String, withPrefix: Boolean) = Result.success(url)
    }

    private suspend fun draw(server: Server) = OpenAIProvider(server, media).generateImage(
        ProviderSetting.OpenAI(baseUrl = "https://ai.example/v1", apiKey = "sk-x"),
        ImageGenerationParams(model = Model(modelId = "painter"), prompt = "a desk"),
    ).items.single().data

    @Test
    fun linksAreDownloadedWithoutTheKey() = runBlocking<Unit> {
        val server = Server { 200 to if (it.method == "POST") """{"data":[{"url":"https://files.example/a.png"}]}""" else "PIC" }
        assertEquals("UElD", draw(server))
        assertTrue(server.seen.last().headers.keys.none { it.equals("Authorization", true) })
    }

    @Test
    fun refusedOptionsAreLeftOut() = runBlocking<Unit> {
        val server = Server {
            if ("response_format" in it.body!!.decodeToString()) 400 to """{"error":{"message":"Unknown parameter"}}"""
            else 200 to """{"data":[{"b64_json":"UElD"}]}"""
        }
        assertEquals("UElD", draw(server))
        assertTrue("size" !in server.seen.last().body!!.decodeToString())
    }

    @Test
    fun modelsThatDrawInChatWork() = runBlocking<Unit> {
        listOf(
            """{"content":"here","images":[{"image_url":{"url":"data:image/png;base64,UElD"}}]}""",
            """{"content":"![pic](data:image/png;base64,UElD)"}""",
        ).forEach { message ->
            val server = Server { if (it.url.endsWith("chat/completions")) 200 to """{"choices":[{"message":$message}]}""" else 404 to "nope" }
            assertEquals("UElD", draw(server))
        }
    }

    @Test
    fun realProblemsAreReportedAsTheyAre() = runBlocking<Unit> {
        val broke = Server { 402 to "no credit" }
        assertEquals("Failed to generate image: 402 no credit", runCatching { draw(broke) }.exceptionOrNull()?.message)
        assertEquals(1, broke.seen.size)
        assertEquals("Failed to generate image: 404 nope", runCatching { draw(Server { 404 to "nope" }) }.exceptionOrNull()?.message)
    }
}
