package com.simohypers.limusic.viewModel

import com.simohypers.limusic.domain.data.model.home.Content
import com.simohypers.limusic.domain.data.model.home.HomeItem
import com.simohypers.limusic.domain.data.model.searchResult.songs.Artist
import com.simohypers.limusic.domain.data.model.searchResult.songs.Thumbnail
import com.simohypers.limusic.domain.foryou.HiddenPlaylist
import com.simohypers.limusic.domain.foryou.Hiding
import com.simohypers.limusic.domain.foryou.Mix
import com.simohypers.limusic.domain.listening.Place
import com.simohypers.limusic.domain.listening.isEpisode
import com.simohypers.limusic.ui.component.homeCardAspectRatio
import com.simohypers.limusic.ui.component.pageDestination
import com.simohypers.limusic.ui.navigation.destination.list.PodcastDestination
import com.simohypers.limusic.domain.utils.toTrack
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Clock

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
    fun podcastsAndVideosWaitToBeAskedFor() {
        for (home in listOf(XRNZIC_HOME, HomeLayout(order = listOf("trending")))) {
            for (section in listOf(PODCASTS_SECTION, VIDEOS_SECTION)) {
                assertTrue(home.hides(section), section)
                val on = home.show(listOf(section), true)
                assertFalse(on.hides(section), section)
                assertTrue(on.show(listOf(section), false).hides(section), section)
            }
        }
    }

    @Test
    fun theyComeAfterShortcutsUntilTheyAreMoved() {
        val sections = listOf(FOR_YOU_SECTION, SHORTCUTS_SECTION, PODCASTS_SECTION, "trending", "listen_again")
        fun order(vararg keys: String) = HomeLayout(order = keys.toList()).arrangeWithForYou(sections) { it }
        assertEquals(sections, order())
        assertEquals(listOf(FOR_YOU_SECTION, "listen_again", SHORTCUTS_SECTION, PODCASTS_SECTION, "trending"), order("listen_again", SHORTCUTS_SECTION))
        assertEquals(listOf(FOR_YOU_SECTION, PODCASTS_SECTION, SHORTCUTS_SECTION), order(PODCASTS_SECTION, SHORTCUTS_SECTION).take(3))
    }

    @Test
    fun aSectionShownForSomeDaysGoesByItself() {
        val day = 86_400L
        val home = XRNZIC_HOME.showFor(PODCASTS_SECTION, true, 7, 1000).showFor("listen_again", false, 3, 1000)
        val kept = homeLayoutOf(HomeLayout.encode(home))
        assertEquals(kept, kept.settled(1000 + 3 * day - 1))
        assertTrue(!kept.hides(PODCASTS_SECTION) && kept.hides("listen_again"))
        val third = kept.settled(1000 + 3 * day)
        assertTrue(!third.hides(PODCASTS_SECTION) && !third.hides("listen_again"))
        // The phone was off for a month.
        val later = kept.settled(1000 + 40 * day)
        assertTrue(later.hides(PODCASTS_SECTION) && !later.hides("listen_again") && later.until.isEmpty())
    }

    @Test
    fun aSwitchByHandHasNoEnd() {
        val home = XRNZIC_HOME.showFor(VIDEOS_SECTION, true, 3, 0)
        assertFalse(home.show(listOf(VIDEOS_SECTION), true).settled(Long.MAX_VALUE).hides(VIDEOS_SECTION))
        assertFalse(home.showFor(VIDEOS_SECTION, true, 30, 0).settled(4 * 86_400).hides(VIDEOS_SECTION), "asked for longer since")
    }

    @Test
    fun homeChangesByItselfWhenTheDaysAreOver() =
        runBlocking {
            val now = { Clock.System.now().epochSeconds }
            val store = MutableStateFlow<String?>(HomeLayout.encode(XRNZIC_HOME.show(listOf(PODCASTS_SECTION), true).copy(until = mapOf(PODCASTS_SECTION to now() + 1))))
            val seen = withTimeout(10_000) { store.homeLayouts(now).take(2).toList() }
            assertEquals(listOf(false, true), seen.map { it.hides(PODCASTS_SECTION) })
        }

    @Test
    fun podcastsAreAFewOfEach() {
        fun episode(id: String, show: String) = Content(null, listOf(Artist(null, show)), null, null, null, null, emptyList(), id, id, "1K views")
        val page =
            listOf(
                shelf("Shows", card("Garden hour", browseId = "MPSPgarden"), card("A list", playlistId = "PLx")),
                shelf("New", episode("a", "One"), episode("b", "One"), episode("c", "One")),
                shelf("Talk", episode("b", "One"), episode("d", "one"), episode("e", "Two")),
            )
        val heard = mapOf("a" to Place(1, 0, 3000), "b" to Place(1, 700, 3000))
        val cards = podcastsIn(page, heard)
        assertEquals(listOf("MPSPgarden", "b", "c", "e"), cards.map { it.id })
        assertEquals(listOf("MPSPgarden", "c", "e"), cards.unheard(mapOf("b" to Place(2, 0, 3000))).map { it.id })
        val (show, first) = cards.map { it.content() }
        assertEquals(PodcastDestination("MPSPgarden"), show.pageDestination())
        assertTrue(first.toTrack().isEpisode && first.artists?.single()?.name == "One" && first.views == "1K views")
    }

    @Test
    fun videosComeFromEveryMixByTurns() {
        fun song(id: String, by: String, type: String = "MUSIC_VIDEO_TYPE_OMV") =
            Content(null, listOf(Artist(null, by)), null, null, null, null, listOf(Thumbnail(90, "x", 90)), id, id, null, videoType = type).toTrack()
        val mixes =
            listOf(
                Mix("1", emptyList(), listOf(song("a", "An"), song("b", "An", "MUSIC_VIDEO_TYPE_ATV"), song("c", "An"))),
                Mix("2", emptyList(), listOf(song("d", "Bo"), song("a", "An"), song("e", "an"))),
            )
        val videos = videosIn(mixes)
        assertEquals(listOf("a", "d", "c"), videos.map { it.videoId })
        assertEquals(16f / 9f, videos.first().homeCardAspectRatio())
        assertTrue(videosIn(emptyList()).isEmpty())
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
