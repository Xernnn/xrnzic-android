package com.simohypers.limusic.data.parser

import com.simohypers.limusic.domain.data.model.searchResult.songs.Artist
import com.simohypers.limusic.kotlinytmusicscraper.models.SectionListRenderer
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals

class EpisodeCardTest {
    private val shelf =
        """
        {"musicCarouselShelfRenderer": {"itemSize": "x", "header": {"musicCarouselShelfBasicHeaderRenderer": {"title": {"runs": [{"text": "Gardens"}]}}},
          "contents": [{"musicMultiRowListItemRenderer": {
            "title": {"runs": [{"text": "A long talk about gardens"}]},
            "secondTitle": {"runs": [{"text": "The Garden Hour", "navigationEndpoint": {"browseEndpoint": {"browseId": "MPSPgarden"}}}]},
            "subtitle": {"runs": [{"text": "1.6M views"}, {"text": " • "}, {"text": "Dec 20"}]},
            "thumbnail": {"musicThumbnailRenderer": {"thumbnail": {"thumbnails": [{"url": "a", "width": 400, "height": 225}]}}},
            "onTap": {"watchEndpoint": {"videoId": "eeeeeeeeee1", "watchEndpointMusicSupportedConfigs": {"watchEndpointMusicConfig": {"musicVideoType": "MUSIC_VIDEO_TYPE_PODCAST_EPISODE"}}}}
          }}]}}
        """

    @Test
    fun `an episode on Home says which podcast it is from, and plays as one`() {
        val json = Json { ignoreUnknownKeys = true; explicitNulls = false }
        val card = parseMixedContent(listOf(json.decodeFromString<SectionListRenderer.Content>(shelf)), "views", "Song").single().contents.single()!!
        assertEquals(listOf(Artist(null, "The Garden Hour")), card.artists)
        assertEquals("MUSIC_VIDEO_TYPE_PODCAST_EPISODE", card.videoType)
        assertEquals("1.6M views", card.views)
    }
}
