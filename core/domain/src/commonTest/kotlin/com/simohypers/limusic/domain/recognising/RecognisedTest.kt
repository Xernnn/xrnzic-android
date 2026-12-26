package com.simohypers.limusic.domain.recognising

import com.simohypers.limusic.domain.data.model.browse.album.Track
import com.simohypers.limusic.domain.data.model.searchResult.songs.Artist
import kotlin.test.Test
import kotlin.test.assertEquals

class RecognisedTest {
    private fun song(
        id: String,
        title: String,
        artist: String,
    ) = Track(null, listOf(Artist(null, artist)), null, null, true, false, null, null, title, id, null, null, null, null)

    @Test
    fun theSearchLeavesTheVersionOut() {
        assertEquals("Ann Bell Rain", NamedSong("Rain (2022 Remaster)", "Ann Bell").query())
        assertEquals("Ann Bell Rain", NamedSong("Rain [Live at Home]", "Ann Bell").query())
        assertEquals("Ann Bell Rain (Alive)", NamedSong("Rain (Alive)", "Ann Bell").query())
        assertEquals("Ann Bell (Live) Rain", NamedSong("(Live) Rain", "Ann Bell").query())
    }

    @Test
    fun theSongItIsComesFirst() {
        val found = listOf(song("a", "Rain", "Cover Band"), song("b", "Mưa", "Ánh Bell"), song("c", "Mưa", "Ánh Bell"))
        assertEquals(listOf("b", "a", "c"), NamedSong("MUA (Remastered 2011)", "anh bell & Co").bestFirst(found).map { it.videoId })
    }

    @Test
    fun onlyTheFirstFiveAreLookedAt() {
        val found = List(5) { song("$it", "Other", "Someone") } + song("x", "Rain", "Ann Bell")
        assertEquals("0", NamedSong("Rain", "Ann Bell").bestFirst(found).first().videoId)
    }

    @Test
    fun aSongHeardAgainMovesUp() {
        val kept = List(50) { song("$it", "Song $it", "Ann Bell") }
        val now = withHeard(kept, kept[7])
        assertEquals(50, now.size)
        assertEquals(listOf("7", "0", "1"), now.take(3).map { it.videoId })
        assertEquals("48", withHeard(kept, song("new", "New", "Ann Bell")).last().videoId)
    }
}
