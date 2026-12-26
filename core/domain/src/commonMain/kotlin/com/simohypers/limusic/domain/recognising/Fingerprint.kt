package com.simohypers.limusic.domain.recognising

import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.zip.CRC32
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.sin

// The peaks of a sound's spectrum, after SongRec (https://github.com/marin-m/SongRec, GPL-3.0).

const val HEARD_RATE = 16_000
private const val WINDOW = 2048
private const val STEP = 128
private const val BINS = WINDOW / 2 + 1

data class Peak(
    val pass: Int,
    val magnitude: Int,
    val bin: Int,
)

/** [samples] heard and their peaks in four bands: 250, 520, 1450 and 3500 Hz up to 5500. */
class Fingerprint(
    val samples: Int,
    val bands: List<List<Peak>>,
) {
    /** The form the service reads. */
    fun encode(): ByteArray {
        val body = ByteArrayOutputStream()
        bands.forEachIndexed { i, peaks ->
            if (peaks.isEmpty()) return@forEachIndexed
            val band = ByteArrayOutputStream()
            var pass = 0
            for (peak in peaks) {
                if (peak.pass - pass >= 255) {
                    band.write(0xff)
                    band.write(little(4) { putInt(peak.pass) })
                    pass = peak.pass
                }
                band.write(peak.pass - pass)
                band.write(little(4) { putShort(peak.magnitude.toShort()).putShort(peak.bin.toShort()) })
                pass = peak.pass
            }
            body.write(little(8) { putInt(0x60030040 + i).putInt(band.size()) })
            body.write(band.toByteArray())
            body.write(ByteArray((4 - band.size() % 4) % 4))
        }
        val size = body.size() + 8
        val rest =
            little(48 + body.size()) {
                putInt(size).putInt(0x94119c00.toInt())
                putInt(0).putInt(0).putInt(0)
                putInt(3 shl 27) // 16 kHz
                putInt(0).putInt(0)
                putInt(samples + HEARD_RATE * 24 / 100).putInt((15 shl 19) + 0x40000)
                putInt(0x40000000).putInt(size)
                put(body.toByteArray())
            }
        val crc = CRC32().apply { update(rest) }.value.toInt()
        return little(8 + rest.size) { putInt(0xcafe2580.toInt()).putInt(crc).put(rest) }
    }

    private fun little(
        size: Int,
        fill: ByteBuffer.() -> Unit,
    ): ByteArray = ByteBuffer.allocate(size).order(ByteOrder.LITTLE_ENDIAN).apply(fill).array()
}

/** Nothing worth asking about: a muted microphone, an empty room. */
fun isSilence(sound: ShortArray): Boolean = sound.all { it in -49..49 }

/** The fingerprint of [sound], mono at [HEARD_RATE]. */
fun fingerprint(sound: ShortArray): Fingerprint {
    val spectra = Array(256) { FloatArray(BINS) }
    val spread = Array(256) { FloatArray(BINS) }
    val bands = List(4) { mutableListOf<Peak>() }
    val re = DoubleArray(WINDOW)
    val im = DoubleArray(WINDOW)
    for (k in 0 until sound.size / STEP) {
        val from = (k + 1) * STEP - WINDOW
        for (i in 0 until WINDOW) {
            re[i] = if (from + i < 0) 0.0 else sound[from + i] * HANN[i]
            im[i] = 0.0
        }
        fft(re, im)
        val now = spectra[k and 255]
        for (b in 0 until BINS) now[b] = max((re[b] * re[b] + im[b] * im[b]) / (1 shl 17), 1e-10).toFloat()
        val wide = spread[k and 255]
        for (b in 0 until BINS) wide[b] = if (b <= BINS - 3) maxOf(now[b], now[b + 1], now[b + 2]) else now[b]
        for (back in PASSES_BACK) {
            val former = spread[(k - back) and 255]
            for (b in 0 until BINS) former[b] = max(former[b], wide[b])
        }
        val done = k + 1
        if (done >= 46) peaks(spectra[(done - 46) and 255], spread, done, bands)
    }
    return Fingerprint(sound.size, bands)
}

private val HANN = DoubleArray(WINDOW) { 0.5 - 0.5 * cos(2 * PI * (it + 1) / (WINDOW + 1)) }
private val PASSES_BACK = intArrayOf(1, 3, 6)
private val BINS_AROUND = intArrayOf(-10, -7, -4, -3, 1, 2, 5, 8)
private val PASSES_AROUND = intArrayOf(-53, -45, 165, 172, 179, 186, 193, 200, 214, 221, 228, 235, 242, 249)

private fun peaks(
    then: FloatArray,
    spread: Array<FloatArray>,
    done: Int,
    bands: List<MutableList<Peak>>,
) {
    val near = spread[(done - 49) and 255]
    for (b in 10..1014) {
        val value = then[b]
        if (value < 1f / 64 || value < near[b - 1]) continue
        if (BINS_AROUND.any { near[b + it] >= value }) continue
        if (PASSES_AROUND.any { spread[(done + it) and 255][b - 1] >= value }) continue
        val at = loudness(then[b])
        val before = loudness(then[b - 1])
        val after = loudness(then[b + 1])
        val bend = at * 2 - before - after
        val bin = b * 64 + if (bend > 0) ((after - before) * 32 / bend).toInt() else 0
        val band =
            when ((bin * (HEARD_RATE / 2.0 / 1024 / 64)).toInt()) {
                in 250..519 -> 0
                in 520..1449 -> 1
                in 1450..3499 -> 2
                in 3500..5500 -> 3
                else -> continue
            }
        bands[band] += Peak(done - 46, at.toInt(), bin)
    }
}

private fun loudness(value: Float): Double = max(ln(value.toDouble()), 1.0 / 64) * 1477.3 + 6144

private val COS = DoubleArray(WINDOW / 2) { cos(2 * PI * it / WINDOW) }
private val SIN = DoubleArray(WINDOW / 2) { -sin(2 * PI * it / WINDOW) }

/** In place, [WINDOW] long. */
private fun fft(
    re: DoubleArray,
    im: DoubleArray,
) {
    var j = 0
    for (i in 1 until WINDOW) {
        var bit = WINDOW shr 1
        while (j and bit != 0) {
            j = j xor bit
            bit = bit shr 1
        }
        j = j xor bit
        if (i < j) {
            re[i] = re[j].also { re[j] = re[i] }
            im[i] = im[j].also { im[j] = im[i] }
        }
    }
    var size = 2
    while (size <= WINDOW) {
        val half = size / 2
        val stride = WINDOW / size
        for (start in 0 until WINDOW step size) {
            for (n in 0 until half) {
                val a = start + n
                val b = a + half
                val c = COS[n * stride]
                val s = SIN[n * stride]
                val x = re[b] * c - im[b] * s
                val y = re[b] * s + im[b] * c
                re[b] = re[a] - x
                im[b] = im[a] - y
                re[a] += x
                im[a] += y
            }
        }
        size *= 2
    }
}
