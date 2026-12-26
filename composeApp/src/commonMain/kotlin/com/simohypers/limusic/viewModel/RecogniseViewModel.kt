package com.simohypers.limusic.viewModel

import androidx.lifecycle.viewModelScope
import com.simohypers.limusic.common.Config
import com.simohypers.limusic.domain.data.model.browse.album.Track
import com.simohypers.limusic.domain.manager.DataStoreManager
import com.simohypers.limusic.domain.mediaservice.handler.PlayerEvent
import com.simohypers.limusic.domain.mediaservice.handler.PlaylistType
import com.simohypers.limusic.domain.mediaservice.handler.QueueData
import com.simohypers.limusic.domain.recognising.Answer
import com.simohypers.limusic.domain.recognising.NamedSong
import com.simohypers.limusic.domain.recognising.SongRecogniser
import com.simohypers.limusic.domain.recognising.heardSongs
import com.simohypers.limusic.domain.recognising.keepHeard
import com.simohypers.limusic.expect.ui.microphone
import com.simohypers.limusic.viewModel.base.BaseViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface Recognising {
    data object Idle : Recognising

    data object Listening : Recognising

    data object NotFound : Recognising

    data object NoAnswer : Recognising

    data object NoMicrophone : Recognising

    /** [songs] is null until YouTube Music has answered. */
    data class Found(
        val song: NamedSong,
        val songs: List<Track>?,
    ) : Recognising
}

/** "What song is this?" (docs/xrnzic/recognising.md). */
class RecogniseViewModel(
    private val recogniser: SongRecogniser,
    private val store: DataStoreManager,
) : BaseViewModel() {
    val state = MutableStateFlow<Recognising>(Recognising.Idle)
    val heard = store.heardSongs().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    private var job: Job? = null

    fun listen() {
        if (state.value == Recognising.Listening) return stop()
        job?.cancel()
        state.value = Recognising.Listening
        job =
            viewModelScope.launch {
                if (mediaPlayerHandler.controlState.value.isPlaying) mediaPlayerHandler.onPlayerEvent(PlayerEvent.PlayPause)
                val answer =
                    try {
                        recognise(microphone(), recogniser::ask)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        log("not heard: ${e.message}")
                        state.value = Recognising.NoMicrophone
                        return@launch
                    }
                when (answer) {
                    is Answer.Known -> {
                        state.value = Recognising.Found(answer.song, null)
                        val songs = recogniser.find(answer.song)
                        songs.firstOrNull()?.let { store.keepHeard(it) }
                        state.value = Recognising.Found(answer.song, songs)
                    }
                    Answer.NotKnown -> state.value = Recognising.NotFound
                    Answer.NoAnswer -> state.value = Recognising.NoAnswer
                }
            }
    }

    /** The page is out of sight or the button was tapped again: the microphone goes off. */
    fun stop() {
        if (state.value != Recognising.Listening) return
        job?.cancel()
        state.value = Recognising.Idle
    }

    fun denied() {
        state.value = Recognising.NoMicrophone
    }

    fun play(song: Track) {
        setQueueData(
            QueueData.Data(
                listTracks = arrayListOf(song),
                firstPlayedTrack = song,
                playlistId = "RDAMVM${song.videoId}",
                playlistName = song.title,
                playlistType = PlaylistType.RADIO,
                continuation = null,
            ),
        )
        loadMediaItem(song, Config.SONG_CLICK)
    }
}
