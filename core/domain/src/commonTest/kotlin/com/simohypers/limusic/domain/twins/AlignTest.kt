package com.simohypers.limusic.domain.twins

import com.simohypers.limusic.domain.data.entities.LyricsEntity
import com.simohypers.limusic.domain.data.model.metadata.Line
import com.simohypers.limusic.domain.mediaservice.queue.twinPositionMs
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class AlignTest {
    @Serializable
    private data class Tune(
        val seed: Long,
        val secs: Double,
        val beat: Double,
    )

    @Serializable
    private data class Part(
        val hum: Double? = null,
        val song: List<Int>? = null,
        val tune: Tune? = null,
    )

    @Serializable
    private data class Case(
        val name: String,
        val parts: List<Part>,
        val stretches: Int? = null,
        val within: Int = 0,
        val at: List<List<Long>>?,
    )

    @Serializable
    private data class Sample(
        val about: String,
        val song: Tune,
        val cases: List<Case>,
    )

    private class Made(
        private val samples: FloatArray,
    ) : Sound {
        override val size = samples.size

        override fun get(i: Int) = samples[i]
    }

    private fun heard(samples: FloatArray) = hear(Made(samples))

    private fun Tune.play(): FloatArray {
        val out = FloatArray((secs * SOUND_RATE).toInt())
        var x = seed
        for (k in 0..(secs / beat).toInt()) {
            x = (x * 1_103_515_245 + 12_345) and 0x7fff_ffff
            val turn = 220 * 2.0.pow((x shr 16) % 24 / 12.0) * 2 * PI
            val from = (k * beat * SOUND_RATE).roundToInt()
            for (i in from until min(from + SOUND_RATE * 6 / 5, out.size)) {
                val t = (i - from).toDouble() / SOUND_RATE
                out[i] += (0.2 * exp(-3 * t) * (sin(turn * t) + sin(2 * turn * t) / 2 + sin(3 * turn * t) / 4)).toFloat()
            }
        }
        return out
    }

    private fun Part.play(whole: FloatArray): FloatArray =
        hum?.let { secs -> FloatArray((secs * SOUND_RATE).toInt()) { (0.1 * sin(2 * PI * 97 * it / SOUND_RATE)).toFloat() } }
            ?: tune?.play()
            ?: whole.copyOfRange(song!![0] * SOUND_RATE, min(song[1] * SOUND_RATE, whole.size))

    @Test
    fun otherVersionsAreFollowedAsTheSampleSays() {
        val sample = Json.decodeFromString<Sample>(File("../../docs/xrnzic/twins-sample.json").readText())
        val whole = sample.song.play()
        val song = heard(whole)
        for (case in sample.cases) {
            val got = align(song, heard(case.parts.map { it.play(whole) }.reduce(FloatArray::plus)))
            if (case.at == null) {
                assertNull(got, case.name)
                continue
            }
            assertNotNull(got, case.name)
            case.stretches?.let { assertEquals(it, got.size, "${case.name}: $got") }
            for ((from, to) in case.at) {
                val there = got.twinPositionMs(from)
                assertTrue(abs(there - to) <= case.within, "${case.name}: $from at $there")
            }
        }
    }

    @Test
    fun aSongIsItselfAndAMomentIsNothing() {
        val sound = Tune(3, 30.0, 0.4).play()
        val song = heard(sound)
        val got = align(song, song)!!
        assertEquals(listOf(0L, 0L), got.single().let { listOf(it.startMs, it.twinStartMs) })
        assertNull(align(song, heard(sound.copyOf(SOUND_RATE))))
        assertNull(align(heard(FloatArray(0)), heard(FloatArray(0))))
        assertNull(align(song, heard(FloatArray(sound.size))), "silence is no version of it")
    }

    @Test
    fun lyricsWithoutTheirTimesAreWordsOnly() {
        val line = Line(startTimeMs = "1000", endTimeMs = "1500", words = "<00:01.000> Paper <00:01.200> boats <00:01.500>", background = "<00:01.00>ooh")
        val song = LyricsEntity("song", error = false, lines = listOf(line, line.copy(words = "a < b")), syncType = "RICH_SYNCED", limusicId = "song", revision = 7)
        val got = song.untimed("video")
        assertEquals(listOf("video", "UNSYNCED", null, null), listOf(got.videoId, got.syncType, got.limusicId, got.revision))
        assertEquals(listOf("Paper boats", "a < b"), got.lines!!.map { it.words })
        assertEquals(listOf("0", "0", "ooh"), got.lines!![0].let { listOf(it.startTimeMs, it.endTimeMs, it.background) })
    }
}
