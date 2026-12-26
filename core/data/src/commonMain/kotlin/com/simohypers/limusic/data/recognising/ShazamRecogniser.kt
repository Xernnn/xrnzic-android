package com.simohypers.limusic.data.recognising

import com.simohypers.limusic.domain.data.model.browse.album.Track
import com.simohypers.limusic.domain.recognising.Answer
import com.simohypers.limusic.domain.recognising.Fingerprint
import com.simohypers.limusic.domain.recognising.HEARD_RATE
import com.simohypers.limusic.domain.recognising.NamedSong
import com.simohypers.limusic.domain.recognising.SongRecogniser
import com.simohypers.limusic.domain.recognising.bestFirst
import com.simohypers.limusic.domain.recognising.fingerprint
import com.simohypers.limusic.domain.recognising.query
import com.simohypers.limusic.domain.repository.SearchRepository
import com.simohypers.limusic.domain.utils.Resource
import com.simohypers.limusic.domain.utils.toTrack
import com.simohypers.limusic.logger.Logger
import com.simohypers.limusic.ktorext.getEngine
import io.ktor.client.HttpClient
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import java.util.Base64
import java.util.UUID

private const val WAIT_MS = 60_000L

/** All that is sent of a sound (docs/xrnzic/recognising.md): its peaks, no place and no account. */
internal fun question(
    print: Fingerprint,
    now: Long,
): JsonObject =
    buildJsonObject {
        putJsonObject("signature") {
            put("samplems", print.samples * 1000L / HEARD_RATE)
            put("timestamp", now)
            put("uri", "data:audio/vnd.shazam.sig;base64," + Base64.getEncoder().encodeToString(print.encode()))
        }
        put("timestamp", now)
        put("timezone", "UTC")
    }

internal fun answerOf(body: String): Answer {
    val track = Json.parseToJsonElement(body).jsonObject["track"] as? JsonObject ?: return Answer.NotKnown
    val title = track["title"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() } ?: return Answer.NotKnown
    return Answer.Known(NamedSong(title, track["subtitle"]?.jsonPrimitive?.contentOrNull.orEmpty()))
}

internal class ShazamRecogniser(
    private val search: SearchRepository,
    private val http: HttpClient =
        HttpClient(getEngine()) {
            expectSuccess = false
            install(HttpTimeout) { requestTimeoutMillis = 15_000 }
        },
    private val now: () -> Long = System::currentTimeMillis,
) : SongRecogniser {
    /** Told to wait: nothing is asked before this. */
    @Volatile private var quietUntil = 0L

    override suspend fun ask(sound: ShortArray): Answer {
        if (now() < quietUntil) return Answer.NoAnswer
        return try {
            val question = withContext(Dispatchers.Default) { question(fingerprint(sound), now()) }
            val answer =
                http.post(
                    "https://amp.shazam.com/discovery/v5/en/US/android/-/tag/${UUID.randomUUID().toString().uppercase()}/${UUID.randomUUID()}" +
                        "?sync=true&webv3=true&sampling=true&connected=&shazamapiversion=v3&sharehub=true&video=v3",
                ) {
                    header(HttpHeaders.UserAgent, "xrnzic")
                    contentType(ContentType.Application.Json)
                    setBody(question.toString())
                }
            when (answer.status) {
                HttpStatusCode.OK -> answerOf(answer.bodyAsText())
                HttpStatusCode.TooManyRequests -> Answer.NoAnswer.also { quietUntil = now() + WAIT_MS }
                else -> Answer.NoAnswer
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Logger.w("Recogniser", "not asked: ${e.message}")
            Answer.NoAnswer
        }
    }

    override suspend fun find(song: NamedSong): List<Track> {
        val found = search.getSearchDataSong(song.query()).firstOrNull { it is Resource.Success || it is Resource.Error }
        return song.bestFirst(found?.data.orEmpty().map { it.toTrack() })
    }
}
