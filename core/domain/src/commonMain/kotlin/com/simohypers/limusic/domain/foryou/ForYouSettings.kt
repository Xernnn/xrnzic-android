package com.simohypers.limusic.domain.foryou

import com.simohypers.limusic.domain.listening.Place
import com.simohypers.limusic.domain.listening.newest
import com.simohypers.limusic.domain.manager.DataStoreManager
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlin.time.Clock
import kotlin.time.ExperimentalTime

// Kept as DataStore strings beside Limusic's own settings, one JSON value each.

private const val TASTE_KEY = "xrnzic_taste"
private const val TASTE_AT_KEY = "xrnzic_taste_at"
private const val SKIPS_KEY = "xrnzic_skips"
private const val HIDING_KEY = "xrnzic_hiding"
private const val HIDING_AT_KEY = "xrnzic_hiding_at"
private const val PLACES_KEY = "xrnzic_places"
private const val SKIP_SECONDS = 30.0
const val SKIPS_KEPT = 1000

private val json = Json { ignoreUnknownKeys = true }
private val writing = Mutex()

private inline fun <reified T> read(
    raw: String?,
    empty: T,
): T = raw?.let { runCatching { json.decodeFromString<T>(it) }.getOrNull() } ?: empty

/** What is kept at [key], when it changes. The store tells every key again at each edit, and the position is one every five seconds. */
private fun DataStoreManager.kept(key: String): Flow<String?> = getString(key).distinctUntilChanged()

/** The playlists picked as taste; empty means all of them. */
fun DataStoreManager.tastePicks(): Flow<Set<String>> = kept(TASTE_KEY).map { read(it, emptySet()) }

suspend fun DataStoreManager.setTastePick(
    id: String,
    on: Boolean,
) = editShared { it.copy(taste = if (on) it.taste + id else it.taste - id).stampedAfter(it, nowMs()) }

/** [heard] seconds of a song, and then another one was put on. */
suspend fun DataStoreManager.noteSkip(
    videoId: String,
    heard: Double,
) {
    if (heard <= 0.0 || heard >= SKIP_SECONDS) return
    writing.withLock {
        val now = read(getString(SKIPS_KEY).first(), emptyMap<String, Int>())
        val next = (now - videoId) + (videoId to (now[videoId] ?: 0) + 1)
        putString(SKIPS_KEY, json.encodeToString(next.entries.toList().takeLast(SKIPS_KEPT).associate { it.key to it.value }))
    }
}

/** Songs skipped within half a minute twice. */
suspend fun DataStoreManager.skippedTwice(): Set<String> = read(getString(SKIPS_KEY).first(), emptyMap<String, Int>()).filterValues { it >= 2 }.keys

@Serializable
data class HiddenPlaylist(
    val id: String,
    val title: String,
)

/** What is out of sight. Nothing here is deleted, unsaved or changed in the account. */
@Serializable
data class Hiding(
    val automatic: Boolean = false,
    val liked: Boolean = false,
    /** The rows of playlists on Home and on Library's front page. */
    val lists: Boolean = false,
    val playlists: List<HiddenPlaylist> = emptyList(),
) {
    /** On Home and on Library's front page. */
    fun hides(id: String?): Boolean = hidesEverywhere(id) || (id != null && playlists.any { it.id == playlistKey(id) })

    /** On Library's Playlists page and in its search too, where a playlist hidden by hand is still found. */
    fun hidesEverywhere(id: String?): Boolean = id != null && ((automatic && isAutomaticPlaylist(id)) || (liked && playlistKey(id) == LIKED_MUSIC))

    fun with(
        playlist: HiddenPlaylist,
        hidden: Boolean,
    ): Hiding {
        val key = playlistKey(playlist.id)
        val rest = playlists.filter { it.id != key }
        return copy(playlists = if (hidden) rest + playlist.copy(id = key) else rest)
    }
}

const val LIKED_MUSIC = "LM"

/** Most played, the one list the phone fills by itself. */
const val MOST_PLAYED = "app:most_played"

/** One spelling per playlist: YouTube puts "VL" in front of an id when it is a page. */
fun playlistKey(id: String): String = id.removePrefix("VL")

/** A playlist on this phone, spelled apart from YouTube's. */
fun localPlaylistKey(id: Long): String = "local:$id"

/** Nobody made it by hand: YouTube's mixes and what the app fills by itself. */
fun isAutomaticPlaylist(id: String): Boolean = playlistKey(id).let { it.startsWith("RD") || it == MOST_PLAYED }

fun DataStoreManager.hiding(): Flow<Hiding> = kept(HIDING_KEY).map { read(it, Hiding()) }

suspend fun DataStoreManager.editHiding(change: (Hiding) -> Hiding) = editShared { it.copy(hiding = change(it.hiding)).stampedAfter(it, nowMs()) }

/** What linked devices share of the settings here; the times are the last change's, in ms. */
data class SharedSettings(
    val tasteAt: Long = 0,
    val taste: Set<String> = emptySet(),
    val hidingAt: Long = 0,
    val hiding: Hiding = Hiding(),
    val skips: Map<String, Int> = emptyMap(),
    /** Where long things stopped. */
    val places: Map<String, Place> = emptyMap(),
) {
    /**
     * This after a change made here, from [before]. Only what other devices are told counts: a
     * playlist of this phone alone must not make its older choices beat a newer one made elsewhere.
     */
    fun stampedAfter(
        before: SharedSettings,
        now: Long,
    ): SharedSettings =
        copy(
            tasteAt = if (sharedTaste() == before.sharedTaste()) tasteAt else maxOf(now, before.tasteAt + 1),
            hidingAt = if (sharedHiding() == before.sharedHiding()) hidingAt else maxOf(now, before.hidingAt + 1),
        )

    fun sharedTaste(): Set<String> = taste.filterTo(LinkedHashSet(), ::isYouTubeId)

    fun sharedHiding(): Hiding = hiding.copy(lists = false, playlists = hiding.playlists.filter { isYouTubeId(it.id) })
}

private val YOUTUBE_ID = Regex("[A-Za-z0-9_-]{2,100}")

/** Not `local:` or `app:`, which mean something on this phone only. */
fun isYouTubeId(id: String): Boolean = YOUTUBE_ID.matches(id)

fun DataStoreManager.sharedSettings(): Flow<SharedSettings> =
    combine(kept(TASTE_KEY), kept(TASTE_AT_KEY), kept(HIDING_KEY), kept(HIDING_AT_KEY), kept(SKIPS_KEY)) { taste, tasteAt, hiding, hidingAt, skips ->
        val picks = read(taste, emptySet<String>())
        val hidden = read(hiding, Hiding())
        SharedSettings(
            // Chosen before times were kept: that still beats never chosen.
            tasteAt = tasteAt?.toLongOrNull() ?: if (picks.isEmpty()) 0 else 1,
            taste = picks,
            hidingAt = hidingAt?.toLongOrNull() ?: if (hidden == Hiding()) 0 else 1,
            hiding = hidden,
            skips = read(skips, emptyMap()),
        )
    }.combine(places()) { settings, places -> settings.copy(places = places) }

fun DataStoreManager.places(): Flow<Map<String, Place>> = kept(PLACES_KEY).map { read(it, emptyMap()) }

/** Something long stopped at [new]. */
suspend fun DataStoreManager.notePlaces(new: Map<String, Place>) = editShared { it.copy(places = it.places.newest(new)) }

/** Changes them in one go, writing only what differs. */
suspend fun DataStoreManager.editShared(change: (SharedSettings) -> SharedSettings) =
    writing.withLock {
        val before = sharedSettings().first()
        val after = change(before)
        if (after.taste != before.taste) putString(TASTE_KEY, json.encodeToString(after.taste))
        if (after.tasteAt != before.tasteAt) putString(TASTE_AT_KEY, after.tasteAt.toString())
        if (after.hiding != before.hiding) putString(HIDING_KEY, json.encodeToString(after.hiding))
        if (after.hidingAt != before.hidingAt) putString(HIDING_AT_KEY, after.hidingAt.toString())
        if (after.skips != before.skips) putString(SKIPS_KEY, json.encodeToString(after.skips))
        if (after.places != before.places) putString(PLACES_KEY, json.encodeToString(after.places))
    }

@OptIn(ExperimentalTime::class)
private fun nowMs() = Clock.System.now().toEpochMilliseconds()
