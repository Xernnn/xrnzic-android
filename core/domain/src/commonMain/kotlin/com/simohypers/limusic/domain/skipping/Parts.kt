package com.simohypers.limusic.domain.skipping

import com.simohypers.limusic.domain.manager.DataStoreManager
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable

// The parts of a video that aren't music, as docs/xrnzic/skipping.md has them. Times are seconds.

/** The kinds asked for. An intro or an outro is music in a song. */
val SKIPPED_CATEGORIES = listOf("music_offtopic", "sponsor", "selfpromo", "interaction")

private const val SWITCH_KEY = "xrnzic_skip_parts"

/** On until switched off. */
fun DataStoreManager.skipsParts(): Flow<Boolean> = getString(SWITCH_KEY).map { it != "false" }

suspend fun DataStoreManager.setSkipsParts(on: Boolean) = putString(SWITCH_KEY, on.toString())

/** One stretch as SponsorBlock marks it. */
@Serializable
data class Marked(
    val category: String = "",
    val actionType: String = "",
    val segment: List<Double> = emptyList(),
    val videoDuration: Double = 0.0,
)

data class Part(
    val start: Double,
    val end: Double,
)

/** What to jump over in a song [length] long; 0 while that isn't known. */
fun partsOf(
    marked: List<Marked>,
    length: Double,
): List<Part> {
    val known = length > 0
    val joined = mutableListOf<Part>()
    marked
        .filter { it.actionType == "skip" && it.category in SKIPPED_CATEGORIES && it.segment.size == 2 }
        .filterNot { known && it.videoDuration > 0 && kotlin.math.abs(it.videoDuration - length) > 2 }
        .map { Part(it.segment[0], it.segment[1]) }
        .filter { it.start >= 0 && it.end > it.start }
        .sortedBy { it.start }
        .forEach { part ->
            val last = joined.lastOrNull()
            if (last != null && part.start - last.end < 1) {
                joined[joined.lastIndex] = last.copy(end = maxOf(last.end, part.end))
            } else {
                joined += part
            }
        }
    val parts = joined.filter { it.end - it.start >= 1 }.map { if (it.start < 0.5) it.copy(start = 0.0) else it }
    if (known && parts.sumOf { it.end - it.start } > 0.8 * length) return emptyList()
    return parts.map { if (known && it.end >= length - 1.5) it.copy(end = length) else it }
}

/** How far before the end a jump to it lands: the rest plays out, so repeat, crossfade and the queue do as always. */
private const val LEFT_TO_PLAY = 0.2

/** One play's jumps. It is fed the position while playing and says where to go. */
class PartJumper {
    private var last: Double? = null

    /** Where the last seek landed; null when the song has only played on from its start. */
    private var landed: Double? = null
    private val jumped = mutableSetOf<Double>()

    /** It jumped to the song's end: what is heard after that is no skip of the listener's. */
    var ended = false
        private set

    /**
     * The song is at [pos], [wall] real seconds after the last call. Returns the second to seek to.
     * With [holding] it only follows along. A song [fadingIn] is heard from its start, whatever its
     * first positions say: one of them can still be the song going out.
     */
    fun at(
        pos: Double,
        wall: Double,
        parts: List<Part>,
        length: Double,
        holding: Boolean = false,
        fadingIn: Boolean = false,
    ): Double? {
        val before = last
        last = pos
        if (fadingIn) {
            landed = null
            return null
        }
        // As wide as Listen's: a late tick with the screen off, or double speed, is still playing.
        val sought = before != null && (pos - before < -0.3 || pos - before > 1.0 + wall * 2.5)
        val fromStart = pos < 0.5 + wall * 2.5
        when {
            // Back at the start: a new play.
            before != null && pos < before && sought && fromStart -> {
                jumped.clear()
                landed = null
                ended = false
            }
            sought || (before == null && !fromStart) -> landed = pos
        }
        if (holding) return null
        val part = parts.firstOrNull { pos >= it.start && pos < it.end } ?: return null
        // Sought into it, so it is wanted; or jumped already, and the seek fell short.
        if (landed?.let { it >= part.start && it < part.end } == true || part.start in jumped) return null
        val toEnd = length > 0 && part.end >= length
        val target = if (toEnd) length - LEFT_TO_PLAY else part.end
        if (target - pos < 0.3) return null
        jumped += part.start
        ended = toEnd
        last = target
        return target
    }
}
