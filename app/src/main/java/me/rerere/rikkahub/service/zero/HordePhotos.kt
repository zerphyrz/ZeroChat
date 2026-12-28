package me.rerere.rikkahub.service.zero

import kotlinx.coroutines.delay
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.add
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import me.rerere.common.http.jsonArrayOrNull
import me.rerere.common.http.jsonObjectOrNull
import me.rerere.common.http.jsonPrimitiveOrNull
import me.rerere.common.platform.PlatformHttpClient
import me.rerere.common.platform.PlatformHttpRequest
import me.rerere.rikkahub.utils.JsonInstant
import kotlin.io.encoding.Base64

/**
 * AI Horde: volunteers' computers make pictures for free, without an account.
 * Submit, ask now and then whether it is done, then fetch. https://aihorde.net/api
 */
internal class HordePhotos(
    private val client: PlatformHttpClient,
    private val base: String = "https://aihorde.net/api/v2",
    private val pollMs: Long = 5_000,
    /** The service drops a request after 20 minutes. */
    private val attempts: Int = 230,
    private val key: () -> String? = { null },
) {
    /** @param progress told how long the line is, for the bubble. */
    suspend fun create(description: String, progress: (String) -> Unit = {}): ByteArray = try {
        run(description, MODELS, progress)
    } catch (_: NobodyOnline) {
        run(description, emptyList(), progress)
    }

    private suspend fun run(description: String, models: List<String>, progress: (String) -> Unit): ByteArray {
        val id = submit(request(description, models), progress)
        var finished = false
        try {
            repeat(attempts) {
                delay(pollMs)
                val check = try {
                    call("GET", "/generate/check/$id")
                } catch (_: Full) {
                    return@repeat // asked too often; the job itself is fine
                }
                if (check["faulted"].flag() == true) error("The photo failed")
                if (check["is_possible"].flag() == false && models.isNotEmpty()) throw NobodyOnline()
                check["wait_time"].text()?.toIntOrNull()?.let {
                    progress(
                        when {
                            it < 90 -> "Almost there…"
                            it < 1_200 -> "Waiting in line, up to ${(it + 30) / 60} min"
                            else -> "The free line is very long right now, so this may not arrive. " +
                                "Pollinations is much faster: Settings, Photos from contacts"
                        }
                    )
                }
                if (check["done"].flag() == true) {
                    finished = true
                    val result = call("GET", "/generate/status/$id")["generations"]?.jsonArrayOrNull
                        ?.firstOrNull()?.jsonObjectOrNull ?: error("The photo is missing")
                    if (result["censored"].flag() == true) error("The photo was blocked")
                    val image = result["img"].text() ?: error("The photo is missing")
                    return if (image.startsWith("http")) client.download(image) else Base64.Mime.decode(image)
                }
            }
            error("The photo took too long")
        } finally {
            // Frees the volunteers from work nobody is waiting for.
            if (!finished) kotlinx.coroutines.withContext(kotlinx.coroutines.NonCancellable) {
                runCatching { call("DELETE", "/generate/status/$id") }
            }
        }
    }

    /** Everyone without a key shares a small number of places, so a full service is worth another try. */
    private suspend fun submit(body: JsonObject, progress: (String) -> Unit): String {
        repeat(SUBMIT_TRIES) {
            try {
                return call("POST", "/generate/async", body)["id"].text() ?: error("The photo was refused")
            } catch (_: Full) {
                progress("The free service is full, waiting for a place…")
                delay(pollMs * 3)
            }
        }
        error("The free service is full right now")
    }

    private suspend fun call(method: String, path: String, body: JsonObject? = null): JsonObject {
        val response = client.execute(
            PlatformHttpRequest(
                method = method, url = base + path,
                headers = mapOf("apikey" to (key() ?: ANONYMOUS), "Client-Agent" to "ZeroChat:1:unknown"),
                body = body?.toString()?.encodeToByteArray(), mediaType = body?.let { "application/json" },
            )
        )
        val json = runCatching { JsonInstant.parseToJsonElement(response.body.decodeToString()).jsonObjectOrNull }.getOrNull()
        if (response.statusCode == 429 || json?.get("rc").text() == "TooManyPrompts") throw Full()
        if (response.statusCode !in 200..299) error("AI Horde ${response.statusCode}: ${json?.get("message").text()}")
        return json ?: error("AI Horde sent something unexpected")
    }

    private fun request(description: String, models: List<String>) = buildJsonObject {
        put("prompt", hordePrompt(description))
        putJsonObject("params") {
            put("width", 512) // what the fast, widely shared models were made for
            put("height", 768)
            put("steps", 20)
            put("karras", true)
            put("cfg_scale", 6)
            put("sampler_name", "k_euler_a")
            put("n", 1)
        }
        if (models.isNotEmpty()) putJsonArray("models") { models.forEach { add(it) } }
        put("allow_downgrade", true) // fit the free limits when it's busy instead of failing
        put("nsfw", false)
        put("censor_nsfw", true)
        put("replacement_filter", true)
        put("shared", false)
        put("r2", true)
    }

    private class Full : Exception("The free service is busy")
    private class NobodyOnline : Exception()

    private fun kotlinx.serialization.json.JsonElement?.text() = this?.jsonPrimitiveOrNull?.contentOrNull
    private fun kotlinx.serialization.json.JsonElement?.flag() = this?.jsonPrimitiveOrNull?.booleanOrNull

    private companion object {
        /** The documented key for people without an account. */
        const val ANONYMOUS = "0000000000"
        const val SUBMIT_TRIES = 20
        /**
         * Whichever is free first takes the job. The photo models are often a 25 minute wait without a key,
         * while the volunteers running plain stable_diffusion usually answer within half a minute.
         */
        val MODELS = listOf("stable_diffusion", "Edge Of Realism", "Analog Madness", "Realistic Vision", "Epic Diffusion", "Reliberate")
    }
}

private val SELFIE = Regex("""\b(?:(?:blurry|mirror|phone|bathroom|bedroom|gym|car|quick|casual|candid)\s+)*selfie\b""", RegexOption.IGNORE_CASE)
private val PERSON = Regex("""\b(?:wom[ae]n|m[ae]n|girl|guy|lady|person|she|he|portrait|selfie|face|hair)\b""", RegexOption.IGNORE_CASE)
private const val AVOID = "nude, nsfw, child, monochrome, grayscale, painting, cartoon, 3d render, lowres, blurry, watermark, text"
private const val AVOID_PEOPLE = "(deformed, distorted, disfigured:1.3), bad eyes, bad teeth, open mouth, bad anatomy, deformed hands, extra fingers, phone, plastic skin"

/**
 * The quick free model is old: hands, phones and wide smiles come out scary. So people are asked for as
 * a calm portrait from the shoulders up, whatever kind of selfie the contact had in mind.
 */
internal fun hordePrompt(description: String): String {
    if (!PERSON.containsMatchIn(description)) return "RAW color photo, $description ### $AVOID"
    return "RAW color photo, " + SELFIE.replace(description, "candid portrait") +
        ", head and shoulders, looking at the camera, soft closed-mouth smile, natural skin ### $AVOID, $AVOID_PEOPLE"
}
