package me.rerere.rikkahub.service.zero

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.test.runTest
import me.rerere.common.platform.PlatformHttpClient
import me.rerere.common.platform.PlatformHttpRequest
import me.rerere.common.platform.PlatformHttpResponse
import me.rerere.common.platform.PlatformServerEvent
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ContactPhotosTest {
    private class Horde(val answer: (PlatformHttpRequest) -> Pair<Int, String>) : PlatformHttpClient {
        val seen = mutableListOf<PlatformHttpRequest>()
        override suspend fun execute(request: PlatformHttpRequest): PlatformHttpResponse {
            seen += request
            val (code, body) = answer(request)
            return PlatformHttpResponse(code, body = body.encodeToByteArray())
        }

        override fun streamEvents(request: PlatformHttpRequest): Flow<PlatformServerEvent> = emptyFlow()
    }

    @Test
    fun hordeWaitsForThePhotoAndFetchesIt() = runTest {
        var checks = 0
        val horde = Horde { r ->
            200 to when {
                r.method == "POST" -> """{"id":"7"}"""
                "/check/" in r.url -> """{"done":${++checks == 3},"faulted":false,"is_possible":true}"""
                "/status/" in r.url -> """{"generations":[{"img":"https://files.example/7.webp","censored":false}]}"""
                else -> "PICTURE"
            }
        }
        assertArrayEquals("PICTURE".encodeToByteArray(), HordePhotos(horde).create("mirror selfie"))
        assertEquals(3, checks)
        val sent = horde.seen.first().body!!.decodeToString()
        assertTrue(sent, "mirror selfie" !in sent && "candid portrait" in sent && "\"nsfw\":false" in sent && "\"shared\":false" in sent)
        assertTrue(horde.seen.none { it.method == "DELETE" })
    }

    @Test
    fun hordeTriesAnyModelWhenNobodyHasThePreferredOnes() = runTest {
        var posts = 0
        val horde = Horde { r ->
            200 to when {
                r.method == "POST" -> """{"id":"${++posts}"}"""
                "/check/" in r.url -> if (r.url.endsWith("1")) """{"done":false,"is_possible":false}""" else """{"done":true}"""
                "/status/" in r.url -> """{"generations":[{"img":"https://files.example/a.webp"}]}"""
                else -> "OK"
            }
        }
        HordePhotos(horde).create("a desk")
        assertEquals(2, posts)
        assertTrue("models" !in horde.seen.last { it.method == "POST" }.body!!.decodeToString())
        assertEquals(1, horde.seen.count { it.method == "DELETE" })
    }

    @Test
    fun onlyPeopleAreTurnedIntoPortraits() {
        val her = hordePrompt("Blurry mirror selfie of a goth woman, 25, black bob")
        assertTrue(her, her.startsWith("RAW color photo, candid portrait of a goth woman, 25, black bob, head and shoulders"))
        assertTrue("portrait" !in hordePrompt("a messy desk with candles") && "shoulders" !in hordePrompt("a messy desk with candles"))
    }

    @Test
    fun hordeErrorsAreReported() = runTest {
        val refused = runCatching { HordePhotos(Horde { 403 to """{"message":"too busy"}""" }).create("x") }
        assertEquals("AI Horde 403: too busy", refused.exceptionOrNull()?.message)
        val blocked = Horde { r ->
            200 to when {
                r.method == "POST" -> """{"id":"1"}"""
                "/check/" in r.url -> """{"done":true}"""
                else -> """{"generations":[{"img":"https://x/1","censored":true}]}"""
            }
        }
        assertEquals("The photo was blocked", runCatching { HordePhotos(blocked).create("x") }.exceptionOrNull()?.message)
    }

    @Test
    fun hordeKeepsTryingWhileItIsFull() = runTest {
        var posts = 0
        val notes = mutableListOf<String>()
        val horde = Horde { r ->
            when {
                r.method == "POST" -> if (++posts < 3) 429 to """{"rc":"TooManyPrompts"}""" else 200 to """{"id":"1"}"""
                "/check/" in r.url -> 200 to """{"done":true,"wait_time":300}"""
                "/status/" in r.url -> 200 to """{"generations":[{"img":"https://files.example/a.webp"}]}"""
                else -> 200 to "OK"
            }
        }
        HordePhotos(horde, key = { "mine" }).create("a desk", notes::add)
        assertEquals(3, posts)
        assertTrue(notes.toString(), notes.last() == "Waiting in line, up to 5 min")
        assertTrue(horde.seen.filter { "/generate/" in it.url }.all { it.headers["apikey"] == "mine" })
    }

    private val blocked = 400 to """{"status":400,"success":false,"error":{"code":"content_blocked","message":"Request blocked by safety filter: sexual"}}"""

    @Test
    fun pollinationsTriesPlainerWordsWhenTheFilterTrips() = runTest {
        var posts = 0
        val server = Horde { if (++posts == 1) blocked else 200 to """{"data":[{"b64_json":"UElD"}]}""" }
        val photo = PollinationsPhotos(server).create("sk_test", "Sleepy selfie in bed, black bob, morning light")
        assertArrayEquals("PIC".encodeToByteArray(), photo)
        val second = server.seen.last().body!!.decodeToString()
        assertTrue(second, "black bob, morning light" in second && "in bed" !in second)
    }

    @Test
    fun pollinationsFallsBackWhenTheBetterModelIsDown() = runTest {
        val server = Horde { if ("z-image" in it.body!!.decodeToString()) 503 to "{}" else 200 to """{"data":[{"b64_json":"UElD"}]}""" }
        assertArrayEquals("PIC".encodeToByteArray(), PollinationsPhotos(server).create("sk_test", "a desk"))
        assertEquals(2, server.seen.size)
        val empty = Horde { 402 to """{"error":{"message":"no pollen left"}}""" }
        assertEquals("Pollinations: no pollen left", runCatching { PollinationsPhotos(empty).create("sk_test", "a desk") }.exceptionOrNull()?.message)
        assertEquals(1, empty.seen.size)
    }

    @Test
    fun explicitWordsNeverReachPollinations() = runTest {
        val server = Horde { 200 to """{"data":[{"b64_json":"UElD"}]}""" }
        PollinationsPhotos(server).create("sk_test", "Nude selfie, black bob")
        assertEquals(1, server.seen.size)
        val sent = server.seen.single().body!!.decodeToString()
        assertTrue(sent, "ude" !in sent && "black bob" in sent && "hoodie" in sent)
    }

    @Test
    fun onlyRealPicturesAreKept() {
        assertTrue(isPicture(byteArrayOf(-1, -40, -1, 0)))
        assertTrue(isPicture("RIFF1234WEBPVP8".encodeToByteArray()))
        assertTrue(!isPicture("<html>".encodeToByteArray()))
    }

    @Test
    fun pollinationsSaysWhatWentWrong() = runTest {
        suspend fun problem(answer: Pair<Int, String>) =
            runCatching { PollinationsPhotos(Horde { answer }).create("sk_test", "a desk") }.exceptionOrNull()?.message
        assertEquals("Pollinations said no to this one. Ask for a different pic", problem(blocked))
        assertEquals("Pollinations 400: Invalid parameters", problem(400 to """{"error":{"code":"BAD_REQUEST","message":"Invalid parameters"}}"""))
        assertEquals("Pollinations didn't accept your key", problem(401 to "{}"))
        assertEquals("Pollinations 502: no reason given", problem(502 to "<html>"))
    }

    @Test
    fun photosGetTheirOwnBubble() {
        assertEquals(listOf("fine", "[pic: mirror selfie, goth]", "happy now"), splitIntoBubbles("fine [pic: mirror selfie, goth] happy now"))
        assertEquals("mirror selfie", photoIn("[pic: mirror selfie]"))
        assertNull(photoIn("look [pic: mirror selfie]"))
    }

    @Test
    fun lengthIsOnlyMentionedWhenChanged() {
        assertNull(ReplyLength.NATURAL.prompt)
        assertTrue(ReplyLength.entries.filter { it != ReplyLength.NATURAL }.all { "reply_length" in it.prompt.orEmpty() })
    }
}
