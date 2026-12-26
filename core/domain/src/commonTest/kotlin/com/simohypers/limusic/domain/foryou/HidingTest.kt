package com.simohypers.limusic.domain.foryou

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class HidingTest {
    @Test
    fun mixesAndMostPlayedAreAutomaticAndNothingElse() {
        listOf("RDCLAK5uy_sample", "VLRDTMAK5uy_sample", "RDAMVMsample", MOST_PLAYED).forEach { assertTrue(isAutomaticPlaylist(it), it) }
        listOf("PLsample", "VLPLsample", "VLRsample", "OLAK5uy_sample", "LM", "VLLM", "local:12", "SE").forEach { assertFalse(isAutomaticPlaylist(it), it) }
    }

    @Test
    fun nothingIsHiddenAtFirst() {
        listOf("RDsample", "LM", "PLsample", MOST_PLAYED, null).forEach { assertFalse(Hiding().hides(it)) }
    }

    @Test
    fun eachSwitchHidesItsOwn() {
        val automatic = Hiding(automatic = true)
        assertTrue(automatic.hides("VLRDsample"))
        assertFalse(automatic.hides("VLLM"))
        val liked = Hiding(liked = true)
        assertTrue(liked.hides("VLLM"))
        assertFalse(liked.hides("RDsample"))
    }

    @Test
    fun aHiddenPlaylistStaysOnThePlaylistsPageAndCountsAsTaste() {
        val hiding = Hiding().with(HiddenPlaylist("VLPLsample", "Sample"), hidden = true)
        assertTrue(hiding.hides("PLsample"))
        assertTrue(hiding.hides("VLPLsample"))
        assertFalse(hiding.hidesEverywhere("VLPLsample"))
        val library = listOf(TasteList("PLsample", "Sample"), TasteList("local:1", "Other"))
        assertEquals(library, tasteLists(library, picked = emptySet()))
        assertEquals(library.take(1), tasteLists(library, picked = setOf("PLsample")))
    }

    @Test
    fun showBringsItBackAndHidingTwiceListsItOnce() {
        val sample = HiddenPlaylist("local:3", "Sample")
        val twice = Hiding().with(sample, true).with(sample, true)
        assertEquals(1, twice.playlists.size)
        assertEquals(Hiding(), twice.with(sample, false))
    }

    @Test
    fun aPickedPlaylistThatIsGoneLeavesAllOfThem() {
        val library = listOf(TasteList("PLa", "A"), TasteList("PLb", "B"))
        assertEquals(library, tasteLists(library, picked = setOf("PLgone")))
    }
}
