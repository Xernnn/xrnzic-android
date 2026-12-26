package com.simohypers.limusic.data.skipping

import com.simohypers.limusic.data.io.fileDir
import com.simohypers.limusic.domain.data.entities.DownloadState
import com.simohypers.limusic.domain.data.player.LiveStreamRegistry
import com.simohypers.limusic.domain.manager.DataStoreManager
import com.simohypers.limusic.domain.mediaservice.Listen
import com.simohypers.limusic.domain.mediaservice.player.MediaPlayerInterface
import com.simohypers.limusic.domain.repository.ListenTogetherRepository
import com.simohypers.limusic.domain.repository.SongRepository
import com.simohypers.limusic.domain.skipping.Marked
import com.simohypers.limusic.domain.skipping.Part
import com.simohypers.limusic.domain.skipping.PartJumper
import com.simohypers.limusic.domain.skipping.partsOf
import com.simohypers.limusic.domain.skipping.skipsParts
import com.simohypers.limusic.ktorext.getEngine
import com.simohypers.limusic.logger.Logger
import io.ktor.client.HttpClient
import io.ktor.client.plugins.HttpTimeout
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import okio.Path.Companion.toPath

/** Jumps over the parts of a song that aren't music (docs/xrnzic/skipping.md). The player's loop calls [tick]. */
class PartSkipper(
    store: DataStoreManager,
    songs: SongRepository,
    /** Asked for late: a room needs the player first. */
    private val rooms: () -> ListenTogetherRepository,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val on = store.skipsParts().stateIn(scope, SharingStarted.Eagerly, false)
    private val answers =
        PartAnswers(
            file = "${fileDir()}/skipping/answers.json".toPath(),
            http =
                HttpClient(getEngine()) {
                    expectSuccess = false
                    install(HttpTimeout) { requestTimeoutMillis = 5_000 }
                },
            now = System::currentTimeMillis,
            downloaded = { songs.getSongById(it).firstOrNull()?.downloadState == DownloadState.STATE_DOWNLOADED },
        )

    private var play: Listen? = null
    private var jumper = PartJumper()
    private var asking: Job? = null

    @Volatile private var marked: List<Marked>? = null
    private var parts: List<Part> = emptyList()
    private var partsFor: Pair<List<Marked>?, Long>? = null

    init {
        scope.launch {
            // One a second: a whole library can finish downloading at once.
            for (id in downloads) {
                if (!store.skipsParts().first()) continue
                answers.of(id)
                delay(1_000)
            }
        }
    }

    /**
     * [play] is at the player's position, [wallMs] after the last call. While tracks cross, position
     * and length can still be those of the one going out, so nothing jumps.
     */
    fun tick(
        play: Listen?,
        player: MediaPlayerInterface,
        wallMs: Long,
        crossing: Boolean,
    ) {
        play ?: return
        if (play !== this.play) {
            this.play = play
            jumper = PartJumper()
            asking?.cancel()
            asking = null
            marked = null
        }
        val able = on.value && !crossing && !LiveStreamRegistry.isLive(play.videoId)
        if (able && asking == null) asking = scope.launch { answers.of(play.videoId).let { if (this@PartSkipper.play === play) marked = it } }
        val length = if (crossing) 0 else player.duration.coerceAtLeast(0)
        if (partsFor != marked to length) {
            partsFor = marked to length
            parts = partsOf(marked.orEmpty(), length / 1000.0)
        }
        val position = player.currentPosition / 1000.0
        val to = jumper.at(position, wallMs / 1000.0, parts, length / 1000.0, holding = !able || rooms().room.value.inRoom, fadingIn = crossing) ?: return
        Logger.i("Parts", "from $position to $to")
        player.seekTo((to * 1000).toLong())
    }

    /** [play] ran out because of a jump, not because the listener moved on. */
    fun ended(play: Listen): Boolean = play === this.play && jumper.ended

    companion object {
        private val downloads = Channel<String>(Channel.UNLIMITED)

        /** Songs now on the phone: their answers are fetched while there is a network. */
        fun downloaded(ids: List<String>) = ids.forEach { downloads.trySend(it) }
    }
}
