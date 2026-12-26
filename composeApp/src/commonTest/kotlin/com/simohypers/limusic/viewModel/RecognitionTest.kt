package com.simohypers.limusic.viewModel

import com.simohypers.limusic.domain.recognising.Answer
import com.simohypers.limusic.domain.recognising.HEARD_RATE
import com.simohypers.limusic.domain.recognising.NamedSong
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals

class RecognitionTest {
    private val rain = Answer.Known(NamedSong("Rain", "Ann Bell"))
    private val asked = mutableListOf<Int>()

    private fun sound(level: Short): Flow<ShortArray> = flow { repeat(150) { emit(ShortArray(1_600) { level }) } }

    private fun seconds() = asked.map { it / HEARD_RATE }

    @Test
    fun itAsksWithAllThatWasHeardUntilTheSongIsKnown() =
        runBlocking {
            val answer =
                recognise(sound(500)) {
                    asked += it.size
                    if (asked.size == 2) rain else Answer.NotKnown
                }
            assertEquals(rain, answer)
            assertEquals(listOf(4, 8), seconds())
        }

    @Test
    fun twelveSecondsWithoutASongIsNotFound() =
        runBlocking {
            assertEquals(Answer.NotKnown, recognise(sound(500)) { Answer.NotKnown.also { _ -> asked += it.size } })
            assertEquals(listOf(4, 8, 12), seconds())
        }

    @Test
    fun aServiceThatFailedIsAskedAgain() =
        runBlocking {
            assertEquals(Answer.NoAnswer, recognise(sound(500)) { Answer.NoAnswer })
            assertEquals(rain, recognise(sound(500)) { if (asked.also { a -> a += it.size }.size == 3) rain else Answer.NoAnswer })
        }

    @Test
    fun silenceIsNeverSent() =
        runBlocking {
            assertEquals(Answer.NotKnown, recognise(sound(20)) { error("asked") })
        }
}
