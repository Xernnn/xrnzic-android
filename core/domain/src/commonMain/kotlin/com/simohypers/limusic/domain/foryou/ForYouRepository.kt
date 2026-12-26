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

    /** Saves [songs] as a private playlist of the account, or on this phone when signed out; null when that failed. */
    suspend fun savePlaylist(
        title: String,
        songs: List<Track>,
    ): SavedPlaylist?

    /** Copies YouTube's playlist [id] to one on this phone, which counts as taste from then on. */
    suspend fun copyPlaylist(id: String): Long?

    /** The mixes with where they come from, for linked devices. */
    val made: StateFlow<ForYou?>

    /** Mixes a linked device made: kept, and shown at once, when they are newer than the ones here. */
    suspend fun receive(theirs: ForYou)
}

sealed interface SavedPlaylist {
    data class InAccount(
        val id: String,
    ) : SavedPlaylist

    data class OnPhone(
        val id: Long,
    ) : SavedPlaylist
}
