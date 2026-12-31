package com.simohypers.limusic.domain.listening

import com.simohypers.limusic.domain.data.player.LiveStreamRegistry
import com.simohypers.limusic.domain.foryou.notePlaces
import com.simohypers.limusic.domain.foryou.places
import com.simohypers.limusic.domain.manager.DataStoreManager
import com.simohypers.limusic.domain.mediaservice.player.MediaPlayerInterface
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import kotlin.math.abs
import kotlin.time.Clock
import kotlin.time.ExperimentalTime

/** How an episode sounds. */
data class EpisodeSound(
    val evenVoices: Boolean = false,
    val shorterPauses: Boolean = false,
)

/**
 * Podcasts and long things (docs/xrnzic/listening.md): they go on where they stopped, and an episode
 * has a speed and a sound of its own. The player's handler says what happens to the player, on its
 * thread; the screens read [skips] and [offer].
 */
class Listening(
    private val store: DataStoreManager,
    /** In a Listen Together room, where nothing here is done to what plays. */
    private val inRoom: () -> Boolean,
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Main),
    private val now: () -> Long = ::nowMs,
) {
    /** The way back from a jump, or to the start when it went on from its place. */
    data class Offer(
        val id: String,
        val to: Double,
        val startOver: Boolean,
    )

    private class Play(
        val id: String,
        val episode: Boolean,
        val live: Boolean,
    ) {
        /** Whether it goes on from a place is still open: it has no length yet. */
        var open = false
        var at = 0.0
        var length = 0.0
        var sinceWritten = 0L

        /** Heard, or moved by hand, since it was last written. What only waited has nothing to say. */
        var heard = false

        /** When this phone was last on it: a newer place is another device's. */
        var mine: Long? = null

        /** Playing again, and nothing written since: another device's place may still come in. */
        var back = false

        val long get() = !live && isLong(episode, length)
    }

    /** Another device plays the sound: nothing here is done to it either. */
    var casting = false

    private fun away() = casting || inRoom()

    private var play: Play? = null
    private var player: MediaPlayerInterface? = null

    /** Null while nothing is paused, and once the pause was gone back for. */
    private var pausedAt: Long? = null
    private var pause: Job? = null

    /** What [HERE_KEY] had when the app started. */
    private var closed: Map<String, Place> = emptyMap()

    /** The store's, and what is on its way there. */
    private val places = MutableStateFlow<Map<String, Place>>(emptyMap())

    private val _offer = MutableStateFlow<Offer?>(null)
    val offer: StateFlow<Offer?> = _offer.asStateFlow()

    private val _episode = MutableStateFlow(false)

    /** A podcast episode plays. */
    val episode: StateFlow<Boolean> = _episode.asStateFlow()

    val skips: StateFlow<Skips> =
        combine(store.skipsBack(), store.skipsForward(), ::Skips).stateIn(scope, SharingStarted.Eagerly, Skips())

    /** Speed and pitch for what plays: an episode's own speed, or what songs are set to. */
    val tempo: Flow<Pair<Float, Int>> =
        combine(store.playbackSpeed, store.pitch, store.episodeSpeed(), episode) { speed, pitch, own, episode ->
            if (episode) own to 0 else speed to pitch
        }.distinctUntilChanged()

    /** Null for anything but an episode. */
    val sound: Flow<EpisodeSound?> =
        combine(store.evenVoices(), store.shorterPauses(), episode) { voices, pauses, episode ->
            if (episode) EpisodeSound(voices, pauses) else null
        }.distinctUntilChanged()

    init {
        scope.launch {
            // Where the app was killed, which no pause wrote down.
            store.getString(HERE_KEY).first()?.let { runCatching { Json.decodeFromString<Map<String, Place>>(it) }.getOrNull() }?.let {
                closed = it
                store.notePlaces(it)
            }
            store.places().collect { stored -> places.update { it.newest(stored) } }
        }
    }

    /**
     * [id] starts, whatever was playing is left. [fromTop] unless it was asked to start further in:
     * then it goes on where it stopped last time.
     */
    fun began(
        id: String,
        episode: Boolean,
        length: Double,
        player: MediaPlayerInterface,
        fromTop: Boolean,
    ) {
        write(share = true)
        pause?.cancel()
        pausedAt = null
        this.player = player
        val new = Play(id, episode, LiveStreamRegistry.isLive(id))
        // The first thing there is stands where the app was closed.
        if (play == null && !fromTop) new.mine = closed[id]?.atMs
        play = new
        _offer.value = null
        _episode.value = episode && !new.live
        if (!fromTop) return
        // A moment later: the player says that something starts before it has loaded it.
        if (isLong(episode, length)) scope.launch { if (play === new) goOn(new) } else new.open = length <= 0
    }

    private fun goOn(play: Play) {
        if (play.live || away()) return
        val place = places.value[play.id] ?: return
        val from = startFrom(place.s, (now() - place.atMs) / 1000) ?: return
        play.at = from.toDouble()
        player?.seekTo(from * 1000L)
        _offer.value = Offer(play.id, 0.0, startOver = true)
    }

    /** The player's position, [wallMs] after the last call. While tracks cross it can be the other one's. */
    fun tick(
        player: MediaPlayerInterface,
        wallMs: Long,
        crossing: Boolean,
    ) {
        val play = play ?: return
        if (crossing || player.currentMediaItem?.mediaId?.endsWith(play.id) != true) return
        play.at = player.currentPosition / 1000.0
        play.length = player.duration.coerceAtLeast(0) / 1000.0
        if (play.open && play.length > 0) {
            play.open = false
            if (play.long && play.at < JUST_BEGUN) goOn(play)
        }
        play.heard = true
        play.sinceWritten += wallMs
        if (play.sinceWritten < WRITE_EVERY_MS) return
        if (!play.back || !follow(play)) write(share = false)
        play.back = false
    }

    /** Another device went on with [play] since this phone was last on it: so does this one, from there. */
    private fun follow(play: Play): Boolean {
        val player = player ?: return false
        val mine = play.mine ?: return false
        val place = places.value[play.id]?.takeIf { it.atMs > mine } ?: return false
        val to = startFrom(place.s, (now() - place.atMs) / 1000) ?: return false
        val here = player.currentPosition / 1000.0
        if (away() || !play.long || abs(to - here) < JUMP) return false
        play.at = to.toDouble()
        play.heard = false
        play.mine = now()
        play.sinceWritten = 0
        player.seekTo(to * 1000L)
        _offer.value = Offer(play.id, here, startOver = false)
        return true
    }

    /** The listener put it at [to], and there it stays. */
    private fun moved(to: Double) {
        val play = play ?: return
        play.at = to
        play.heard = true
        play.mine = now()
    }

    /** Writes down where it is; [share] when it stopped there, which linked devices hear of. */
    private fun write(share: Boolean) {
        val play = play ?: return
        play.sinceWritten = 0
        // Not heard since: another device may have gone on with it, and its place stands.
        if (!play.long || away() || !play.heard) return
        val s = placeAt(play.at, play.length) ?: return
        val here = Place(now(), s, play.length.toInt())
        val new = mapOf(play.id to here)
        play.mine = here.atMs
        scope.launch { store.putString(HERE_KEY, Json.encodeToString(new)) }
        if (!share) return
        play.heard = false
        // Nothing new: the same place, or heard whole in one go with no place to take back.
        val was = places.value[play.id]
        if (if (was == null) s == 0 else was.s == s) return
        places.update { it.newest(new) }
        scope.launch { store.notePlaces(new) }
    }

    /** Paused by the listener, or at the queue's end. After a minute a long thing waits a little earlier. */
    fun paused() {
        val play = play ?: return
        player?.let { play.at = it.currentPosition / 1000.0 }
        write(share = true)
        if (!play.long) return
        pausedAt = now()
        pause?.cancel()
        pause =
            scope.launch {
                delay(COLD_SECS * 1000)
                stepBack()
            }
    }

    /** Playing again. The wait above sleeps when the phone does, so a long pause can end first. */
    fun resumed() {
        pause?.cancel()
        val followed = play?.let { it.back = true; follow(it) } == true
        if (!followed && pausedAt?.let { now() - it >= COLD_SECS * 1000 } == true) stepBack()
        pausedAt = null
    }

    private fun stepBack() {
        pausedAt = null
        val player = player ?: return
        if (away() || placeAt(player.currentPosition / 1000.0, player.duration / 1000.0).let { it == null || it == 0 }) return
        player.seekTo(player.currentPosition - BACK_SECS * 1000)
    }

    /** The seconds back or forward. */
    fun skip(
        player: MediaPlayerInterface,
        backwards: Boolean,
    ) {
        val by = skips.value.of(backwards) * 1000L
        val to = if (backwards) player.currentPosition - by else player.currentPosition + by
        // Never past the end, which has no sound: what follows it comes a moment later.
        val inside = if (player.duration > 0) to.coerceIn(0, player.duration) else to.coerceAtLeast(0)
        moved(inside / 1000.0)
        player.seekTo(inside)
    }

    /** The seek bar is about to go [to] there. From far away in something long, that offers the way back. */
    fun jumping(
        player: MediaPlayerInterface,
        to: Double,
    ) {
        val play = play ?: return
        play.length = player.duration.coerceAtLeast(0) / 1000.0
        if (!play.long || away()) return
        moved(to)
        // Looking for something takes a few jumps: the way back is from the first.
        val from = _offer.value?.takeUnless { it.startOver }?.to ?: (player.currentPosition / 1000.0)
        _offer.value = if (abs(to - from) >= JUMP) Offer(play.id, from, startOver = false) else null
    }

    fun accept(offer: Offer) {
        drop(offer)
        if (play?.id == offer.id) player?.seekTo((offer.to * 1000).toLong())
    }

    /** It stood long enough. */
    fun drop(offer: Offer) {
        _offer.compareAndSet(offer, null)
    }

    private companion object {
        /** The last place of what plays, apart from the rest: those are sent when they change. */
        const val HERE_KEY = "xrnzic_place_here"
        const val WRITE_EVERY_MS = 10_000L
        const val JUST_BEGUN = 5.0
        const val JUMP = 60.0
    }
}

@OptIn(ExperimentalTime::class)
private fun nowMs() = Clock.System.now().toEpochMilliseconds()
