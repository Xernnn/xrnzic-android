package com.simohypers.limusic.viewModel

import com.simohypers.limusic.domain.data.model.home.Content
import com.simohypers.limusic.domain.data.model.home.HomeItem
import com.simohypers.limusic.domain.foryou.Hiding
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.transformLatest

/** "For you", keyed like [SHORTCUTS_SECTION]. */
const val FOR_YOU_SECTION = "@for_you"

/** Two more, off until they are asked for. */
const val PODCASTS_SECTION = "@podcasts"
const val VIDEOS_SECTION = "@videos"
private val ASKED_FOR = setOf(PODCASTS_SECTION, VIDEOS_SECTION)

/** How many days a section can be shown or hidden for. */
val SECTION_DAYS = listOf(3, 7, 30)

/** In [HomeLayout.hidden]: every shelf the app knows only by its title, such as charts, except those in [HomeLayout.shown]. */
const val UNKNOWN_SECTIONS = "@unknown"

/** Home until the listener arranges it: what comes from their own music, not from the charts. */
val XRNZIC_HOME =
    HomeLayout(hidden = setOf(UNKNOWN_SECTIONS, "quick_picks", "community", "trending", "featured_playlists", "new_releases", "music_videos"))

/** The stored arrangement as it is, or ours when there is none. */
fun homeLayoutOf(raw: String?): HomeLayout = if (raw == null) XRNZIC_HOME else HomeLayout.parse(raw)

fun HomeLayout.hides(section: String): Boolean =
    section in hidden || (section !in shown && (section in ASKED_FOR || (UNKNOWN_SECTIONS in hidden && section.startsWith("title:"))))

fun HomeLayout.show(
    sections: Collection<String>,
    on: Boolean,
): HomeLayout =
    copy(until = until - sections.toSet()).run {
        if (on) copy(hidden = hidden - sections.toSet(), shown = shown + sections) else copy(hidden = hidden + sections, shown = shown - sections.toSet())
    }

/** Shows or hides [section] for some days: then it goes back to how it was. */
fun HomeLayout.showFor(
    section: String,
    on: Boolean,
    days: Int,
    now: Long,
): HomeLayout = show(listOf(section), on).copy(until = until + (section to now + days * 86_400L))

/** As it is at [now]: what was shown or hidden for some days that are over is turned back. */
fun HomeLayout.settled(now: Long): HomeLayout =
    until.filterValues { it <= now }.keys.fold(this) { layout, section -> layout.show(listOf(section), on = layout.hides(section)) }

/** The arrangement in the store, changing by itself when a section's days are over. */
@OptIn(ExperimentalCoroutinesApi::class)
fun Flow<String?>.homeLayouts(now: () -> Long): Flow<HomeLayout> =
    distinctUntilChanged().transformLatest { raw ->
        while (true) {
            val layout = homeLayoutOf(raw).settled(now())
            emit(layout)
            val next = layout.until.values.minOrNull() ?: break
            // A sleeping phone's wait stands still: never so long that it is a day late.
            delay((next - now()).coerceIn(1, 600) * 1000)
        }
    }

/**
 * [HomeLayout.arrange] with For you first until it is moved, and the two asked for after Shortcuts: an
 * arrangement older than they are has no place for them.
 */
fun <T> HomeLayout.arrangeWithForYou(
    items: List<T>,
    key: (T) -> String,
): List<T> {
    val (asked, rest) = arrange(items, key).partition { key(it) in ASKED_FOR && key(it) !in order }
    val after = rest.indexOfFirst { key(it) == SHORTCUTS_SECTION } + 1
    val list = rest.take(after) + asked + rest.drop(after)
    return if (FOR_YOU_SECTION in order) list else list.sortedBy { key(it) != FOR_YOU_SECTION }
}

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
