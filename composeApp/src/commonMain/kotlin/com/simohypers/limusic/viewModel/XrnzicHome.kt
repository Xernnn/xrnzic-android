package com.simohypers.limusic.viewModel

import com.simohypers.limusic.domain.data.model.home.Content
import com.simohypers.limusic.domain.data.model.home.HomeItem
import com.simohypers.limusic.domain.foryou.Hiding

/** "For you", keyed like [SHORTCUTS_SECTION]. */
const val FOR_YOU_SECTION = "@for_you"

/** In [HomeLayout.hidden]: every shelf the app knows only by its title, such as charts, except those in [HomeLayout.shown]. */
const val UNKNOWN_SECTIONS = "@unknown"

/** Home until the listener arranges it: what comes from their own music, not from the charts. */
val XRNZIC_HOME =
    HomeLayout(hidden = setOf(UNKNOWN_SECTIONS, "quick_picks", "community", "trending", "featured_playlists", "new_releases", "music_videos"))

/** The stored arrangement as it is, or ours when there is none. */
fun homeLayoutOf(raw: String?): HomeLayout = if (raw == null) XRNZIC_HOME else HomeLayout.parse(raw)

fun HomeLayout.hides(section: String): Boolean =
    section in hidden || (UNKNOWN_SECTIONS in hidden && section.startsWith("title:") && section !in shown)

fun HomeLayout.show(
    sections: Collection<String>,
    on: Boolean,
): HomeLayout = if (on) copy(hidden = hidden - sections.toSet(), shown = shown + sections) else copy(hidden = hidden + sections, shown = shown - sections.toSet())

/** [HomeLayout.arrange] with For you first until it is moved: an arrangement older than it has no place for it. */
fun <T> HomeLayout.arrangeWithForYou(
    items: List<T>,
    key: (T) -> String,
): List<T> = arrange(items, key).let { list -> if (FOR_YOU_SECTION in order) list else list.sortedBy { key(it) != FOR_YOU_SECTION } }

/** The playlist a card opens; null for a song, an album or an artist. */
private fun Content.playlist(): String? = playlistId?.takeIf { videoId.isNullOrEmpty() && !it.startsWith("UC") }

/** Home's shelves without the playlists out of sight; a shelf left empty goes too. */
fun List<HomeItem>.without(hiding: Hiding): List<HomeItem> =
    if (hiding == Hiding()) {
        this
    } else {
        mapNotNull { shelf ->
            val kept = shelf.contents.filterNot { hiding.hides(it?.playlist()) }
            val cards = kept.filterNotNull()
            val gone = (cards.isEmpty() && shelf.contents.isNotEmpty()) || (hiding.lists && cards.isNotEmpty() && cards.all { it.playlist() != null })
            if (gone) null else shelf.copy(contents = kept)
        }
    }

private val PLAYLIST_LINK = Regex("""^(?:https?://)?(?:www\.|m\.|music\.)?(?:youtube\.com|youtu\.be)/\S*[?&]list=([A-Za-z0-9_-]+)""")

/** The playlist a pasted YouTube link names, a song's link inside a playlist included; null for anything else. */
fun playlistOf(link: String): String? = PLAYLIST_LINK.find(link.trim())?.groupValues?.get(1)
