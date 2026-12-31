package com.simohypers.limusic.data.foryou

import com.simohypers.limusic.data.listentogether.str
import com.simohypers.limusic.data.listentogether.toWire
import com.simohypers.limusic.domain.data.entities.ListenRow
import com.simohypers.limusic.domain.data.model.browse.album.Track
import com.simohypers.limusic.domain.data.model.searchResult.songs.Album
import com.simohypers.limusic.domain.data.model.searchResult.songs.Artist
import com.simohypers.limusic.domain.data.model.searchResult.songs.Thumbnail
import com.simohypers.limusic.domain.foryou.DISCOVER
import com.simohypers.limusic.domain.foryou.ForYou
import com.simohypers.limusic.domain.foryou.HiddenPlaylist
import com.simohypers.limusic.domain.foryou.MIXES
import com.simohypers.limusic.domain.foryou.Mix
import com.simohypers.limusic.domain.foryou.SKIPS_KEPT
import com.simohypers.limusic.domain.foryou.SharedSettings
import com.simohypers.limusic.domain.foryou.isYouTubeId
import com.simohypers.limusic.domain.foryou.playlistKey
import com.simohypers.limusic.domain.listening.PLACES_KEPT
import com.simohypers.limusic.domain.listening.Place
import com.simohypers.limusic.domain.listening.newest
import kotlinx.datetime.LocalDate
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put

/*
 * `sync_xrnzic`, what linked devices share of For you and of hiding: the contract is "Between linked
 * devices" in docs/xrnzic/for-you.md, and sync-sample.json beside it holds both apps to it. Plain
 * functions. What arrives came from outside: it is checked piece by piece, and a piece that is not
 * what it should be is as good as missing.
 */

internal const val SYNC_XRNZIC = "sync_xrnzic"

/** Above this the mixes stay behind. The server closes a connection at 256 KiB. */
private const val MOST_BYTES = 200_000
private const val DAY_MS = 86_400_000L
private const val MOST_PLAYLISTS = 500
private const val MOST_SONGS = 100
private const val MOST_ARTISTS = 10
private const val MOST_TEXT = 200
private const val MOST_SKIPS = 1000

private val VIDEO_ID = Regex("[A-Za-z0-9_-]{11}")
private val MARK = Regex("[0-9a-f]{16}|")
private val PICTURE = Regex("https://([a-z0-9-]+\\.)+(googleusercontent|ytimg|ggpht)\\.com/[^\\s\"'<>\\\\]{1,1000}")

private fun JsonElement?.number(): Long? = (this as? JsonPrimitive)?.longOrNull

private fun JsonElement?.yes(): Boolean? = (this as? JsonPrimitive)?.booleanOrNull

private fun JsonElement?.text(): String? = (this as? JsonPrimitive)?.takeIf { it.isString }?.content?.take(MOST_TEXT)

/** A time that can be true: a clock set years ahead would win every time after. */
private fun JsonObject.time(
    key: String,
    now: Long,
): Long? = this[key].number()?.takeIf { it in 1..now + DAY_MS }

// ---- Out ----

/** The whole message, its mixes left out when they are not [account]'s, not wanted or too long; null when even the rest is too long. */
internal fun SharedSettings.toWire(
    mixes: ForYou?,
    account: String?,
): JsonObject? {
    val rest =
        buildJsonObject {
            put("kind", SYNC_XRNZIC)
            put("v", 1)
            put(
                "taste",
                buildJsonObject {
                    put("at_ms", tasteAt)
                    put("ids", JsonArray(sharedTaste().take(MOST_PLAYLISTS).map(::JsonPrimitive)))
                },
            )
            put(
                "hiding",
                buildJsonObject {
                    put("at_ms", hidingAt)
                    put("automatic", hiding.automatic)
                    put("liked", hiding.liked)
                    put(
                        "playlists",
                        JsonArray(
                            sharedHiding().playlists.take(MOST_PLAYLISTS).map {
                                buildJsonObject {
                                    put("id", it.id)
                                    put("title", it.title.take(MOST_TEXT))
                                }
                            },
                        ),
                    )
                },
            )
            put("skips", JsonObject(skips.filterKeys(VIDEO_ID::matches).mapValues { JsonPrimitive(it.value) }))
            if (places.isNotEmpty()) put("places", JsonObject(places.filterKeys(VIDEO_ID::matches).mapValues { it.value.toWire() }))
        }
    val whole = mixes?.takeIf { account != null && it.account == account }?.let { JsonObject(rest + ("mixes" to it.toWire())) }
    return listOfNotNull(whole, rest).firstOrNull { it.toString().encodeToByteArray().size <= MOST_BYTES }
}

private fun Place.toWire(): JsonObject =
    buildJsonObject {
        put("at_ms", atMs)
        put("s", s)
        put("of", of)
    }

private fun ForYou.toWire(): JsonObject =
    buildJsonObject {
        put("made_ms", madeAt)
        put("day", LocalDate.fromEpochDays(day.toInt()).toString())
        put("account", account)
        put(
            "lists",
            JsonArray(
                mixes.map { mix ->
                    buildJsonObject {
                        put("discover", mix.id == DISCOVER)
                        put("title", if (mix.id == DISCOVER) "Discover" else mix.artists.joinToString(" & "))
                        put("songs", JsonArray(mix.songs.filter { VIDEO_ID.matches(it.videoId) }.map { it.toWire() }))
                    }
                },
            ),
        )
    }

/** The song as `sync_plays` writes it. */
private fun Track.toWire(): JsonElement =
    ListenRow(
        videoId = videoId,
        playedAt = 0,
        secs = 0,
        title = title,
        artistName = artists?.map { it.name },
        artistId = artists?.map { it.id.orEmpty() },
        albumName = album?.name,
        albumId = album?.id,
        durationSeconds = durationSeconds,
        thumbnails = thumbnails?.lastOrNull()?.url,
        videoType = videoType,
    ).toWire().getValue("song")

// ---- In ----

/** These settings with what [message] says laid over them. */
internal fun SharedSettings.with(
    message: JsonObject,
    now: Long,
): SharedSettings {
    var new = this
    (message["taste"] as? JsonObject)?.let { theirs ->
        val at = theirs.time("at_ms", now) ?: return@let
        val ids = (theirs["ids"] as? JsonArray)?.mapNotNull { id -> id.text()?.let(::playlistKey)?.takeIf(::isYouTubeId) } ?: return@let
        if (at > tasteAt) new = new.copy(tasteAt = at, taste = ids.take(MOST_PLAYLISTS).toSet() + taste.filterNot(::isYouTubeId))
    }
    (message["hiding"] as? JsonObject)?.let { theirs ->
        val at = theirs.time("at_ms", now) ?: return@let
        if (at <= hidingAt) return@let
        val playlists =
            (theirs["playlists"] as? JsonArray)?.mapNotNull { it as? JsonObject }?.mapNotNull { p ->
                p["id"].text()?.let(::playlistKey)?.takeIf(::isYouTubeId)?.let { HiddenPlaylist(it, p["title"].text().orEmpty()) }
            }
        new =
            new.copy(
                hidingAt = at,
                hiding =
                    hiding.copy(
                        automatic = theirs["automatic"].yes() ?: hiding.automatic,
                        liked = theirs["liked"].yes() ?: hiding.liked,
                        playlists =
                            playlists?.let { all ->
                                all.distinctBy { it.id }.take(MOST_PLAYLISTS) + hiding.playlists.filterNot { isYouTubeId(it.id) }
                            } ?: hiding.playlists,
                    ),
            )
    }
    (message["skips"] as? JsonObject)?.let { theirs ->
        val counts =
            theirs.entries
                .take(SKIPS_KEPT)
                .mapNotNull { (id, n) -> (n as? JsonPrimitive)?.intOrNull?.takeIf { it in 1..MOST_SKIPS && VIDEO_ID.matches(id) }?.let { id to it } }
                .toMap()
        // The new ones first: when there are too many, the songs skipped here lately stay.
        val all = (counts - skips.keys) + skips.mapValues { (id, n) -> maxOf(n, counts[id] ?: 0) }
        if (all != skips) new = new.copy(skips = all.entries.toList().takeLast(SKIPS_KEPT).associate { it.key to it.value })
    }
    (message["places"] as? JsonObject)?.let { theirs ->
        val good =
            theirs.entries
                .take(PLACES_KEPT)
                .mapNotNull { (id, p) -> (p as? JsonObject)?.toPlace(now)?.takeIf { VIDEO_ID.matches(id) }?.let { id to it } }
                .toMap()
        new = new.copy(places = places.newest(good))
    }
    return new
}

private fun JsonObject.toPlace(now: Long): Place? {
    val of = this["of"].number()?.takeIf { it in 0..DAY_MS / 1000 } ?: return null
    val s = this["s"].number()?.takeIf { it in 0..of } ?: return null
    return Place(time("at_ms", now) ?: return null, s.toInt(), of.toInt())
}

/** The mixes in [message], or null when they are not [account]'s or not whole. */
internal fun mixesFrom(
    message: JsonObject,
    account: String?,
    now: Long,
): ForYou? {
    val theirs = message["mixes"] as? JsonObject ?: return null
    val whose = theirs["account"].text()?.takeIf(MARK::matches) ?: return null
    if (whose != account) return null
    val at = theirs.time("made_ms", now) ?: return null
    val day = theirs["day"].text()?.let { runCatching { LocalDate.parse(it) }.getOrNull() } ?: return null
    val lists =
        (theirs["lists"] as? JsonArray).orEmpty().mapNotNull { it as? JsonObject }.take(MIXES + 1).mapIndexedNotNull { i, list ->
            val songs = (list["songs"] as? JsonArray).orEmpty().take(MOST_SONGS).mapNotNull { it.toTrack() }.distinctBy { it.videoId }
            when {
                songs.isEmpty() -> null
                list["discover"].yes() == true -> Mix(DISCOVER, emptyList(), songs)
                // One name as it came, for it is only ever shown.
                else -> Mix("mix$i", listOf(list["title"].text().orEmpty()), songs)
            }
        }
    if (lists.isEmpty()) return null
    return ForYou(day = day.toEpochDays().toLong(), mixes = lists.distinctBy { it.id }, madeAt = at, account = whose)
}

private fun JsonElement.toTrack(): Track? {
    val song = this as? JsonObject ?: return null
    val id = song["id"].text()?.takeIf(VIDEO_ID::matches) ?: return null
    val artists = (song["artists"] as? JsonArray).orEmpty().mapNotNull { it as? JsonObject }.take(MOST_ARTISTS)
    val album = song["album"] as? JsonObject
    return ListenRow(
        videoId = id,
        playedAt = 0,
        secs = 0,
        title = song["title"].text()?.takeIf { it.isNotBlank() } ?: return null,
        artistName = artists.map { it["name"].text().orEmpty() },
        artistId = artists.map { it["id"].text()?.takeIf(::isYouTubeId).orEmpty() },
        albumName = album?.get("name").text(),
        albumId = album?.get("id").text()?.takeIf(::isYouTubeId),
        durationSeconds = song["duration_s"].number()?.takeIf { it in 0..DAY_MS / 1000 }?.toInt() ?: 0,
        // Longer than a text may be, and only from where YouTube keeps its pictures.
        thumbnails = song.str("thumbnail")?.takeIf(PICTURE::matches),
        videoType = if (song["video"].yes() == true) "MUSIC_VIDEO_TYPE_OMV" else "MUSIC_VIDEO_TYPE_ATV",
    ).toTrack()
}

/** A play as a song that can be played; null for one the phone never learnt the title of. */
internal fun ListenRow.toTrack(): Track? {
    val name = title ?: return null
    return Track(
        album = albumId?.let { id -> albumName?.let { Album(id, it) } },
        artists = artistName?.mapIndexed { i, artist -> Artist(artistId?.getOrNull(i)?.takeIf { it.isNotBlank() }, artist) },
        duration = null,
        durationSeconds = durationSeconds,
        isAvailable = true,
        isExplicit = false,
        likeStatus = null,
        thumbnails = thumbnails?.let { listOf(Thumbnail(544, it, 544)) },
        title = name,
        videoId = videoId,
        videoType = videoType,
        category = null,
        feedbackTokens = null,
        resultType = null,
    )
}
