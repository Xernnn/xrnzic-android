package com.simohypers.limusic.domain.recognising

import com.simohypers.limusic.domain.data.model.browse.album.Track
import com.simohypers.limusic.domain.manager.DataStoreManager
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.Json
import java.text.Normalizer

// What song is that? docs/xrnzic/recognising.md has the rules.

/** How many seconds are heard when the service is asked. */
val ASK_AFTER_SECONDS = listOf(4, 8, 12)

/** What the service calls the song. */
data class NamedSong(
    val title: String,
    val artist: String,
)

sealed interface Answer {
    data class Known(
        val song: NamedSong,
    ) : Answer

    data object NotKnown : Answer

    /** The service could not be asked. */
    data object NoAnswer : Answer
}

interface SongRecogniser {
    suspend fun ask(sound: ShortArray): Answer

    /** The song on YouTube Music, the likeliest first; empty when nothing comes. */
    suspend fun find(song: NamedSong): List<Track>
}

private val VERSION = Regex("""\s*[(\[][^()\[\]]*\b(remaster|remastered|live)\b[^()\[\]]*[)\]]\s*$""", RegexOption.IGNORE_CASE)

/** What to search for. */
fun NamedSong.query(): String = "$artist ${title.replace(VERSION, "")}".trim()

/** [found] with the song it is moved to the front, when it is among the first five. */
fun NamedSong.bestFirst(found: List<Track>): List<Track> {
    val name = plain(title.replace(VERSION, ""))
    val by = plain(artist)
    val best =
        found.take(5).firstOrNull { track ->
            alike(plain(track.title), name) && track.artists.orEmpty().any { alike(plain(it.name), by) }
        } ?: return found
    return listOf(best) + (found - best)
}

private fun alike(
    a: String,
    b: String,
) = a.isNotEmpty() && b.isNotEmpty() && (a in b || b in a)

/** Letters and digits only, small and without accents. */
private fun plain(text: String): String = Normalizer.normalize(text, Normalizer.Form.NFD).lowercase().filter { it.isLetterOrDigit() }

private const val HEARD_KEY = "xrnzic_heard"
private const val HEARD_KEPT = 50
private val json = Json { ignoreUnknownKeys = true }

/** The songs this phone recognised, newest first. */
fun DataStoreManager.heardSongs(): Flow<List<Track>> =
    getString(HEARD_KEY).map { raw -> raw?.let { runCatching { json.decodeFromString<List<Track>>(it) }.getOrNull() }.orEmpty() }

suspend fun DataStoreManager.keepHeard(song: Track) = putString(HEARD_KEY, json.encodeToString(withHeard(heardSongs().first(), song)))

fun withHeard(
    kept: List<Track>,
    song: Track,
): List<Track> = (listOf(song) + kept.filter { it.videoId != song.videoId }).take(HEARD_KEPT)
