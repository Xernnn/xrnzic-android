package com.simohypers.limusic.domain.skipping

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PartsTest {
    @Serializable
    private class Case(
        val name: String,
        val length: Double,
        val answer: List<Marked>,
        val parts: List<List<Double>>,
    )

    @Serializable
    private class Sample(
        val cases: List<Case>,
    )

    /** The file laptop xrnzic keeps an identical copy of. */
    @Test
    fun theSamplesPartsComeOut() {
        val json = Json { ignoreUnknownKeys = true }
        val sample = json.decodeFromString<Sample>(File("../../docs/xrnzic/skip-sample.json").readText())
        assertTrue(sample.cases.size > 5)
        sample.cases.forEach { case ->
            assertEquals(case.parts, partsOf(case.answer, case.length).map { listOf(it.start, it.end) }, case.name)
        }
    }

    private val parts = listOf(Part(0.0, 10.0), Part(60.0, 70.0), Part(190.0, 200.0))
    private val jumper = PartJumper()

    private fun at(
        pos: Double,
        holding: Boolean = false,
    ) = jumper.at(pos, 0.05, parts, 200.0, holding)

    /** Plays from [from] on, and returns the first jump. */
    private fun play(
        from: Double,
        to: Double,
    ): Double? {
        var pos = from
        while (pos < to) {
            at(pos)?.let { return it }
            pos += 0.05
        }
        return null
    }

    @Test
    fun playingIntoAPartJumpsOverItOnce() {
        assertEquals(10.0, at(0.02))
        // The seek fell short.
        assertNull(play(9.0, 59.9))
        assertEquals(70.0, play(59.95, 61.0))
        assertFalse(jumper.ended)
    }

    @Test
    fun aPartToTheEndLeavesTheSongToFinish() {
        at(0.02)
        assertNull(at(150.0))
        assertEquals(199.8, play(189.9, 191.0)!!, 0.001)
        assertTrue(jumper.ended)
        assertNull(play(199.8, 200.0))
    }

    @Test
    fun seekingIntoAPartPlaysItUntilItIsLeft() {
        at(0.02)
        play(10.0, 30.0)
        assertNull(play(65.0, 72.0))
        // Sought back to before it: it counts again.
        assertNull(at(50.0))
        assertEquals(70.0, play(59.0, 61.0))
    }

    @Test
    fun backAtTheStartEveryPartCountsAgain() {
        assertEquals(10.0, at(0.02))
        play(10.0, 60.1)
        assertNull(play(70.0, 80.0))
        assertEquals(10.0, at(0.1))
        assertEquals(70.0, play(59.0, 61.0))
    }

    @Test
    fun aSongTakenUpInsideAPartPlaysOn() {
        assertNull(play(63.0, 69.0))
    }

    @Test
    fun anAnswerThatComesLateStillJumps() {
        assertNull(jumper.at(0.02, 0.05, emptyList(), 200.0))
        assertNull(jumper.at(1.0, 1.0, emptyList(), 200.0))
        assertEquals(10.0, jumper.at(2.0, 1.0, parts, 200.0))
    }

    @Test
    fun aTickASecondLateIsPlaying() {
        jumper.at(0.5, 1.0, emptyList(), 200.0)
        for (pos in 1..59) assertNull(jumper.at(pos + 0.5, 1.0, parts.drop(1), 200.0))
        assertEquals(70.0, jumper.at(60.5, 1.0, parts.drop(1), 200.0))
    }

    @Test
    fun aSongThatFadedInWasHeardFromItsStart() {
        // The first position is still the song going out.
        assertNull(jumper.at(180.0, 0.05, parts, 0.0, fadingIn = true))
        assertNull(jumper.at(0.9, 0.05, parts, 0.0, fadingIn = true))
        assertNull(jumper.at(4.0, 0.05, parts, 0.0, fadingIn = true))
        assertEquals(10.0, at(4.05))
    }

    @Test
    fun aSeekThatCutsTheFadeShortIsStillASeek() {
        assertNull(jumper.at(0.9, 0.05, parts, 0.0, fadingIn = true))
        assertNull(at(6.0))
    }

    @Test
    fun heldItFollowsAlongWithoutJumping() {
        assertNull(at(0.02, holding = true))
        assertNull(at(0.07, holding = true))
        assertEquals(10.0, at(0.12))
    }
}
