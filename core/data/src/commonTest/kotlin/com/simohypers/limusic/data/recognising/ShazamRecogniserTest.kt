package com.simohypers.limusic.data.recognising

import com.simohypers.limusic.domain.recognising.Answer
import com.simohypers.limusic.domain.recognising.Fingerprint
import com.simohypers.limusic.domain.recognising.NamedSong
import com.simohypers.limusic.domain.repository.SearchRepository
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.lang.reflect.Proxy
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ShazamRecogniserTest {
    private var asked = 0
    private var status = HttpStatusCode.OK
    private var body = """{"matches":[],"track":{"title":"Rain","subtitle":"Ann Bell","images":{}}}"""
    private var now = 0L
    private val search = Proxy.newProxyInstance(javaClass.classLoader, arrayOf(SearchRepository::class.java)) { _, _, _ -> error("not here") } as SearchRepository
    private val recogniser =
        ShazamRecogniser(
            search,
            HttpClient(
                MockEngine {
                    asked++
                    respond(body, status)
                },
            ),
        ) { now }
    private val sound = ShortArray(16_000) { (it % 200 * 50).toShort() }

    @Test
    fun aSongOrNone() =
        runBlocking {
            assertEquals(Answer.Known(NamedSong("Rain", "Ann Bell")), recogniser.ask(sound))
            body = """{"matches":[],"retryms":5000}"""
            assertEquals(Answer.NotKnown, recogniser.ask(sound))
            body = "<html>"
            assertEquals(Answer.NoAnswer, recogniser.ask(sound))
        }

    @Test
    fun toldToWaitItWaitsAMinute() =
        runBlocking {
            status = HttpStatusCode.TooManyRequests
            assertEquals(Answer.NoAnswer, recogniser.ask(sound))
            now = 59_999
            assertEquals(Answer.NoAnswer, recogniser.ask(sound))
            assertEquals(1, asked)
            now = 60_000
            recogniser.ask(sound)
            assertEquals(2, asked)
        }

    @Test
    fun nothingButThePeaksIsSent() {
        val question = question(Fingerprint(64_000, List(4) { emptyList() }), 1_731_400_000_000)
        assertEquals(setOf("signature", "timestamp", "timezone"), question.keys)
        assertEquals("UTC", question.getValue("timezone").jsonPrimitive.content)
        val signature = question.getValue("signature").jsonObject
        assertEquals("4000", signature.getValue("samplems").jsonPrimitive.content)
        assertEquals("1731400000000", signature.getValue("timestamp").jsonPrimitive.content)
        assertTrue(signature.getValue("uri").jsonPrimitive.content.startsWith("data:audio/vnd.shazam.sig;base64,gCX+yg"))
    }
}
