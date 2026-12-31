package com.simohypers.limusic.ui.screen.player.listening

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.TestTimeSource

class CoverSkipsTest {
    private val time = TestTimeSource()
    private val pressed = mutableListOf<Boolean>()
    private val skips =
        CoverSkips(time) {
            pressed += it
            if (it) 10 else 30
        }

    @Test
    fun `the middle of the cover still likes the song`() {
        assertFalse(skips.twoTaps(150f, 300))
        assertFalse(skips.oneTap(150f, 300))
        assertEquals(emptyList(), pressed)
    }

    @Test
    fun `each tap after the first two skips again`() {
        assertTrue(skips.twoTaps(290f, 300))
        assertEquals(30, skips.said?.secs)
        time += 400.milliseconds
        // Two quick taps come as one double tap.
        assertTrue(skips.twoTaps(290f, 300))
        time += 400.milliseconds
        assertTrue(skips.oneTap(290f, 300))
        assertEquals(List(4) { false }, pressed)
        assertEquals(120, skips.said?.secs)
    }

    @Test
    fun `one tap alone is not a skip`() {
        assertFalse(skips.oneTap(10f, 300))
        skips.twoTaps(10f, 300)
        // The other side, and long after.
        assertFalse(skips.oneTap(290f, 300))
        time += 1300.milliseconds
        assertFalse(skips.oneTap(10f, 300))
        skips.twoTaps(10f, 300)
        assertEquals(listOf(true, true), pressed)
        assertEquals(10, skips.said?.secs)
    }

    @Test
    fun `speeds read short`() {
        assertEquals(listOf("0.5x", "1x", "1.25x", "2x"), listOf(0.5f, 1f, 1.25f, 2f).map(::speedText))
    }

    @Test
    fun `every length has its figures`() {
        com.simohypers.limusic.domain.listening.SKIP_LENGTHS.forEach { secs ->
            listOf(true, false).forEach { assertTrue(skipIcon(it, secs).root.size >= 1 + secs.toString().length) }
        }
    }
}
