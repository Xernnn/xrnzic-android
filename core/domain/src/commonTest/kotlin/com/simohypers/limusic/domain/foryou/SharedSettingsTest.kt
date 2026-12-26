package com.simohypers.limusic.domain.foryou

import kotlin.test.Test
import kotlin.test.assertEquals

class SharedSettingsTest {
    private val before = SharedSettings(tasteAt = 100, taste = setOf("PLa"), hidingAt = 200)

    @Test
    fun aChangeIsStampedWithTheClock() {
        val after = before.copy(taste = setOf("PLa", "PLb")).stampedAfter(before, 1000)
        assertEquals(1000, after.tasteAt)
        assertEquals(200, after.hidingAt)
        assertEquals(1000, before.copy(hiding = Hiding(liked = true)).stampedAfter(before, 1000).hidingAt)
    }

    @Test
    fun aChangeCountsEvenWhenTheClockWentBack() {
        assertEquals(101, before.copy(taste = emptySet()).stampedAfter(before, 50).tasteAt)
    }

    @Test
    fun whatOnlyThisPhoneHasDoesNotCount() {
        val here = before.copy(taste = setOf("PLa", "local:7"), hiding = Hiding(lists = true, playlists = listOf(HiddenPlaylist("local:7", "Demos"))))
        assertEquals(here, here.stampedAfter(before, 1000))
    }
}
