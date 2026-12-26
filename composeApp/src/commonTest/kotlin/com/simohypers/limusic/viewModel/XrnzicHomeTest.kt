package com.simohypers.limusic.viewModel

import com.simohypers.limusic.domain.data.model.home.Content
import com.simohypers.limusic.domain.data.model.home.HomeItem
import com.simohypers.limusic.domain.foryou.HiddenPlaylist
import com.simohypers.limusic.domain.foryou.Hiding
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class XrnzicHomeTest {
    private fun card(
        title: String,
        playlistId: String? = null,
        videoId: String? = null,
        browseId: String? = null,
    ) = Content(null, null, null, null, playlistId, browseId, emptyList(), title, videoId, null)

    private fun shelf(
        title: String,
        vararg cards: Content,
    ) = HomeItem(cards.toList(), title)

    @Test
    fun anUntouchedHomeHidesChartsAndShowsTheListenersOwn() {
        val home = homeLayoutOf(null)
        listOf("title:Top songs Atlantis", "quick_picks", "trending", "new_releases", "community", "featured_playlists", "music_videos").forEach { assertTrue(home.hides(it), it) }
        listOf(FOR_YOU_SECTION, SHORTCUTS_SECTION, "listen_again", "forgotten").forEach { assertFalse(home.hides(it), it) }
    }

    @Test
    fun anArrangementMadeBeforeIsLeftAlone() {
        val mine = HomeLayout(order = listOf("trending", SHORTCUTS_SECTION), hidden = setOf("forgotten"))
        val home = homeLayoutOf(HomeLayout.encode(mine))
        assertEquals(mine, home)
        assertFalse(home.hides("trending"))
        assertFalse(home.hides("title:Top songs Atlantis"))
    }

    @Test
    fun editHomeShowsAChartAgainAndHidesIt() {
        val on = XRNZIC_HOME.show(listOf("title:Top songs Atlantis", "trending"), true)
        assertFalse(on.hides("title:Top songs Atlantis"))
        assertFalse(on.hides("trending"))
        assertTrue(on.hides("title:Top albums Atlantis"))
        assertEquals(on, homeLayoutOf(HomeLayout.encode(on)))
        assertTrue(on.show(listOf("title:Top songs Atlantis"), false).hides("title:Top songs Atlantis"))
    }

    @Test
    fun forYouLeadsUntilItIsMoved() {
        val sections = listOf("listen_again", FOR_YOU_SECTION, SHORTCUTS_SECTION)
        assertEquals(FOR_YOU_SECTION, HomeLayout(order = listOf("listen_again")).arrangeWithForYou(sections) { it }.first())
        assertEquals("listen_again", HomeLayout(order = listOf("listen_again", FOR_YOU_SECTION)).arrangeWithForYou(sections) { it }.first())
    }

    @Test
    fun automaticPlaylistsLeaveHomeButTheirSongsStay() {
        val home =
            listOf(
                shelf("Mixes", card("Mix 1", playlistId = "RDTMAK5uy_a"), card("Mix 2", playlistId = "VLRDCLAK5uy_b")),
                shelf("Both", card("Mix 3", playlistId = "RDTMAK5uy_c"), card("Own", playlistId = "PLown"), card("Song", playlistId = "RDAMVMv", videoId = "v")),
            )
        assertEquals(listOf("Own", "Song"), home.without(Hiding(automatic = true)).single().contents.map { it?.title })
        assertEquals(home, home.without(Hiding()))
    }

    @Test
    fun theListsSwitchTakesRowsOfPlaylistsOnly() {
        val home =
            listOf(
                shelf("Playlists", card("Own", playlistId = "PLown")),
                shelf("Albums", card("Album", browseId = "MPREb_a")),
                shelf("Artists", card("Artist", playlistId = "UCa")),
                shelf("Mixed", card("Own", playlistId = "PLown"), card("Album", browseId = "MPREb_a")),
            )
        assertEquals(listOf("Albums", "Artists", "Mixed"), home.without(Hiding(lists = true)).map { it.title })
        assertEquals(1, home.without(Hiding(playlists = listOf(HiddenPlaylist("PLown", "Own")))).last().contents.size)
    }

    @Test
    fun playlistLinksAreRead() {
        assertEquals("PLsample_1-2", playlistOf(" https://music.youtube.com/playlist?list=PLsample_1-2&si=x "))
        assertEquals("PLsample", playlistOf("https://www.youtube.com/watch?v=abc&list=PLsample"))
        assertEquals("PLsample", playlistOf("youtube.com/playlist?list=PLsample"))
        assertNull(playlistOf("https://example.com/playlist?list=PLsample"))
        assertNull(playlistOf("a name"))
    }
}
