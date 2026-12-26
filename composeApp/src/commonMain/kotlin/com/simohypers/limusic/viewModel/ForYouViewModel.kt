package com.simohypers.limusic.viewModel

import androidx.lifecycle.viewModelScope
import com.simohypers.limusic.common.Config
import com.simohypers.limusic.domain.foryou.ForYouRepository
import com.simohypers.limusic.domain.foryou.Mix
import com.simohypers.limusic.domain.foryou.SavedPlaylist
import com.simohypers.limusic.domain.foryou.TasteList
import com.simohypers.limusic.domain.foryou.setTastePick
import com.simohypers.limusic.domain.foryou.tastePicks
import com.simohypers.limusic.domain.manager.DataStoreManager
import com.simohypers.limusic.domain.mediaservice.handler.PlaylistType
import com.simohypers.limusic.domain.mediaservice.handler.QueueData
import com.simohypers.limusic.domain.utils.BlockList
import com.simohypers.limusic.domain.utils.blockedArtists
import com.simohypers.limusic.viewModel.base.BaseViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import limusic.composeapp.generated.resources.Res
import limusic.composeapp.generated.resources.youtube_write_failed
import org.jetbrains.compose.resources.getString

class ForYouViewModel(
    private val forYou: ForYouRepository,
    private val store: DataStoreManager,
) : BaseViewModel() {
    val making = forYou.making

    /** An artist blocked since the mixes were made is gone from them at once. */
    val mixes: StateFlow<List<Mix>> =
        combine(forYou.mixes, store.blockedArtists()) { mixes, blocked ->
            val blocks = BlockList(blocked)
            mixes.map { mix -> mix.copy(songs = mix.songs.filterNot(blocks::blocks)) }.filter { it.songs.isNotEmpty() }
        }.stateIn(viewModelScope, SharingStarted.Eagerly, forYou.mixes.value)

    /** The mix a page shows. It stays the one that was opened when new ones are made behind it. */
    val open = MutableStateFlow<Mix?>(null)

    fun open(id: String) {
        if (open.value == null) viewModelScope.launch { open.value = mixes.first { all -> all.any { it.id == id } }.first { it.id == id } }
    }

    fun update() = forYou.update()

    fun redraw() = forYou.redraw()

    /** Plays [mix] from the song at [index]; null starts at the top. */
    fun play(
        mix: Mix,
        title: String,
        index: Int? = null,
        shuffle: Boolean = false,
    ) {
        val first = mix.songs.getOrNull(index ?: 0) ?: return
        setQueueData(
            QueueData.Data(
                listTracks = ArrayList(mix.songs),
                firstPlayedTrack = first,
                playlistId = null,
                playlistName = title,
                playlistType = PlaylistType.RADIO,
                continuation = null,
                shuffle = shuffle,
            ),
        )
        loadMediaItem(first, Config.PLAYLIST_CLICK, index)
    }

    fun keep(
        mix: Mix,
        title: String,
        onKept: (SavedPlaylist) -> Unit,
    ) {
        if (keeping) return
        keeping = true
        viewModelScope.launch {
            val saved = forYou.savePlaylist(title, mix.songs)
            keeping = false
            if (saved == null) makeToast(getString(Res.string.youtube_write_failed)) else onKept(saved)
        }
    }

    /** A second tap while the account answers would make a second playlist. */
    private var keeping = false

    fun copyPlaylist(
        id: String,
        onDone: (Long?) -> Unit,
    ) {
        viewModelScope.launch { onDone(forYou.copyPlaylist(id)) }
    }

    val picked: StateFlow<Set<String>> = store.tastePicks().stateIn(viewModelScope, SharingStarted.Eagerly, emptySet())
    val library = MutableStateFlow<List<TasteList>?>(null)

    fun loadLibrary() {
        viewModelScope.launch { library.value = forYou.library() }
    }

    fun pick(
        id: String,
        on: Boolean,
    ) {
        viewModelScope.launch { store.setTastePick(id, on) }
    }

    fun pickAll() {
        viewModelScope.launch { picked.value.forEach { store.setTastePick(it, false) } }
    }
}
