package com.simohypers.limusic.domain.views

import kotlinx.coroutines.flow.StateFlow
import kotlinx.serialization.Serializable

/** Something there may be a count for. */
data class Counted(
    val id: String,
    val title: String,
    /** A song's album, whose page has the plays of all its versions together. Null for a video. */
    val album: String?,
)

/** "42M", and whether those are [plays], a song's on its album, or a video's views. */
@Serializable
data class Count(
    val figure: String,
    val plays: Boolean,
)

/** How often things were played, for the lists that come without it (docs/xrnzic/views.md). */
interface Views {
    /** By video, the figure as YouTube shortens it ("1.8B"). */
    val counts: StateFlow<Map<String, Count>>

    /** Asks for the count of something on screen, unless it is known. */
    fun want(what: Counted)
}
