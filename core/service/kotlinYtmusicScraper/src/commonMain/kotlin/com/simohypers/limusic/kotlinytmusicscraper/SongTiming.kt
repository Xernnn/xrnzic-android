package com.simohypers.limusic.kotlinytmusicscraper

import com.simohypers.limusic.logger.Logger
import kotlin.time.TimeSource

/** Logs how long one [step] on the way to a song's first sound took. */
internal inline fun <T> timed(
    step: String,
    block: () -> T,
): T {
    val start = TimeSource.Monotonic.markNow()
    try {
        return block()
    } finally {
        Logger.i("SongTiming", "$step: ${start.elapsedNow().inWholeMilliseconds} ms")
    }
}
