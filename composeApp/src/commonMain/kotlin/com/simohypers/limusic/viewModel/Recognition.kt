package com.simohypers.limusic.viewModel

import com.simohypers.limusic.domain.recognising.ASK_AFTER_SECONDS
import com.simohypers.limusic.domain.recognising.Answer
import com.simohypers.limusic.domain.recognising.HEARD_RATE
import com.simohypers.limusic.domain.recognising.isSilence
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.buffer
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.mapNotNull

/**
 * Asks [ask] about all of [sound] so far after 4, 8 and 12 seconds, until it knows the song. The
 * sound goes on being heard meanwhile.
 */
suspend fun recognise(
    sound: Flow<ShortArray>,
    ask: suspend (ShortArray) -> Answer,
): Answer {
    val heard = ShortArray(ASK_AFTER_SECONDS.last() * HEARD_RATE)
    var size = 0
    var turn = 0
    var last: Answer = Answer.NotKnown
    return sound
        .buffer(Channel.UNLIMITED)
        .mapNotNull { chunk ->
            val room = minOf(chunk.size, heard.size - size)
            chunk.copyInto(heard, size, 0, room)
            size += room
            if (size < ASK_AFTER_SECONDS[turn] * HEARD_RATE) return@mapNotNull null
            turn++
            val soFar = heard.copyOf(size)
            last = if (isSilence(soFar)) Answer.NotKnown else ask(soFar)
            last.takeIf { it is Answer.Known || turn == ASK_AFTER_SECONDS.size }
        }.firstOrNull() ?: last
}
