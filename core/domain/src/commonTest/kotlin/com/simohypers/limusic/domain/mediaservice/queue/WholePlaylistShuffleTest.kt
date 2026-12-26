package com.simohypers.limusic.domain.mediaservice.queue

import com.simohypers.limusic.domain.data.model.browse.album.Track
import com.simohypers.limusic.domain.mediaservice.handler.ShuffleMode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Limusic #77: shuffle mixed only the songs after the chosen one. */
class WholePlaylistShuffleTest {
    private fun song(id: String) =
        Track(
            album = null,
            artists = null,
            duration = null,
            durationSeconds = null,
            isAvailable = true,
            isExplicit = false,
            likeStatus = null,
            thumbnails = null,
            title = id,
            videoId = id,
            videoType = null,
            category = null,
            feedbackTokens = null,
            resultType = null,
        )

    private val all = (0 until 12).map { "t$it" }

    private fun playlistFrom(start: Int) =
        QueueState().apply {
            startTracks(all.map(::song), start, "PLsample", "Sample", shuffle = false, sticky = false, whole = false, positionMs = 0)
        }

    private fun QueueState.ahead() = items.drop(current + 1).map { it.videoId }

    @Test
    fun theSongsBeforeTheChosenOneAreMixedInToo() {
        val q = playlistFrom(9)
        q.setShuffle(ShuffleMode.On, whole = false)
        assertEquals("t9", q.items[q.current].videoId)
        assertEquals((all - "t9").toSet(), q.ahead().toSet())
        assertEquals(12, q.items.size)
    }

    @Test
    fun whatWasPlayedStaysBehind() {
        val q = playlistFrom(5)
        q.seekTo(6)
        q.seekTo(7)
        q.setShuffle(ShuffleMode.On, whole = false)
        assertEquals("t7", q.items[q.current].videoId)
        assertEquals(listOf("t5", "t6"), q.items.take(q.current).map { it.videoId })
        assertEquals((all - setOf("t5", "t6", "t7")).toSet(), q.ahead().toSet())
    }

    @Test
    fun playNextStillPlaysNext() {
        val q = playlistFrom(9)
        q.insertQueued(listOf(song("mine")), next = true, from = null, dedupe = false, whole = false)
        q.setShuffle(ShuffleMode.On, whole = false)
        assertEquals("mine", q.ahead().first())
    }

    @Test
    fun turningItOffGivesThePlaylistBack() {
        val q = playlistFrom(9)
        q.setShuffle(ShuffleMode.On, whole = false)
        q.setShuffle(ShuffleMode.Off, whole = false)
        assertEquals(all, q.items.map { it.videoId })
        assertEquals("t9", q.items[q.current].videoId)
    }

    @Test
    fun aNewQueueForgetsWhatTheLastOnePlayed() {
        val q = playlistFrom(0)
        q.seekTo(1)
        q.startTracks(all.map(::song), 9, "PLsample", "Sample", shuffle = false, sticky = false, whole = false, positionMs = 0)
        q.setShuffle(ShuffleMode.On, whole = false)
        assertTrue("t0" in q.ahead())
    }
}
