package com.simohypers.limusic.domain.foryou

import com.simohypers.limusic.domain.data.model.browse.album.Track
import kotlinx.coroutines.flow.StateFlow

interface ForYouRepository {
    /** Discover and the mixes last made; empty until there are some. Kept across starts. */
    val mixes: StateFlow<List<Mix>>

    /** A new set is being made. */
    val making: StateFlow<Boolean>

    /** What is out of sight, read before the first screen shows. */
    val hiding: StateFlow<Hiding>

    /** Home is up: makes today's mixes in the background unless they are there. */
    fun update()

    /** Refresh: draws other songs to ask about. */
    fun redraw()

    /** What can be picked as taste: the account's playlists and the ones on this phone. */
    suspend fun library(): List<TasteList>

    /** Keeps [songs] as a playlist on this phone; its id, or null when that failed. */
    suspend fun keepAsPlaylist(
        title: String,
        songs: List<Track>,
        cover: String? = null,
    ): Long?

    /** Copies YouTube's playlist [id] to one on this phone, which counts as taste from then on. */
    suspend fun copyPlaylist(id: String): Long?
}
