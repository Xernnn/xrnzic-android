package com.simohypers.limusic.domain.twins

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.log2
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

const val SOUND_RATE = 16_000

/** One channel at [SOUND_RATE], read as it is needed: a quarter of an hour is 14 million of them. */
interface Sound {
    val size: Int

    operator fun get(i: Int): Float
}

/** What [align] goes by: a row of twelve tones every [STEP_MS], a row of eight rises every 10 ms. */
class Heard internal constructor(
    internal val tones: FloatArray,
    internal val rises: FloatArray,
) {
    internal val steps get() = tones.size / TONES
}

internal const val TONES = 12
internal const val BANDS = 8

/** A step of the coarse look: 200 ms, each four windows of 256 ms. */
internal const val STEP_MS = 200L
private const val STEP = SOUND_RATE / 5
private const val WINDOW = 4096
private const val WINDOWS = 4

/** The fine look: eight bands every 10 ms. */
private const val FINE = SOUND_RATE / 100
private const val FINE_WINDOW = 512
private val EDGES = intArrayOf(3, 6, 10, 16, 26, 42, 68, 110, 180)

fun hear(sound: Sound) = Heard(tones(sound), rises(sound))

/**
 * How loud each of the twelve tones is, every step: what it has more of than the rest of the track, so
 * that two recordings of other instruments still compare.
 */
private fun tones(sound: Sound): FloatArray {
    val reach = WINDOW + (WINDOWS - 1) * STEP / WINDOWS
    if (sound.size < reach) return FloatArray(0)
    val n = (sound.size - reach) / STEP + 1
    val fft = Fft(WINDOW)
    val toneOf =
        IntArray(WINDOW / 2 + 1) { bin ->
            val hz = bin.toDouble() * SOUND_RATE / WINDOW
            if (hz in 110.0..3520.0) (TONES * log2(hz / 440)).roundToInt().mod(TONES) else -1
        }
    val list = FloatArray(n * TONES)
    for (i in 0 until n) {
        for (w in 0 until WINDOWS) {
            fft.load(sound, i * STEP + w * STEP / WINDOWS)
            for (bin in toneOf.indices) {
                val tone = toneOf[bin]
                if (tone >= 0) list[i * TONES + tone] += ln(1 + 20 * fft.loudness(bin)) / WINDOWS
            }
        }
        var mean = 0f
        for (t in 0 until TONES) mean += list[i * TONES + t] / TONES
        for (t in 0 until TONES) list[i * TONES + t] -= mean
    }
    for (t in 0 until TONES) {
        var mean = 0.0
        for (i in 0 until n) mean += list[i * TONES + t].toDouble() / n
        for (i in 0 until n) list[i * TONES + t] -= mean.toFloat()
    }
    for (i in 0 until n) {
        var long = 0f
        for (t in 0 until TONES) long += list[i * TONES + t] * list[i * TONES + t]
        long = sqrt(long)
        // Silence is like nothing.
        val scale = if (long > 0.2f) 1 / long else 0f
        for (t in 0 until TONES) list[i * TONES + t] *= scale
    }
    return list
}

/** How much louder each band got, every 10 ms: where notes and drums begin. */
private fun rises(sound: Sound): FloatArray {
    if (sound.size < FINE_WINDOW) return FloatArray(0)
    val n = (sound.size - FINE_WINDOW) / FINE + 1
    val fft = Fft(FINE_WINDOW)
    val list = FloatArray(n * BANDS)
    val before = FloatArray(BANDS)
    for (i in 0 until n) {
        fft.load(sound, i * FINE)
        for (b in 0 until BANDS) {
            var sum = 0f
            for (bin in EDGES[b] until EDGES[b + 1]) sum += fft.loudness(bin)
            val now = ln(1 + 20 * sum)
            if (i > 0) list[i * BANDS + b] = max(0f, now - before[b])
            before[b] = now
        }
    }
    return list
}

/** The spectrum of [n] samples under a Hann window. */
private class Fft(
    private val n: Int,
) {
    private val window = FloatArray(n) { (0.5 - 0.5 * cos(2 * PI * it / (n - 1))).toFloat() }
    private val cosines = FloatArray(n / 2) { cos(2 * PI * it / n).toFloat() }
    private val sines = FloatArray(n / 2) { -sin(2 * PI * it / n).toFloat() }
    private val turned = IntArray(n).also { for (i in 1 until n) it[i] = it[i shr 1] shr 1 or if (i and 1 == 1) n shr 1 else 0 }
    private val re = FloatArray(n)
    private val im = FloatArray(n)

    fun loudness(bin: Int) = sqrt(re[bin] * re[bin] + im[bin] * im[bin])

    fun load(
        sound: Sound,
        from: Int,
    ) {
        for (i in 0 until n) {
            re[turned[i]] = sound[from + i] * window[i]
            im[i] = 0f
        }
        var half = 1
        while (half < n) {
            val stride = n / (2 * half)
            for (start in 0 until n step 2 * half) {
                for (k in 0 until half) {
                    val a = start + k
                    val b = a + half
                    val c = cosines[k * stride]
                    val s = sines[k * stride]
                    val x = re[b] * c - im[b] * s
                    val y = re[b] * s + im[b] * c
                    re[b] = re[a] - x
                    im[b] = im[a] - y
                    re[a] += x
                    im[a] += y
                }
            }
            half *= 2
        }
    }
}
