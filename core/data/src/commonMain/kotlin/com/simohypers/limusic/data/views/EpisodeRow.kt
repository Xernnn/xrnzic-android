package com.simohypers.limusic.data.views

import com.simohypers.limusic.kotlinytmusicscraper.models.MusicShelfRenderer.Content.MusicMultiRowListItemRenderer
import com.simohypers.limusic.kotlinytmusicscraper.models.Run

/** An episode's row says "1.6M views • Dec 20". One without views has the day alone, or with its length. */
private val MusicMultiRowListItemRenderer.said: List<String>
    get() = subtitle?.runs.texts() - playbackProgress?.musicPlaybackProgressRenderer?.durationText?.runs.texts().toSet()

private fun List<Run>?.texts() = orEmpty().map { it.text.trim() }.filter { it.isNotEmpty() && it != "•" }

/** "1.6M views", in YouTube's own words. */
internal val MusicMultiRowListItemRenderer.views: String?
    get() = said.takeIf { it.size == 2 }?.first()?.takeIf { it.any(Char::isDigit) }

internal val MusicMultiRowListItemRenderer.day: String?
    get() = said.lastOrNull()
