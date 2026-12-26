package com.simohypers.limusic.domain.foryou

import com.simohypers.limusic.domain.data.model.browse.album.Track
import com.simohypers.limusic.domain.utils.BlockList
import kotlinx.serialization.Serializable
import kotlin.math.sqrt
import kotlin.random.Random

/*
 * "For you" (docs/xrnzic/for-you.md): mixes made on the phone from the listener's own songs. Plain
 * functions, no network and no storage. Laptop xrnzic follows the same rules, so the numbers change
 * there too.
 */

const val SEEDS = 24
const val SEEDS_PER_ARTIST = 2
const val FEWEST_SONGS = 3
const val MIXES = 6
const val MIX_SONGS = 40
const val MIX_SONGS_PER_ARTIST = 3

/** One song in this many is one the listener already has. */
const val KNOWN_EVERY = 4
const val SHARED_SONGS = 3
const val SHARED_ARTISTS = 2
const val DISCOVER = "discover"

/** What YouTube answered when asked what goes with [seed], in its order. */
data class Radio(
    val seed: Track,
    val songs: List<Track>,
)

/** One card. [artists] name it; Discover ([DISCOVER]) has none and is named by the screen. */
@Serializable
data class Mix(
    val id: String,
    val artists: List<String>,
    val songs: List<Track>,
)

@Serializable
data class ForYou(
    /** Days since 1970: a new one draws again. */
    val day: Long,
    /** How often Refresh was pressed that day. */
    val draw: Int = 0,
    /** The playlists picked as taste when it was made. */
    val taste: Set<String> = emptySet(),
    val mixes: List<Mix> = emptyList(),
    /** When they were made, in ms, on whichever linked device made them. */
    val madeAt: Long = 0,
    /** Whose they are: the hash linked devices compare, empty signed out, null when it was not known. */
    val account: String? = null,
)

private fun norm(s: String) = s.trim().lowercase()

/** The first credited artist, the one a song counts for. */
private fun Track.lead(): String =
    artists
        ?.firstOrNull()
        ?.name
        ?.let(::norm)
        .orEmpty()

private fun Track.artistKeys(): List<String> = artists.orEmpty().flatMap { listOfNotNull(it.id?.takeIf(String::isNotBlank), norm(it.name).takeIf(String::isNotEmpty)) }

/** The same recording often has several ids (single, album): title and artist tell it apart too. */
private fun Track.recording(): String = norm(title) + "\n" + lead()

/** Lets through at most [max] songs by one artist. */
private class Quota(
    private val max: Int,
) {
    private val counts = HashMap<String, Int>()

    fun takes(track: Track): Boolean {
        val lead = track.lead()
        // Nobody credited: nothing to count it under.
        if (lead.isEmpty()) return true
        val n = counts[lead] ?: 0
        if (n >= max) return false
        counts[lead] = n + 1
        return true
    }
}

/** Track.isAvailable is not asked: playlists and the player's queue fill it with false for songs that play. */
fun Track.mayBeSeed(
    blocks: BlockList,
    skipped: Set<String>,
) = !blocks.blocks(this) && videoId !in skipped

/**
 * Today's songs to ask about: two thirds from [taste], one third from [recent], each filling in for
 * the other when it is short. Empty when there are too few songs to learn from.
 */
fun drawSeeds(
    taste: List<Track>,
    recent: List<Track>,
    random: Random,
): List<Track> {
    val seen = HashSet<String>()
    if ((taste + recent).distinctBy { it.recording() }.size < FEWEST_SONGS) return emptyList()
    val quota = Quota(SEEDS_PER_ARTIST)
    val seeds = mutableListOf<Track>()
    val own = taste.shuffled(random)
    val played = recent.shuffled(random)

    fun take(
        from: List<Track>,
        upTo: Int,
    ) {
        for (track in from) {
            if (seeds.size >= upTo) return
            if (track.recording() !in seen && quota.takes(track)) {
                seen += track.recording()
                seeds += track
            }
        }
    }
    take(own, SEEDS * 2 / 3)
    take(played, seeds.size + SEEDS / 3)
    take(own, SEEDS)
    take(played, SEEDS)
    return seeds
}

/** The candidates of [radios], best first: a song near the top of several radios wins. */
private fun ranked(radios: List<Radio>): List<Track> {
    val score = LinkedHashMap<String, Double>()
    val tracks = HashMap<String, Track>()
    for (radio in radios) {
        radio.songs.distinctBy { it.recording() }.forEachIndexed { place, track ->
            val key = track.recording()
            tracks.getOrPut(key) { track }
            score[key] = (score[key] ?: 0.0) + 1 / sqrt(3.0 + place)
        }
    }
    return score.entries.sortedByDescending { it.value }.map { tracks.getValue(it.key) }
}

/** Which radios belong together: they share [SHARED_SONGS] songs or [SHARED_ARTISTS] artists. */
private fun together(
    a: Radio,
    b: Radio,
): Boolean {
    val songs = a.songs.mapTo(HashSet()) { it.recording() }
    if (b.songs.mapTo(HashSet()) { it.recording() }.count { it in songs } >= SHARED_SONGS) return true
    val artists = a.songs.mapTo(HashSet()) { it.lead() } - ""
    return b.songs.mapTo(HashSet()) { it.lead() }.count { it in artists } >= SHARED_ARTISTS
}

/**
 * The radios in groups, biggest first. The one with the most partners left takes them along, again
 * and again: following partners of partners would put a whole library into one mix. Those left alone
 * join the last group.
 */
fun groups(radios: List<Radio>): List<List<Radio>> {
    val partners = radios.indices.map { i -> radios.indices.filter { it != i && together(radios[i], radios[it]) } }
    val left = radios.indices.toMutableSet()
    val groups = mutableListOf<List<Int>>()
    while (groups.size < MIXES) {
        val centre = left.maxByOrNull { i -> partners[i].count { it in left } } ?: break
        val with = partners[centre].filter { it in left }
        if (with.isEmpty()) break
        groups += listOf(centre) + with
        left -= groups.last().toSet()
    }
    val alone = left.filter { i -> partners[i].none { it in left } }
    if (alone.isNotEmpty()) {
        if (groups.isEmpty()) groups += alone else groups[groups.lastIndex] = groups.last() + alone
    }
    return groups.map { group -> group.map { radios[it] } }
}

/** The two artists with the most seeds here; the first ones asked about win a tie. */
private fun names(group: List<Radio>): List<String> =
    group
        .mapNotNull { it.seed.artists?.firstOrNull()?.name?.trim()?.takeIf(String::isNotEmpty) }
        .groupBy(::norm)
        .values
        .sortedByDescending { it.size }
        .take(2)
        .map { it.first() }

/**
 * Discover, then the mixes. [taste] is every song of the taste playlists, [recent] what was played
 * here, [skipped] the ids of songs skipped twice.
 */
fun mixes(
    radios: List<Radio>,
    taste: List<Track>,
    recent: List<Track>,
    blocks: BlockList,
    skipped: Set<String>,
): List<Mix> {
    val answered = radios.filter { it.songs.isNotEmpty() }
    if (answered.isEmpty()) return emptyList()

    fun welcome(track: Track) = !blocks.blocks(track) && track.videoId !in skipped
    val own = (taste + answered.map { it.seed }).filter(::welcome).distinctBy { it.recording() }
    val have = (taste + answered.map { it.seed }).flatMapTo(HashSet()) { listOf(it.videoId, it.recording()) }

    fun has(track: Track) = track.videoId in have || track.recording() in have

    val known = (taste + recent + answered.map { it.seed }).flatMapTo(HashSet()) { it.artistKeys() }
    val quota = Quota(MIX_SONGS_PER_ARTIST)
    val discover =
        ranked(answered)
            .filter { welcome(it) && !has(it) && it.artistKeys().none { key -> key in known } }
            .filter(quota::takes)
            .take(MIX_SONGS)

    val made =
        groups(answered).mapIndexedNotNull { i, group ->
            val all = ranked(group).filter(::welcome)
            val leads = group.mapTo(HashSet()) { it.seed.lead() }
            // Theirs: what these radios hold too, then more by the artists asked about.
            val theirs = (all.filter(::has) + own.filter { it.lead() in leads }).distinctBy { it.recording() }
            val songs = weave(all.filterNot(::has), theirs)
            if (songs.isEmpty()) null else Mix("mix$i", names(group), songs)
        }
    return listOfNotNull(Mix(DISCOVER, emptyList(), discover).takeIf { discover.isNotEmpty() }) + made
}

/** Up to [MIX_SONGS] of [fresh] with one of [theirs] in every [KNOWN_EVERY], evenly spread. */
private fun weave(
    fresh: List<Track>,
    theirs: List<Track>,
): List<Track> {
    val quota = Quota(MIX_SONGS_PER_ARTIST)
    val new = fresh.iterator()
    val own = theirs.iterator()

    fun Iterator<Track>.next(quota: Quota): Track? {
        while (hasNext()) next().let { if (quota.takes(it)) return it }
        return null
    }
    val out = mutableListOf<Track>()
    while (out.size < MIX_SONGS) {
        val slot = out.size % KNOWN_EVERY == KNOWN_EVERY - 1
        out += (if (slot) own.next(quota) else null) ?: new.next(quota) ?: break
    }
    return out.distinctBy { it.videoId }
}

/** A song counts as played once half of it, or two minutes, was heard. */
fun countsAsPlayed(
    secs: Long,
    durationSecs: Int?,
): Boolean = secs >= if (durationSecs != null && durationSecs > 0) minOf(durationSecs / 2.0, 120.0) else 120.0

/** A playlist that can be picked as taste. [id] is YouTube's without "VL", or `local:<n>`. */
data class TasteList(
    val id: String,
    val title: String,
)

/** The playlists learnt from: the ones picked, or all of them when none of the picked is left. */
fun tasteLists(
    library: List<TasteList>,
    picked: Set<String>,
): List<TasteList> = library.filter { it.id in picked }.ifEmpty { library }
