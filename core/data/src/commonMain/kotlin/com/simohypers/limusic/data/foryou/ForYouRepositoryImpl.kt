package com.simohypers.limusic.data.foryou

import com.simohypers.limusic.data.db.datasource.LocalDataSource
import com.simohypers.limusic.data.io.fileDir
import com.simohypers.limusic.data.io.fileSystem
import com.simohypers.limusic.data.mapping.toListTrack
import com.simohypers.limusic.domain.data.entities.LocalPlaylistEntity
import com.simohypers.limusic.domain.data.model.browse.album.Track
import com.simohypers.limusic.domain.data.model.browse.playlist.PlaylistBrowse
import com.simohypers.limusic.domain.extension.now
import com.simohypers.limusic.domain.foryou.ForYou
import com.simohypers.limusic.domain.foryou.ForYouRepository
import com.simohypers.limusic.domain.foryou.Hiding
import com.simohypers.limusic.domain.foryou.LIKED_MUSIC
import com.simohypers.limusic.domain.foryou.Mix
import com.simohypers.limusic.domain.foryou.Radio
import com.simohypers.limusic.domain.foryou.SavedPlaylist
import com.simohypers.limusic.domain.foryou.TasteList
import com.simohypers.limusic.domain.foryou.countsAsPlayed
import com.simohypers.limusic.domain.foryou.drawSeeds
import com.simohypers.limusic.domain.foryou.hiding
import com.simohypers.limusic.domain.foryou.isAutomaticPlaylist
import com.simohypers.limusic.domain.foryou.localPlaylistKey
import com.simohypers.limusic.domain.foryou.mayBeSeed
import com.simohypers.limusic.domain.foryou.mixes
import com.simohypers.limusic.domain.foryou.playlistKey
import com.simohypers.limusic.domain.foryou.setTastePick
import com.simohypers.limusic.domain.foryou.skippedTwice
import com.simohypers.limusic.domain.foryou.tasteLists
import com.simohypers.limusic.domain.foryou.tastePicks
import com.simohypers.limusic.domain.manager.DataStoreManager
import com.simohypers.limusic.domain.repository.LocalPlaylistRepository
import com.simohypers.limusic.domain.repository.PlaylistRepository
import com.simohypers.limusic.domain.repository.SongRepository
import com.simohypers.limusic.domain.utils.Resource
import com.simohypers.limusic.domain.utils.pickFilter
import com.simohypers.limusic.domain.utils.toSongEntity
import com.simohypers.limusic.domain.utils.toTrack
import com.simohypers.limusic.kotlinytmusicscraper.YouTube
import com.simohypers.limusic.logger.Logger
import io.ktor.client.plugins.ClientRequestException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okio.Path
import okio.Path.Companion.toPath
import kotlin.random.Random
import kotlin.time.Clock
import kotlin.time.ExperimentalTime

/**
 * "For you": gathers what the listener has and played, asks YouTube signed out what goes with some
 * of it, and leaves the rest to the plain functions in the domain's ForYou.kt. Everything it keeps
 * is in app storage; the song ids of the seeds are all that leaves the phone.
 */
@OptIn(ExperimentalTime::class)
internal class ForYouRepositoryImpl(
    private val store: DataStoreManager,
    private val local: LocalDataSource,
    private val youTube: YouTube,
    private val playlists: PlaylistRepository,
    private val localPlaylists: LocalPlaylistRepository,
    private val songs: SongRepository,
    private val account: AccountMark,
) : ForYouRepository {
    private val dir = "${fileDir()}/for-you".toPath()
    private val radios = dir / "radios"
    private val file = dir / "mixes.json"
    private val json = Json { ignoreUnknownKeys = true }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val lock = Mutex()

    /** Seconds since 1970 when YouTube last refused: opening Home again doesn't ask before an hour is over. */
    private var refusedAt = 0L

    override val mixes = MutableStateFlow<List<Mix>>(emptyList())
    override val made = MutableStateFlow<ForYou?>(null)
    override val making = MutableStateFlow(false)
    override val hiding = store.hiding().stateIn(scope, SharingStarted.Eagerly, Hiding())

    init {
        scope.launch { lock.withLock { load() } }
    }

    private fun load(): ForYou? =
        made.value ?: read<ForYou>(file)?.also {
            made.value = it
            mixes.value = it.mixes
        }

    private fun keep(new: ForYou) {
        write(file, new)
        made.value = new
        mixes.value = new.mixes
    }

    override suspend fun receive(theirs: ForYou) =
        withContext(Dispatchers.IO) {
            lock.withLock {
                if (theirs.madeAt <= (load()?.madeAt ?: 0)) return@withLock
                // Under this phone's own picks: the day's mixes are there, and it makes none itself.
                keep(theirs.copy(taste = learntFrom()))
                Logger.i(TAG, "${theirs.mixes.size} mixes from a linked device")
            }
        }

    private suspend fun learntFrom(): Set<String> = store.tastePicks().first() + listOfNotNull("account".takeIf { signedIn() })

    override fun update() = make(redraw = false)

    override fun redraw() = make(redraw = true)

    private fun make(redraw: Boolean) {
        scope.launch {
            lock.withLock {
                val day = now().date.toEpochDays().toLong()
                val from = learntFrom()
                val last = load()
                if (!redraw) {
                    if (last != null && last.day == day && last.taste == from) return@withLock
                    if (seconds() - refusedAt < 3600) return@withLock
                }
                val draw = if (last?.day == day) last.draw + (if (redraw) 1 else 0) else 0
                making.value = true
                try {
                    build(day, draw, from)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Logger.w(TAG, "mixes not made: ${e.message}")
                } finally {
                    making.value = false
                }
            }
        }
    }

    private suspend fun build(
        day: Long,
        draw: Int,
        from: Set<String>,
    ) {
        val blocks = store.pickFilter()
        val skipped = store.skippedTwice()
        val taste = taste()
        val recent = recent()

        fun usable(track: Track) = track.mayBeSeed(blocks, skipped)
        val seeds = drawSeeds(taste.filter(::usable), recent.filter(::usable), Random(day * 1000 + draw))
        Logger.i(TAG, "${taste.size} songs of the listener's, ${recent.size} played lately, ${seeds.size} to ask about")
        if (seeds.isEmpty()) return
        forgetOldRadios()
        // Nothing came (offline, refused): what was there stays, and Home tries again later.
        val new = mixes(ask(seeds), taste, recent, blocks, skipped).ifEmpty { return }
        val at = maxOf(Clock.System.now().toEpochMilliseconds(), (made.value?.madeAt ?: 0) + 1)
        keep(ForYou(day, draw, from, new, at, account.now()))
        Logger.i(TAG, "${new.size} mixes made")
    }

    private suspend fun signedIn() = store.loggedIn.first() == DataStoreManager.TRUE

    // What is learnt from

    override suspend fun library(): List<TasteList> =
        withContext(Dispatchers.IO) {
            val account = if (signedIn()) playlists.getLibraryPlaylist().firstOrNull().orEmpty() else emptyList()
            val phone = localPlaylists.getAllLocalPlaylists().first()
            val liked = songs.getLikedSongs().first().isNotEmpty() || account.any { playlistKey(it.browseId) == LIKED_MUSIC }
            phone.map { TasteList(localPlaylistKey(it.id), it.title) } +
                account
                    .map { TasteList(playlistKey(it.browseId), it.title) }
                    // YouTube's mixes, and Episodes for later.
                    .filterNot { isAutomaticPlaylist(it.id) || it.id == LIKED_MUSIC || it.id == "SE" } +
                listOfNotNull(TasteList(LIKED_MUSIC, "").takeIf { liked })
        }

    private suspend fun taste(): List<Track> {
        val library = library()
        val picked = store.tastePicks().first()
        val everything = library.none { it.id in picked }
        return tasteLists(library, picked).take(MOST_LISTS).flatMap { list ->
            val id = list.id.removePrefix("local:")
            when {
                // The phone keeps the account's likes too.
                list.id == LIKED_MUSIC -> songs.getLikedSongs().first().mapNotNull { runCatching { it.toTrack() }.getOrNull() }
                id != list.id -> localPlaylists.getFullPlaylistTracks(id.toLong()).mapNotNull { runCatching { it.toTrack() }.getOrNull() }
                // Someone else's playlist, only saved, counts when it was picked.
                else -> playlist(id)?.takeIf { it.owned || !everything }?.tracks.orEmpty()
            }
        }
    }

    private suspend fun playlist(id: String): PlaylistBrowse? =
        (playlists.getFullPlaylistData(id, "").firstOrNull { it is Resource.Success || it is Resource.Error } as? Resource.Success)?.data

    private suspend fun recent(): List<Track> =
        local
            .getAllListensSince(seconds() - RECENT_S, MOST_LISTENS)
            .filter { countsAsPlayed(it.secs, it.durationSeconds) && it.videoType?.contains("PODCAST") != true }
            .distinctBy { it.videoId }
            .mapNotNull { it.toTrack() }

    // What goes with it

    /** Asks about [seeds], three at a time, until YouTube refuses once. */
    private suspend fun ask(seeds: List<Track>): List<Radio> {
        val answers = mutableListOf<Radio>()
        for (few in seeds.chunked(AT_ONCE)) {
            val round = coroutineScope { few.map { seed -> async { seed to radio(seed.videoId) } }.awaitAll() }
            round.forEach { (seed, answer) -> answer.getOrNull()?.let { answers += Radio(seed, it) } }
            val refused = round.any { (_, answer) -> (answer.exceptionOrNull() as? ClientRequestException)?.response?.status?.value in REFUSALS }
            if (refused) {
                refusedAt = seconds()
                Logger.w(TAG, "YouTube refused after ${answers.size} answers")
            }
            // Refused, or no network at all: no use asking on.
            if (refused || round.all { it.second.isFailure }) break
        }
        return answers
    }

    private suspend fun radio(videoId: String): Result<List<Track>> {
        val file = radios / "$videoId.json"
        read<Kept>(file)?.takeIf { seconds() - it.at in 0 until KEPT_S }?.let { return Result.success(it.songs) }
        return youTube.songRadio(videoId).map { it.toListTrack() }.onSuccess { if (it.isNotEmpty()) write(file, Kept(seconds(), it)) }
    }

    private fun forgetOldRadios() {
        if (!fileSystem().exists(radios)) return
        fileSystem().list(radios).forEach { file ->
            val at = fileSystem().metadataOrNull(file)?.lastModifiedAtMillis ?: 0
            if (seconds() - at / 1000 > KEPT_S) fileSystem().delete(file)
        }
    }

    // Playlists on this phone

    override suspend fun savePlaylist(
        title: String,
        songs: List<Track>,
    ): SavedPlaylist? =
        withContext(Dispatchers.IO) {
            if (signedIn()) {
                // Private: createPlaylist asks for that unless told otherwise.
                youTube
                    .createPlaylist(title, songs.map { it.videoId }.distinct())
                    .onFailure { Logger.w(TAG, "playlist not made: ${it.message}") }
                    .getOrNull()
                    ?.let { SavedPlaylist.InAccount(it.playlistId) }
            } else {
                keepAsPlaylist(title, songs, null)?.let { SavedPlaylist.OnPhone(it) }
            }
        }

    private suspend fun keepAsPlaylist(
        title: String,
        songs: List<Track>,
        cover: String?,
    ): Long? =
        withContext(Dispatchers.IO) {
            val unique = songs.distinctBy { it.videoId }
            runCatching {
                local.insertSongs(unique.map { it.toSongEntity() })
                val ids = unique.map { it.videoId }
                local.insertLocalPlaylistWithTracks(LocalPlaylistEntity(title = title, thumbnail = cover, tracks = ids), ids)
            }.onFailure { Logger.w(TAG, "playlist not kept: ${it.message}") }.getOrNull()?.takeIf { it != -1L }
        }

    override suspend fun copyPlaylist(id: String): Long? {
        val from = playlist(playlistKey(id))?.takeIf { it.tracks.isNotEmpty() } ?: return null
        val copy = keepAsPlaylist(from.title, from.tracks, from.thumbnails.lastOrNull()?.url) ?: return null
        // With nothing picked every playlist counts already.
        if (store.tastePicks().first().isNotEmpty()) store.setTastePick(localPlaylistKey(copy), true)
        redraw()
        return copy
    }

    // Files

    @Serializable
    private class Kept(
        val at: Long,
        val songs: List<Track>,
    )

    private inline fun <reified T> read(file: Path): T? =
        runCatching { if (fileSystem().exists(file)) json.decodeFromString<T>(fileSystem().read(file) { readUtf8() }) else null }.getOrNull()

    private inline fun <reified T> write(
        file: Path,
        value: T,
    ) {
        runCatching {
            fileSystem().createDirectories(file.parent!!)
            val new = file.parent!! / "${file.name}.new"
            fileSystem().write(new) { writeUtf8(json.encodeToString(value)) }
            fileSystem().atomicMove(new, file)
        }.onFailure { Logger.w(TAG, "${file.name} not written: ${it.message}") }
    }

    private fun seconds() = Clock.System.now().epochSeconds

    private companion object {
        const val TAG = "ForYou"
        const val AT_ONCE = 3
        const val KEPT_S = 7 * 86_400L
        const val RECENT_S = 90 * 86_400L
        const val MOST_LISTENS = 2000

        /** Each of the account's is a request or more. */
        const val MOST_LISTS = 50
        val REFUSALS = listOf(403, 429)
    }
}
