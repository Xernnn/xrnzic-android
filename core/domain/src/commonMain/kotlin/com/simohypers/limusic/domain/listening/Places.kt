package com.simohypers.limusic.domain.listening

import com.simohypers.limusic.domain.data.model.browse.album.Track
import com.simohypers.limusic.domain.manager.DataStoreManager
import com.simohypers.limusic.domain.utils.MusicVideoType
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

// What docs/xrnzic/listening.md asks for, as plain functions and settings. Times are seconds.

/** Where something stopped. [s] 0: heard to its end. */
@Serializable
data class Place(
    @SerialName("at_ms") val atMs: Long,
    val s: Int,
    val of: Int,
)

const val PLACES_KEPT = 300

/** A place this old, or a pause this long, goes on a little earlier. */
internal const val COLD_SECS = 60L
internal const val BACK_SECS = 5
private const val LONG = 20 * 60.0
private const val BEGUN = 30.0

fun isLong(
    episode: Boolean,
    length: Double,
): Boolean = episode || length >= LONG

/** What to write down [at] seconds into something [length] long. Null: nothing yet. */
fun placeAt(
    at: Double,
    length: Double,
): Int? =
    when {
        length <= 0 || at < BEGUN -> null
        length - at <= minOf(length * 0.05, 120.0) -> 0
        else -> at.toInt()
    }

/** Where to go on from a [place] left [age] seconds ago. */
fun startFrom(
    place: Int,
    age: Long,
): Int? =
    when {
        place <= 0 -> null
        age >= COLD_SECS -> maxOf(place - BACK_SECS, 0)
        else -> place
    }

/** These with [new] laid over them, the newest of each; the oldest go when there are too many. */
fun Map<String, Place>.newest(new: Map<String, Place>): Map<String, Place> {
    val all = this + new.filter { (id, place) -> place.atMs > (this[id]?.atMs ?: 0) }
    if (all.size <= PLACES_KEPT) return all
    return all.entries.sortedByDescending { it.value.atMs }.take(PLACES_KEPT).associate { it.key to it.value }
}

/** A podcast episode. Opened from its show's page it comes without a video type. */
val Track.isEpisode: Boolean get() = MusicVideoType.isPodcast(videoType) || resultType == "Podcast"

// ---- Settings ----

val SKIP_LENGTHS = listOf(5, 10, 15, 30, 60)
val EPISODE_SPEEDS = listOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 1.75f, 2f)

/** How far a press goes. */
data class Skips(
    val back: Int = 15,
    val forward: Int = 15,
) {
    fun of(backwards: Boolean): Int = if (backwards) back else forward
}

private const val BACK_KEY = "xrnzic_skip_back"
private const val FORWARD_KEY = "xrnzic_skip_forward"
private const val SONG_SKIPS_KEY = "xrnzic_song_skips"
private const val SPEED_KEY = "xrnzic_episode_speed"
private const val VOICES_KEY = "xrnzic_even_voices"
private const val PAUSES_KEY = "xrnzic_shorter_pauses"

private fun DataStoreManager.skip(key: String): Flow<Int> = getString(key).map { it?.toIntOrNull()?.takeIf(SKIP_LENGTHS::contains) ?: 15 }

fun DataStoreManager.skipsBack(): Flow<Int> = skip(BACK_KEY)

fun DataStoreManager.skipsForward(): Flow<Int> = skip(FORWARD_KEY)

suspend fun DataStoreManager.setSkip(
    backwards: Boolean,
    secs: Int,
) = putString(if (backwards) BACK_KEY else FORWARD_KEY, secs.toString())

/** The skips in songs too: on until switched off. */
fun DataStoreManager.songSkips(): Flow<Boolean> = getString(SONG_SKIPS_KEY).map { it != "false" }

suspend fun DataStoreManager.setSongSkips(on: Boolean) = putString(SONG_SKIPS_KEY, on.toString())

fun DataStoreManager.episodeSpeed(): Flow<Float> = getString(SPEED_KEY).map { it?.toFloatOrNull()?.takeIf { s -> s in 0.5f..2f } ?: 1f }

suspend fun DataStoreManager.setEpisodeSpeed(speed: Float) = putString(SPEED_KEY, speed.toString())

fun DataStoreManager.evenVoices(): Flow<Boolean> = getString(VOICES_KEY).map { it == "true" }

suspend fun DataStoreManager.setEvenVoices(on: Boolean) = putString(VOICES_KEY, on.toString())

fun DataStoreManager.shorterPauses(): Flow<Boolean> = getString(PAUSES_KEY).map { it == "true" }

suspend fun DataStoreManager.setShorterPauses(on: Boolean) = putString(PAUSES_KEY, on.toString())
