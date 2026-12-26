package com.simohypers.limusic.data.skipping

import com.simohypers.limusic.data.io.fileSystem
import com.simohypers.limusic.domain.skipping.Marked
import com.simohypers.limusic.domain.skipping.SKIPPED_CATEGORIES
import com.simohypers.limusic.logger.Logger
import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.parameter
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okio.ByteString.Companion.encodeUtf8
import okio.Path

private const val DAY_MS = 86_400_000L
private const val KEPT = 2000
private val VIDEO_ID = Regex("[A-Za-z0-9_-]{11}")
private val json = Json { ignoreUnknownKeys = true }

/** All the service is told of [videoId]. */
internal fun prefixOf(videoId: String): String = videoId.encodeUtf8().sha256().hex().take(4)

@Serializable
private data class Video(
    val videoID: String = "",
    val segments: List<Marked> = emptyList(),
)

/** Of the videos in an answer, what is marked in [videoId]. */
internal fun markedIn(
    answer: String,
    videoId: String,
): List<Marked> = json.decodeFromString<List<Video>>(answer).firstOrNull { it.videoID == videoId }?.segments.orEmpty()

@Serializable
internal data class Kept(
    val at: Long,
    val marked: List<Marked>,
) {
    fun isFresh(now: Long): Boolean = now - at in 0 until if (marked.isEmpty()) DAY_MS else 7 * DAY_MS
}

/** SponsorBlock's answers, asked once and kept in one file. An old one still serves while it can't be asked. */
internal class PartAnswers(
    private val file: Path,
    private val http: HttpClient,
    private val now: () -> Long,
    /** Songs whose answers stay however old they are. */
    private val downloaded: suspend (String) -> Boolean,
) {
    private val lock = Mutex()
    private var kept: Map<String, Kept>? = null

    private fun load(): Map<String, Kept> =
        kept ?: (runCatching { json.decodeFromString<Map<String, Kept>>(fileSystem().read(file) { readUtf8() }) }.getOrNull() ?: emptyMap()).also { kept = it }

    suspend fun of(videoId: String): List<Marked> {
        if (!VIDEO_ID.matches(videoId)) return emptyList()
        val have = lock.withLock { load()[videoId] }
        if (have?.isFresh(now()) == true) return have.marked
        val marked = ask(videoId) ?: return have?.marked.orEmpty()
        lock.withLock { keep(load() - videoId + (videoId to Kept(now(), marked))) }
        return marked
    }

    private suspend fun ask(videoId: String): List<Marked>? =
        try {
            val answer =
                http.get("https://sponsor.ajay.app/api/skipSegments/${prefixOf(videoId)}") {
                    parameter("categories", json.encodeToString(SKIPPED_CATEGORIES))
                    parameter("actionTypes", """["skip"]""")
                    header(HttpHeaders.UserAgent, "xrnzic")
                }
            when (answer.status) {
                HttpStatusCode.OK -> markedIn(answer.bodyAsText(), videoId)
                HttpStatusCode.NotFound -> emptyList()
                else -> null
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Logger.w("Parts", "not asked: ${e.message}")
            null
        }

    /** The oldest go first, a downloaded song's never. */
    private suspend fun keep(all: Map<String, Kept>) {
        var over = all.size - KEPT
        val now = if (over <= 0) all else all.filter { (id, _) -> over <= 0 || downloaded(id) || over-- <= 0 }
        kept = now
        runCatching {
            file.parent?.let { fileSystem().createDirectories(it) }
            val next = file.parent!! / "${file.name}.tmp"
            fileSystem().write(next) { writeUtf8(json.encodeToString(now)) }
            fileSystem().atomicMove(next, file)
        }.onFailure { Logger.w("Parts", "answers not kept: ${it.message}") }
    }
}
