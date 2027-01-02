package com.simohypers.limusic.data.twins

import com.simohypers.limusic.domain.data.model.browse.album.Track
import com.simohypers.limusic.domain.data.model.browse.album.TwinSegment
import com.simohypers.limusic.domain.mediaservice.queue.songOfVideo
import com.simohypers.limusic.domain.twins.SOUND_RATE
import com.simohypers.limusic.domain.twins.Sound
import com.simohypers.limusic.domain.twins.TrackSound
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import okio.Path.Companion.toPath
import java.io.File
import java.io.IOException
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.sin
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

private const val SONG = "songsongson"
private const val VIDEO = "videovideov"
private const val OTHER = "otherothero"
private const val BEAT = SOUND_RATE * 35 / 100

class TwinsFoundTest {
    private val dir = File.createTempFile("twins", null).apply { delete() }
    private val file = "${dir.path}/twins.json".toPath()
    private val asked = mutableListOf<String>()
    private var clock = 0L
    private var offline = false

    @AfterTest
    fun clean() {
        dir.deleteRecursively()
    }

    /** A minute of plucked notes drawn from [seed], [late] seconds in. */
    private class Tune(
        private val late: Int,
        private val seed: Long = 7,
    ) : Sound {
        override val size = (60 + late) * SOUND_RATE
        private val notes = generateSequence(seed) { (it * 1_103_515_245 + 12_345) and 0x7fff_ffff }.drop(1).take(200).map { (it shr 16) % 24 }.toList()

        override fun get(i: Int): Float {
            val at = i - late * SOUND_RATE
            if (at < 0) return 0f
            val t = at % BEAT / SOUND_RATE.toDouble()
            return (0.2 * exp(-3 * t) * sin(2 * PI * 220 * 2.0.pow(notes[at / BEAT] / 12.0) * t)).toFloat()
        }
    }

    private val sounds = mapOf(SONG to Tune(0), VIDEO to Tune(5), OTHER to Tune(0, seed = 99))
    private var gate: CompletableDeferred<Unit>? = null

    private val player =
        object : TrackSound {
            override suspend fun <T : Any> of(
                videoId: String,
                seconds: Int,
                hear: (Sound) -> T,
            ): T? {
                synchronized(asked) { asked += videoId }
                gate?.await()
                if (offline) throw IOException("no network")
                return hear(sounds.getValue(videoId))
            }
        }

    private fun row(
        id: String,
        other: String,
        isVideo: Boolean,
    ): Track {
        fun track(
            id: String,
            isVideo: Boolean,
        ) = Track(null, null, null, null, false, false, null, null, "A song", id, if (isVideo) "MUSIC_VIDEO_TYPE_OMV" else "MUSIC_VIDEO_TYPE_ATV", null, null, null)
        return track(id, isVideo).copy(counterpart = track(other, !isVideo))
    }

    private val song = row(SONG, VIDEO, isVideo = false)
    private val video = row(VIDEO, SONG, isVideo = true)

    private fun kotlinx.coroutines.CoroutineScope.found() = TwinsFound(this, { player }, file, { clock })

    private fun run(what: suspend kotlinx.coroutines.CoroutineScope.() -> Unit) = runBlocking { withTimeout(30_000) { what() } }

    @Test
    fun eitherVersionIsGivenTheWayToTheOther() =
        run {
            val twins = found()
            assertEquals(song, twins.fill(song), "nothing is known yet")
            val news = async(start = CoroutineStart.UNDISPATCHED) { twins.learnt.first() }
            twins.ask(video.songOfVideo()!!)
            assertEquals(VIDEO, news.await())
            val way = twins.fill(song).twinSegments.single()
            assertEquals(0L, way.startMs)
            assertTrue(way.twinStartMs in 4990..5010, "$way")
            assertEquals(TwinSegment(way.twinStartMs, way.startMs, way.durationMs), twins.fill(video).twinSegments.single())
            val told = song.copy(twinSegments = listOf(TwinSegment(0, 1, 2)))
            assertEquals(told, twins.fill(told), "what YouTube says stands")

            // Another start of the app knows it, and asks for nothing.
            asked.clear()
            val later = found()
            later.ask(song)
            assertEquals(way, later.fill(song).twinSegments.single())
            assertEquals(emptyList(), asked)
        }

    @Test
    fun anotherSongStaysWithoutAWayAndIsHeardOnce() =
        run {
            val twins = found()
            val row = row(SONG, OTHER, isVideo = false)
            twins.ask(row)
            while (!file.toFile().exists()) kotlinx.coroutines.delay(5)
            assertEquals(row, twins.fill(row))
            twins.ask(row)
            assertEquals(null, withTimeoutOrNull(100) { twins.learnt.first() })
            assertEquals(listOf(SONG, OTHER), asked)
        }

    @Test
    fun onlyTheLastOneWaitsAndAFailureRests() =
        run {
            gate = CompletableDeferred()
            val twins = found()
            twins.ask(song)
            while (asked.isEmpty()) kotlinx.coroutines.delay(5)
            twins.ask(row("skippedskip", VIDEO, isVideo = false))
            twins.ask(row(SONG, OTHER, isVideo = false))
            offline = true
            gate!!.complete(Unit)
            while (asked.size < 2) kotlinx.coroutines.delay(5)
            kotlinx.coroutines.delay(50)
            assertEquals(listOf(SONG, SONG), asked)

            offline = false
            clock = AGAIN_MS - 1
            twins.ask(song)
            kotlinx.coroutines.delay(50)
            assertEquals(2, asked.size)
            clock = AGAIN_MS
            twins.ask(song)
            twins.learnt.first()
            assertEquals(listOf(SONG, SONG, SONG, VIDEO), asked)
        }
}
