package com.simohypers.limusic.domain.foryou

import com.simohypers.limusic.domain.data.model.browse.album.Track
import com.simohypers.limusic.domain.data.model.searchResult.songs.Artist
import com.simohypers.limusic.domain.utils.BlockList
import com.simohypers.limusic.domain.utils.BlockedArtist
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Made-up songs and artists throughout. */
class ForYouTest {
    private fun song(
        id: String,
        artist: String,
    ) = Track(
        album = null,
        artists = listOf(Artist("UC$artist", artist)),
        duration = null,
        durationSeconds = 200,
        isAvailable = true,
        isExplicit = false,
        likeStatus = null,
        thumbnails = null,
        title = "Title $id",
        videoId = id,
        videoType = null,
        category = null,
        feedbackTokens = null,
        resultType = null,
    )

    private val nobody = BlockList(emptyList())

    /** A radio of [n] songs, each by an artist of its own. */
    private fun radio(
        seed: Track,
        scene: String,
        n: Int = 50,
    ) = Radio(seed, listOf(seed) + (0 until n).map { song("$scene$it", "$scene artist $it") })

    private fun make(
        radios: List<Radio>,
        taste: List<Track> = radios.map { it.seed },
        blocks: BlockList = nobody,
        skipped: Set<String> = emptySet(),
    ) = mixes(radios, taste, emptyList(), blocks, skipped)

    @Test
    fun seedsAreTwoThirdsTasteAndAtMostTwoByOneArtist() {
        val taste = (0 until 100).map { song("t$it", "Taste ${it / 4}") }
        val recent = (0 until 100).map { song("r$it", "Recent ${it / 4}") }
        val seeds = drawSeeds(taste, recent, Random(1))
        assertEquals(24, seeds.size)
        assertEquals(16, seeds.count { it.videoId.startsWith("t") })
        assertTrue(seeds.groupBy { it.artists!!.first().name }.values.all { it.size <= 2 })
    }

    @Test
    fun oneSideFillsInForTheOther() {
        val many = (0 until 60).map { song("t$it", "Artist $it") }
        assertEquals(24, drawSeeds(many, emptyList(), Random(1)).size)
        assertEquals(24, drawSeeds(emptyList(), many, Random(1)).size)
        assertEquals(24, drawSeeds(many.take(2), many.drop(10), Random(1)).size)
    }

    @Test
    fun theDaySeedsTheDraw() {
        val many = (0 until 200).map { song("t$it", "Artist $it") }
        assertEquals(drawSeeds(many, emptyList(), Random(7)), drawSeeds(many, emptyList(), Random(7)))
        assertTrue(drawSeeds(many, emptyList(), Random(7)) != drawSeeds(many, emptyList(), Random(8)))
    }

    @Test
    fun fewerThanThreeSongsMakeNothing() {
        assertTrue(drawSeeds(listOf(song("a", "A")), listOf(song("b", "B")), Random(1)).isEmpty())
        assertEquals(3, drawSeeds(listOf(song("a", "A"), song("b", "B")), listOf(song("c", "C")), Random(1)).size)
    }

    @Test
    fun scenesBecomeMixesNamedByTheirSeedsBiggestFirst() {
        val radios =
            listOf(
                radio(song("j1", "Juno"), "jazz"),
                radio(song("f1", "Fern"), "folk"),
                radio(song("f2", "Moss"), "folk"),
                radio(song("j2", "Kite"), "jazz"),
                radio(song("f3", "Fern"), "folk"),
            )
        val made = make(radios)
        assertEquals(listOf("discover", "mix0", "mix1"), made.map { it.id })
        assertEquals(listOf("Fern", "Moss"), made[1].artists)
        assertEquals(listOf("Juno", "Kite"), made[2].artists)
        assertTrue(made[1].songs.none { it.videoId.startsWith("jazz") })
    }

    @Test
    fun aSeedAloneJoinsTheLastMix() {
        val radios = listOf(radio(song("a", "A"), "one"), radio(song("b", "B"), "one"), radio(song("c", "C"), "two"))
        assertEquals(listOf(3), groups(radios).map { it.size })
        assertEquals(listOf(2), groups(listOf(radio(song("a", "A"), "one"), radio(song("b", "B"), "two"))).map { it.size })
    }

    @Test
    fun partnersOfPartnersDoNotMakeOneBigMix() {
        // a–b and b–c share, a–c do not; d–e are the far end of the same chain.
        fun chain(
            id: String,
            vararg scenes: String,
        ) = Radio(song(id, id), scenes.flatMap { s -> (0 until 5).map { song("$s$it", "$s$it") } })
        val radios = listOf(chain("a", "x"), chain("b", "x", "y"), chain("c", "y", "z"), chain("d", "z", "w"), chain("e", "w"))
        assertEquals(2, groups(radios).size)
    }

    @Test
    fun atMostSixMixes() {
        val radios = (0 until 9).flatMap { g -> (0 until 2).map { radio(song("s$g-$it", "S$g-$it"), "scene$g-") } }
        assertEquals(6, groups(radios).size)
    }

    @Test
    fun oneInFourIsTheListenersOwnEvenlySpread() {
        val seeds = (0 until 6).map { song("s$it", "Own $it") }
        val taste = seeds + (0 until 30).map { song("own$it", "Own ${it % 6}") }
        val songs = make(seeds.map { radio(it, "scene") }, taste).last().songs
        assertEquals(40, songs.size)
        val own = taste.map { it.videoId }.toSet()
        assertEquals((3 until 40 step 4).toList(), songs.indices.filter { songs[it].videoId in own })
    }

    @Test
    fun aMixHoldsAtMostThreeByOneArtist() {
        val same = (0 until 30).map { song("big$it", "Big Name") }
        val radios = listOf("a", "b").map { Radio(song(it, it), same + (0 until 20).map { n -> song("x$n", "X$n") }) }
        make(radios).forEach { mix -> assertTrue(mix.songs.count { it.artists!!.first().name == "Big Name" } <= 3, mix.id) }
    }

    @Test
    fun discoverHasOnlyArtistsTheListenerHasNothingOf() {
        val radios = listOf(radio(song("a", "A"), "one"), radio(song("b", "B"), "one"))
        val taste = radios.map { it.seed } + song("mine", "one artist 0")
        val discover = make(radios, taste).first()
        assertEquals(DISCOVER, discover.id)
        assertEquals(40, discover.songs.size)
        assertTrue(discover.songs.none { it.videoId in setOf("a", "b", "one0") })
    }

    @Test
    fun whatIsOwnedBlockedOrSkippedIsNoSuggestion() {
        val radios = listOf(radio(song("a", "A"), "one"), radio(song("b", "B"), "one"))
        // Owned under another id: the single instead of the album.
        val twin = song("other-id", "one artist 5").copy(title = "Title one5")
        val made = make(radios, radios.map { it.seed } + twin, BlockList(listOf(BlockedArtist(null, "one artist 1"))), setOf("one2"))
        made.forEach { mix -> assertTrue(mix.songs.none { it.videoId in setOf("one1", "one2") }, mix.id) }
        assertTrue(made.first().songs.none { it.videoId == "one5" })
    }

    @Test
    fun aSongNearTheTopOfTwoRadiosLeads() {
        val a = Radio(song("a", "A"), listOf(song("x", "X"), song("both", "Both"), song("y", "Y")))
        val b = Radio(song("b", "B"), listOf(song("z", "Z"), song("both", "Both"), song("x2", "X2")))
        assertEquals("both", make(listOf(a, b)).first().songs.first().videoId)
    }

    @Test
    fun noAnswersMakeNothing() {
        assertTrue(make(listOf(Radio(song("a", "A"), emptyList()))).isEmpty())
        assertTrue(make(emptyList()).isEmpty())
    }

    @Test
    fun halfASongOrTwoMinutesIsAPlay() {
        assertTrue(countsAsPlayed(100, 200))
        assertFalse(countsAsPlayed(99, 200))
        assertTrue(countsAsPlayed(120, 3600))
        assertFalse(countsAsPlayed(60, null))
    }

    /** What playlists and the player's queue say of songs that play. */
    @Test
    fun aSongMarkedUnavailableIsStillAskedAbout() {
        val own = List(12) { song("s$it", "artist $it").copy(isAvailable = false) }
        assertTrue(own.all { it.mayBeSeed(nobody, emptySet()) })
        assertFalse(own[0].mayBeSeed(nobody, setOf("s0")))
        assertEquals(12, drawSeeds(own.filter { it.mayBeSeed(nobody, emptySet()) }, emptyList(), Random(1)).size)
    }
}
