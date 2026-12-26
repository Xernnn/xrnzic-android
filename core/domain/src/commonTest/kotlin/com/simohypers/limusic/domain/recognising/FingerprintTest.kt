package com.simohypers.limusic.domain.recognising

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.double
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.File
import java.util.Base64
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class FingerprintTest {
    /** The file laptop xrnzic keeps an identical copy of. */
    private val sample = Json.parseToJsonElement(File("../../docs/xrnzic/rec-sample.json").readText()).jsonObject

    private fun ints(array: JsonElement) = array.jsonArray.map { it.jsonPrimitive.int }

    private fun peaks(bands: JsonArray) = bands.map { band -> band.jsonArray.map { p -> ints(p).let { Peak(it[0], it[1], it[2]) } } }

    private fun sound(): ShortArray {
        val made = sample.getValue("sound").jsonObject
        val rate = made.getValue("rate").jsonPrimitive.int
        val notes = ints(made.getValue("notes"))
        val voices = made.getValue("voices").jsonArray.map { it.jsonArray[0].jsonPrimitive.int to it.jsonArray[1].jsonPrimitive.double }
        var seed = made.getValue("seed").jsonPrimitive.int.toLong()
        return ShortArray(made.getValue("samples").jsonPrimitive.int) { i ->
            val t = i.toDouble() / rate
            val k = floor(8 * t).toInt()
            val u = 8 * t - k
            var v = voices.sumOf { (m, g) -> g * sin(2 * PI * notes[(7 * k + m) % 15] * t) * exp(-4 * u) }
            seed = (seed * 1103515245 + 12345) and 0x7fffffff
            v += ((seed shr 16) / 16384.0 - 1) * 0.05
            floor(v * 7000 + 0.5).toInt().toShort()
        }
    }

    @Test
    fun theSampleSoundHasTheSamplesPeaks() {
        val made = sample.getValue("sound").jsonObject
        val sound = sound()
        val at = made.getValue("first_at").jsonPrimitive.int
        val first = ints(made.getValue("first"))
        assertTrue(first.indices.all { abs(first[it] - sound[at + it]) <= 1 }, "the sound itself")
        val want = peaks(sample.getValue("peaks").jsonArray)
        val got = fingerprint(sound).bands

        fun Peak.near(others: List<Peak>) = others.any { it.pass == pass && abs(it.bin - bin) <= 2 && abs(it.magnitude - magnitude) <= 3 }
        val all = want.sumOf { it.size }
        val missing = want.indices.sumOf { b -> want[b].count { !it.near(got[b]) } }
        val extra = want.indices.sumOf { b -> got[b].count { !it.near(want[b]) } }
        assertTrue(missing <= all * 0.03, "$missing of $all missing")
        assertTrue(extra <= all * 0.03, "$extra more than $all")
    }

    @Test
    fun itIsWrittenAsTheServiceReadsIt() {
        val small = sample.getValue("encoding").jsonObject
        val print = Fingerprint(small.getValue("samples").jsonPrimitive.int, peaks(small.getValue("peaks").jsonArray))
        assertEquals(small.getValue("base64").jsonPrimitive.content, Base64.getEncoder().encodeToString(print.encode()))
    }

    @Test
    fun silenceIsNotAsked() {
        assertTrue(isSilence(shortArrayOf(0, 49, -49)))
        assertFalse(isSilence(shortArrayOf(0, -50)))
        assertFalse(isSilence(shortArrayOf(Short.MIN_VALUE)))
    }
}
