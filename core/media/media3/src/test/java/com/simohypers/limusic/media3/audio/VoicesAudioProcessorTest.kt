package com.simohypers.limusic.media3.audio

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.sin

class VoicesAudioProcessorTest {
    private val rate = 48_000

    private fun run(
        samples: ShortArray,
        on: Boolean = true,
    ): ShortArray {
        val processor = VoicesAudioProcessor { on }
        processor.configure(AudioProcessor.AudioFormat(rate, 2, C.ENCODING_PCM_16BIT))
        processor.flush()
        val out = mutableListOf<Short>()
        // In pieces, as the player hands them over.
        for (piece in samples.toList().chunked(1920)) {
            val input = ByteBuffer.allocateDirect(piece.size * 2).order(ByteOrder.nativeOrder())
            piece.forEach { input.putShort(it) }
            input.flip()
            processor.queueInput(input)
            val output = processor.output.order(ByteOrder.nativeOrder())
            while (output.hasRemaining()) out += output.short
        }
        return out.toShortArray()
    }

    /** Two seconds of a tone, its peaks [db] below full scale, both channels. */
    private fun tone(
        db: Double,
        hz: Double = 440.0,
    ) = ShortArray(4 * rate) { i -> (32767 * 10.0.pow(db / 20) * sin(2 * PI * hz * (i / 2) / rate)).toInt().toShort() }

    /** The peaks of the last half second, in dB. */
    private fun level(samples: ShortArray) = 20 * log10(samples.takeLast(rate).maxOf { abs(it.toInt()) } / 32767.0)

    @Test
    fun aQuietVoiceComesUpAndALoudOneDoesNot() {
        assertEquals(-28.0, level(run(tone(-36.0))), 0.7)
        val loud = level(run(tone(-6.0)))
        assertTrue("$loud", loud in -14.0..-6.0)
        // 30 dB between them became less than 20.
        assertTrue(loud - level(run(tone(-36.0))) < 20)
    }

    @Test
    fun aSuddenShoutNeverClips() {
        val out = run(tone(-50.0) + tone(0.0))
        assertTrue(out.all { abs(it.toInt()) <= 32767 })
        // Sixteen frames of full scale in a row would be a flat top.
        assertTrue(out.toList().windowed(64, 64).none { w -> w.all { abs(it.toInt()) == 32767 } })
    }

    @Test
    fun rumbleGoes() {
        assertTrue(level(run(tone(-36.0, hz = 20.0))) < -48)
    }

    @Test
    fun offItChangesNothing() {
        val samples = tone(-12.0)
        assertArrayEquals(samples, run(samples, on = false))
    }
}
