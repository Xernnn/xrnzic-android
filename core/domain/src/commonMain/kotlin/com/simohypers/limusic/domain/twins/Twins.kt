package com.simohypers.limusic.domain.twins

import com.simohypers.limusic.domain.data.entities.LyricsEntity
import com.simohypers.limusic.domain.data.model.browse.album.Track
import kotlinx.coroutines.flow.SharedFlow

/**
 * A song and its music video hold the same words at other moments: the video has an intro, a break, or is
 * another performance. YouTube rarely says where, so the app listens to both once and keeps what it finds
 * (docs/xrnzic/twins.md).
 */
interface Twins {
    /** A video whose moments were found just now. */
    val learnt: SharedFlow<String>

    /** [row] with what was learnt of it and its other version, when YouTube doesn't say where they meet. */
    fun fill(row: Track): Track

    /** Have both versions listened to, unless that was done or just failed. */
    fun ask(row: Track)
}

/** Where a track's sound comes from: the player's caches, or the network. */
interface TrackSound {
    /** What [hear] makes of it, null when it is [seconds] long or longer. Throws when it can't be had. */
    suspend fun <T : Any> of(
        videoId: String,
        seconds: Int,
        hear: (Sound) -> T,
    ): T?
}

/** The song's lyrics on its video for as long as nobody knows when the video sings them: without times. */
fun LyricsEntity.untimed(videoId: String): LyricsEntity =
    copy(
        videoId = videoId,
        syncType = if (syncType == null) null else "UNSYNCED",
        lines = lines?.map { it.copy(startTimeMs = "0", endTimeMs = "0", words = it.words.unstamped(), background = it.background?.unstamped()) },
        limusicId = null,
        revision = null,
    )

private val STAMP = Regex("""<\d{1,2}:\d{2}\.\d{2,3}>""")
private val SPACES = Regex(" {2,}")

private fun String.unstamped() = if ('<' in this) replace(STAMP, "").replace(SPACES, " ").trim() else this
