package com.simohypers.limusic.media3.exoplayer

import androidx.annotation.OptIn
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import org.junit.Assert.assertEquals
import org.junit.Test
import java.lang.reflect.Proxy

/** Limusic #165: a stop from a car went to the ExoPlayer alone, and the app still counted as playing. */
@OptIn(UnstableApi::class)
class MediaStopTest {
    private var stopped = 0
    private val exo =
        Proxy.newProxyInstance(Player::class.java.classLoader, arrayOf(Player::class.java)) { _, method, _ ->
            if (method.name == "stop") stopped++
            null
        } as Player

    private fun provider(handles: Boolean) =
        object : DelegatingForwardingPlayer.PlaylistNavigationProvider {
            var stops = 0

            override fun hasNextMediaItem() = false

            override fun hasPreviousMediaItem() = false

            override fun seekToNext() = Unit

            override fun seekToPrevious() = Unit

            override fun play() = Unit

            override fun pause() = Unit

            override fun setPlayWhenReady(playWhenReady: Boolean) = Unit

            override fun stop(): Boolean {
                stops++
                return handles
            }
        }

    @Test
    fun aControllersStopIsTheAdaptersToAnswer() {
        val nav = provider(handles = true)
        DelegatingForwardingPlayer(exo).apply { playlistNavigationProvider = nav }.stop()
        assertEquals(1, nav.stops)
        assertEquals(0, stopped)
    }

    @Test
    fun whileCastingTheStopGoesThrough() {
        DelegatingForwardingPlayer(exo).apply { playlistNavigationProvider = provider(handles = false) }.stop()
        assertEquals(1, stopped)
    }
}
