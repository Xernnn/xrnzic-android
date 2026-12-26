package com.simohypers.limusic.domain.foryou

import com.simohypers.limusic.domain.manager.DataStoreManager
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

// Kept as DataStore strings beside Limusic's own settings, one JSON value each.

private const val TASTE_KEY = "xrnzic_taste"
private const val SKIPS_KEY = "xrnzic_skips"
private const val HIDING_KEY = "xrnzic_hiding"
private const val SKIP_SECONDS = 30.0
private const val SKIPS_KEPT = 1000

private val json = Json { ignoreUnknownKeys = true }
private val writing = Mutex()

private inline fun <reified T> read(
    raw: String?,
    empty: T,
): T = raw?.let { runCatching { json.decodeFromString<T>(it) }.getOrNull() } ?: empty

/** The playlists picked as taste; empty means all of them. */
fun DataStoreManager.tastePicks(): Flow<Set<String>> = getString(TASTE_KEY).map { read(it, emptySet()) }

suspend fun DataStoreManager.setTastePick(
    id: String,
    on: Boolean,
) = writing.withLock {
    val now = tastePicks().first()
    putString(TASTE_KEY, json.encodeToString(if (on) now + id else now - id))
}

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

fun DataStoreManager.hiding(): Flow<Hiding> = getString(HIDING_KEY).map { read(it, Hiding()) }

suspend fun DataStoreManager.editHiding(change: (Hiding) -> Hiding) =
    writing.withLock { putString(HIDING_KEY, json.encodeToString(change(hiding().first()))) }
