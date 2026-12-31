package com.simohypers.limusic.data.views

import com.simohypers.limusic.domain.views.Count
import com.simohypers.limusic.domain.views.Counted

/** About two screens of rows. What was scrolled past before its turn is not asked for. */
internal const val WAITING = 40

/** How far an episode is looked for in its podcast: its newest, then five hundred of its list. */
internal const val PAGES = 6

/** Something waiting for its count. */
internal data class Ask(
    val id: String,
    val title: String,
    /** The page that has it: a song's album, an episode's podcast. */
    val page: String?,
    /** The queue was asked about it already. */
    val lined: Boolean = false,
)

/** One request. */
internal sealed interface Job {
    /** What a queue of these says: a video's views, or the page to look on. */
    data class Lines(
        val asks: List<Ask>,
    ) : Job

    /** A page, or what comes after what is known of it. */
    data class Page(
        val id: String,
        val more: String?,
    ) : Job
}

/**
 * What waits for a count, and what to ask for it with, the same as the laptop's
 * (docs/xrnzic/views.md). [learn] is told what comes of it, null when YouTube has none.
 */
internal class Board(
    private val learn: (id: String, count: Count?) -> Unit,
) {
    private var waiting = ArrayDeque<Ask>()
    private val asked = mutableSetOf<String>()

    /** The pages read for what waits, and how many parts of each. */
    private val pages = mutableMapOf<String, Pair<Listed, Int>>()

    fun want(what: Counted) {
        if (!asked.add(what.id)) return
        waiting += Ask(what.id, what.title, what.album?.takeIf(::isPage))
        if (waiting.size > WAITING) asked -= waiting.removeFirst().id
    }

    /** What the file turned out to know when it was read. */
    fun forget(known: (String) -> Boolean) {
        waiting.removeAll { known(it.id) && asked.remove(it.id) }
    }

    /** What to ask next. What the pages at hand can answer is learnt on the way. */
    fun next(): Job? {
        while (true) {
            val (paged, loose) = waiting.partition { it.page != null }
            waiting = ArrayDeque(paged)
            if (loose.isNotEmpty()) return Job.Lines(loose)
            val page = waiting.firstOrNull()?.page
            if (page == null) {
                pages.clear()
                return null
            }
            val listed = pages[page]?.first ?: return Job.Page(page, null)
            settle(page, listed)
            if (waiting.any { it.page == page }) return Job.Page(page, listed.more)
        }
    }

    /**
     * Looks for all that waits for [page] on it. What isn't there keeps waiting while the page has more,
     * and is then asked about by itself, once.
     */
    private fun settle(
        page: String,
        listed: Listed,
    ) {
        val asks = waiting.toList()
        waiting.clear()
        asks.forEach { ask ->
            // Only a song has other versions of itself.
            val figure = if (ask.page == page) listed.plays.of(ask.id, if (isPodcast(page)) "" else ask.title) else null
            when {
                ask.page != page -> waiting += ask
                figure != null -> done(ask.id, Count(figure, plays = !isPodcast(page)))
                listed.more != null -> waiting += ask
                ask.lined -> done(ask.id, null)
                else -> waiting += ask.copy(page = null)
            }
        }
    }

    /** The queue's answer about [asks]. */
    fun lined(
        asks: List<Ask>,
        lines: List<Line>,
    ) = asks.forEach { ask ->
        val line = lines.firstOrNull { it.id == ask.id }
        when {
            line?.count != null -> done(ask.id, Count(line.count, plays = false))
            line?.page != null -> waiting += ask.copy(page = line.page, lined = true)
            else -> done(ask.id, null)
        }
    }

    /** A page's answer. All that is on it is known now, not only what was asked for. */
    fun paged(
        page: String,
        got: Listed,
    ) {
        got.plays.forEach { learn(it.id, Count(it.count, plays = !isPodcast(page))) }
        val (before, parts) = pages[page] ?: (Listed() to 0)
        pages[page] = Listed(before.plays + got.plays, got.more.takeIf { (parts == 0 || got.plays.isNotEmpty()) && parts + 1 < PAGES }) to parts + 1
    }

    /** Forgets what waits: it is asked for when it is next on screen. */
    fun drop() {
        waiting.clear()
        asked.clear()
        pages.clear()
    }

    private fun done(
        id: String,
        count: Count?,
    ) {
        asked -= id
        learn(id, count)
    }
}
