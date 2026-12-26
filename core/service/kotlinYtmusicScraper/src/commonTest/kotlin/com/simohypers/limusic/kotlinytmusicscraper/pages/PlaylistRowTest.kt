package com.simohypers.limusic.kotlinytmusicscraper.pages

import com.simohypers.limusic.kotlinytmusicscraper.models.MusicResponsiveListItemRenderer
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

/** A playlist's later pages: what a row's third column is depends on the row (xrnzic). */
class PlaylistRowTest {
    private val json =
        Json {
            ignoreUnknownKeys = true
            explicitNulls = false
        }

    private fun column(run: String) = """{"musicResponsiveListItemFlexColumnRenderer": {"text": {"runs": [$run]}}}"""

    private fun song(third: String) =
        assertNotNull(
            NextPage.fromMusicResponsiveListItemRenderer(
                json.decodeFromString<MusicResponsiveListItemRenderer>(
                    """{"flexColumns": [${column("""{"text": "Paper Lanterns"}""")}, ${column("""{"text": "Low Tide"}""")}, ${column(third)}],
                    "playlistItemData": {"videoId": "aaaaaaaaaaa"}}""",
                ),
            ),
        )

    @Test
    fun aLengthIsNotAnAlbum() {
        val row = song("""{"text": "3:45"}""")
        assertNull(row.album)
        assertEquals(225, row.duration)
    }

    @Test
    fun anAlbumNamedLikeALengthKeepsItsName() {
        val row = song("""{"text": "4:44", "navigationEndpoint": {"browseEndpoint": {"browseId": "MPREb_example"}}}""")
        assertEquals("4:44", row.album?.name)
        assertNull(row.duration)
    }
}
