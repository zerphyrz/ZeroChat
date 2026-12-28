package me.rerere.rikkahub.service.zero

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put
import me.rerere.common.http.jsonArrayOrNull
import me.rerere.common.http.jsonObjectOrNull
import me.rerere.common.http.jsonPrimitiveOrNull
import me.rerere.common.platform.PlatformHttpClient
import me.rerere.common.platform.PlatformHttpRequest
import me.rerere.rikkahub.utils.JsonInstant
import kotlin.io.encoding.Base64

/** An OpenAI-style picture API with a free key. https://gen.pollinations.ai/docs */
internal class PollinationsPhotos(private val client: PlatformHttpClient) {
    private class Unavailable : Exception()
    private class Blocked : Exception("Pollinations said no to this one. Ask for a different pic")

    /**
     * Pollinations' optional "sexual" check refuses harmless selfies, so explicit wording is caught here instead.
     * Checks the service itself insists on still run, and a refusal gets one plainer try.
     */
    suspend fun create(key: String, description: String): ByteArray {
        if (EXPLICIT.containsMatchIn(description)) return request(key, plainer(description))
        return try {
            request(key, "$description, fully clothed")
        } catch (_: Blocked) {
            request(key, plainer(description))
        }
    }

    private suspend fun request(key: String, description: String): ByteArray = try {
        request(key, description, MODEL)
    } catch (_: Unavailable) {
        request(key, description, SPARE_MODEL)
    }

    private suspend fun request(key: String, description: String, model: String): ByteArray {
        val body = buildJsonObject {
            put("prompt", "$description. $LOOKS_REAL")
            put("model", model)
            put("size", "832x1216")
        }
        val response = client.execute(
            PlatformHttpRequest(
                method = "POST", url = "https://gen.pollinations.ai/v1/images/generations",
                headers = mapOf("Authorization" to "Bearer $key"),
                body = body.toString().encodeToByteArray(), mediaType = "application/json",
            )
        )
        val json = runCatching { JsonInstant.parseToJsonElement(response.body.decodeToString()).jsonObjectOrNull }.getOrNull()
        if (response.statusCode !in 200..299) {
            val problem = json?.get("error")?.jsonObjectOrNull
            val message = problem.text("message")
            if (problem.text("code") == "content_blocked" || message.orEmpty().contains("blocked by safety", true)) throw Blocked()
            if (model != SPARE_MODEL && (response.statusCode == 404 || response.statusCode >= 500)) throw Unavailable()
            error(
                when (response.statusCode) {
                    401 -> "Pollinations didn't accept your key"
                    402 -> "Pollinations: ${message ?: "your credit is used up"}"
                    else -> "Pollinations ${response.statusCode}: ${message ?: "no reason given"}"
                }
            )
        }
        val image = json?.get("data")?.jsonArrayOrNull?.firstOrNull()?.jsonObjectOrNull
        image.text("b64_json")?.let { return Base64.Mime.decode(it) }
        return client.download(image.text("url") ?: error("Pollinations sent no photo"))
    }

    private companion object {
        /** Works with free keys and makes far more natural people than the quick draft model behind it. */
        const val MODEL = "tongyi-mai/z-image-turbo"
        const val SPARE_MODEL = "black-forest-labs/flux.1-schnell"
        const val LOOKS_REAL = "Candid smartphone photo, natural skin texture, relaxed face, soft natural light, true-to-life colors"
    }

    private fun JsonObject?.text(name: String) = this?.get(name)?.jsonPrimitiveOrNull?.contentOrNull
}

private val EXPLICIT = Regex(
    """\b(nud\w+|naked|nsfw|topless|bottomless|undress\w*|unclothed|lingerie|underwear|nipples?|breasts?|genital\w*|porn\w*|erotic\w*|sex\w*|explicit|see-through)\b""",
    RegexOption.IGNORE_CASE,
)

private val TOUCHY = Regex(
    """\b(bed\w*|blankets?|sheets?|pillows?|sleep\w*|asleep|woke|wak\w+|pajamas?|pyjamas?|nightgown|lingerie|bra|underwear|tank|crop|tight|""" +
        """skin|bare|body|curv\w*|chest|cleavage|legs?|thighs?|shoulders?|lips?|lying|laying|shower|bath\w*|towel|sexy|seductive|sensual|flirt\w*|intimate|""" +
        """hot|choker|corset|fishnets?|leather)\b""",
    RegexOption.IGNORE_CASE,
)

/** Keeps the harmless parts of a description and dresses the person in something plain. */
internal fun plainer(description: String): String =
    (listOf("Casual everyday snapshot of a person in their twenties wearing an oversized hoodie") +
        description.split(',', '.', ';').map { it.trim() }.filter { it.isNotEmpty() && !TOUCHY.containsMatchIn(it) && !EXPLICIT.containsMatchIn(it) }).joinToString(", ")
