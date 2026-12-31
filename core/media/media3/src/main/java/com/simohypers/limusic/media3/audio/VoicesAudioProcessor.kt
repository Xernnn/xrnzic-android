package com.simohypers.limusic.media3.audio

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * "Even voices" (docs/xrnzic/listening.md): brings a quiet guest up to a loud host. The rumble out,
 * 3:1 above -30 dBFS, 8 dB up and a limiter, as the laptop's filter does with ffmpeg's `highpass`,
 * `acompressor` and `alimiter`. [on] is read on every buffer. PCM 16-bit only, like the others.
 */
@UnstableApi
class VoicesAudioProcessor(
    private val on: () -> Boolean,
) : BaseAudioProcessor() {
    private var channels = 0

    // The high-pass: a biquad, and two samples in and out for each channel.
    private var b0 = 0f
    private var b1 = 0f
    private var a1 = 0f
    private var a2 = 0f
    private var past = FloatArray(0)

    private var frame = FloatArray(0)
    private var attack = 0f
    private var release = 0f
    private var limiterRelease = 0f

    /** The power heard lately, and the gain it asks for. */
    private var power = 0f
    private var gain = MAKEUP
    private var step = 0f
    private var untilNext = 0
    private var reduction = 1f

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        if (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT) return AudioProcessor.AudioFormat.NOT_SET
        channels = inputAudioFormat.channelCount
        val rate = inputAudioFormat.sampleRate.toFloat()
        val w = 2 * PI * HIGHPASS_HZ / rate
        val alpha = sin(w) / sqrt(2.0)
        val a0 = 1 + alpha
        b0 = ((1 + cos(w)) / 2 / a0).toFloat()
        b1 = (-(1 + cos(w)) / a0).toFloat()
        a1 = (-2 * cos(w) / a0).toFloat()
        a2 = ((1 - alpha) / a0).toFloat()
        // ffmpeg's: a quarter of the time asked for.
        attack = min(1f, 4 / (ATTACK_S * rate))
        release = min(1f, 4 / (RELEASE_S * rate))
        limiterRelease = 1f - exp(-1f / (LIMITER_RELEASE_S * rate))
        frame = FloatArray(channels)
        past = FloatArray(4 * channels)
        forget()
        return inputAudioFormat
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val remaining = inputBuffer.remaining()
        if (remaining == 0) return
        val output = replaceOutputBuffer(remaining)
        if (!on()) {
            output.put(inputBuffer)
            output.flip()
            return
        }
        inputBuffer.order(ByteOrder.nativeOrder())
        while (inputBuffer.remaining() >= 2 * channels) {
            var loud = 0f
            for (c in 0 until channels) {
                frame[c] = highPass(c, inputBuffer.short / FULL)
                loud += abs(frame[c])
            }
            loud /= channels
            val now = loud * loud
            power += (now - power) * if (now > power) attack else release
            if (untilNext == 0) {
                untilNext = EVERY
                step = (gainFor(power) - gain) / EVERY
            }
            untilNext--
            gain += step
            var peak = 0f
            for (c in 0 until channels) peak = max(peak, abs(frame[c] * gain))
            reduction = min(if (peak > 1f) 1f / peak else 1f, reduction + (1f - reduction) * limiterRelease)
            for (c in 0 until channels) {
                output.putShort((frame[c] * gain * reduction * FULL).toInt().coerceIn(-32768, 32767).toShort())
            }
        }
        while (inputBuffer.hasRemaining()) output.put(inputBuffer.get())
        output.flip()
    }

    private fun highPass(
        channel: Int,
        x: Float,
    ): Float {
        val i = 4 * channel
        val y = b0 * x + b1 * past[i] + b0 * past[i + 1] - a1 * past[i + 2] - a2 * past[i + 3]
        past[i + 1] = past[i]
        past[i] = x
        past[i + 3] = past[i + 2]
        past[i + 2] = y
        return y
    }

    /** 3:1 above the threshold, bent in over the knee, and the makeup. */
    private fun gainFor(power: Float): Float {
        val over = 10 * log10(max(power, 1e-10f)) - THRESHOLD_DB
        val turn = 1 / RATIO - 1
        val db =
            when {
                over <= -KNEE_DB / 2 -> 0f
                over >= KNEE_DB / 2 -> turn * over
                else -> turn * (over + KNEE_DB / 2).pow(2) / (2 * KNEE_DB)
            }
        return MAKEUP * 10f.pow(db / 20)
    }

    private fun forget() {
        past.fill(0f)
        power = 0f
        gain = MAKEUP
        step = 0f
        untilNext = 0
        reduction = 1f
    }

    override fun onFlush() = forget()

    override fun onReset() {
        forget()
        channels = 0
    }

    private companion object {
        const val FULL = 32768f
        const val HIGHPASS_HZ = 80.0
        const val THRESHOLD_DB = -30f
        const val RATIO = 3f
        const val KNEE_DB = 9f
        const val ATTACK_S = 0.01f
        const val RELEASE_S = 0.25f
        const val LIMITER_RELEASE_S = 0.1f

        /** 8 dB. */
        const val MAKEUP = 2.5119f

        /** Frames between two looks at the gain. */
        const val EVERY = 16
    }
}
