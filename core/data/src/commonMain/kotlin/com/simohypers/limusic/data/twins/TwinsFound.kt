package com.simohypers.limusic.data.twins

import com.simohypers.limusic.data.io.fileDir
import com.simohypers.limusic.data.io.fileSystem
import com.simohypers.limusic.domain.data.model.browse.album.Track
import com.simohypers.limusic.domain.data.model.browse.album.TwinSegment
import com.simohypers.limusic.domain.twins.TrackSound
import com.simohypers.limusic.domain.twins.Twins
import com.simohypers.limusic.domain.twins.align
import com.simohypers.limusic.domain.twins.hear
import com.simohypers.limusic.domain.utils.MusicVideoType
import com.simohypers.limusic.logger.Logger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okio.Path
import okio.Path.Companion.toPath

/** Raised when [align] finds other moments than it did: everything is listened to again. */
private const val VERSION = 1
internal const val KEPT = 300

/** A video longer than this is not its song. */
private const val LONGEST_SECS = 15 * 60

/** After either could not be had. */
internal const val AGAIN_MS = 10 * 60_000L
private const val PATIENCE_MS = 90_000L
private val VIDEO_ID = Regex("[A-Za-z0-9_-]{11}")
private val json = Json { ignoreUnknownKeys = true }

@Serializable
internal data class Met(
    val song: String,
    val video: String,
    /** Each a start in the song, one in the video and a length, in milliseconds. Null: the video plays something else. */
    val map: List<List<Long>>?,
)

@Serializable
internal data class KeptPairs(
    val version: Int,
    /** The last one learnt is at the end. */
    val pairs: List<Met>,
)

/** [sound] is asked for late: the player's part is there after this one. */
fun twins(sound: () -> TrackSound): Twins =
    TwinsFound(CoroutineScope(SupervisorJob() + Dispatchers.IO), sound, "${fileDir()}/twins/twins.json".toPath(), System::currentTimeMillis)

internal class TwinsFound(
    private val scope: CoroutineScope,
    private val sound: () -> TrackSound,
    private val file: Path,
    private val now: () -> Long,
) : Twins {
    private var known: List<Met> = emptyList()
    private var wasRead = false

    /** The song and the video to listen to next. Only the last one asked for is still played. */
    private var waiting: Pair<String, String>? = null
    private var working = false
    private val failed = mutableMapOf<Pair<String, String>, Long>()

    override val learnt = MutableSharedFlow<String>(extraBufferCapacity = 8)

    init {
        // Before anybody waits for it on the main thread.
        scope.launch { locked { } }
    }

    private inline fun <T> locked(what: () -> T): T =
        synchronized(failed) {
            if (!wasRead) {
                wasRead = true
                known = read()
            }
            what()
        }

    override fun fill(row: Track): Track {
        if (row.twinSegments.isNotEmpty()) return row
        val (song, video) = row.ids() ?: return row
        val map = locked { pair(song, video) }?.map ?: return row
        val isVideo = row.videoId == video
        val segments = map.map { (inSong, inVideo, long) -> if (isVideo) TwinSegment(inVideo, inSong, long) else TwinSegment(inSong, inVideo, long) }
        return row.copy(twinSegments = segments.sortedBy { it.startMs })
    }

    override fun ask(row: Track) {
        val ids = row.ids() ?: return
        if (row.twinSegments.isNotEmpty() || !VIDEO_ID.matches(ids.first) || !VIDEO_ID.matches(ids.second)) return
        val starts =
            locked {
                val rests = failed[ids]?.let { now() < it + AGAIN_MS } == true
                if (rests || pair(ids.first, ids.second) != null) return
                waiting = ids
                !working.also { working = true }
            }
        if (starts) scope.launch { while (true) work(next() ?: break) }
    }

    private fun next(): Pair<String, String>? =
        locked {
            // Asked for again while it was being listened to.
            waiting?.takeIf { pair(it.first, it.second) == null }.also {
                waiting = null
                working = it != null
            }
        }

    private suspend fun work(ids: Pair<String, String>) {
        val (song, video) = ids
        try {
            val map = listen(song, video)
            Logger.d(TAG, "$song and $video: ${map?.size} stretches")
            val met = Met(song, video, map?.map { listOf(it.startMs, it.twinStartMs, it.durationMs) })
            locked {
                known = (known.filterNot { it.song == song && it.video == video } + met).takeLast(KEPT)
                save()
            }
            if (map != null) learnt.emit(video)
        } catch (e: Exception) {
            if (e is CancellationException && e !is TimeoutCancellationException) throw e
            Logger.d(TAG, "$song and $video not listened to: $e")
            locked { failed[ids] = now() }
        }
    }

    private suspend fun listen(
        song: String,
        video: String,
    ): List<TwinSegment>? {
        val both = listOf(song, video).map { id -> withTimeout(PATIENCE_MS) { sound().of(id, LONGEST_SECS, ::hear) } ?: return null }
        return align(both[0], both[1])
    }

    private fun pair(
        song: String,
        video: String,
    ) = known.find { it.song == song && it.video == video }

    private fun read(): List<Met> =
        runCatching { json.decodeFromString<KeptPairs>(fileSystem().read(file) { readUtf8() }) }
            .getOrNull()
            ?.takeIf { it.version == VERSION }
            ?.pairs
            .orEmpty()

    private fun save() {
        runCatching {
            file.parent?.let { fileSystem().createDirectories(it) }
            val next = file.parent!! / "${file.name}.tmp"
            fileSystem().write(next) { writeUtf8(json.encodeToString(KeptPairs(VERSION, known))) }
            fileSystem().atomicMove(next, file)
        }.onFailure { Logger.w(TAG, "not kept: ${it.message}") }
    }
}

private const val TAG = "Twins"

/** The song's id and the video's; null for a row with one version. */
private fun Track.ids(): Pair<String, String>? =
    counterpart?.let { other -> if (MusicVideoType.isVideoSong(videoType)) other.videoId to videoId else videoId to other.videoId }
