package com.simohypers.limusic.ui.screen.foryou

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.simohypers.limusic.domain.data.entities.LocalPlaylistEntity
import com.simohypers.limusic.domain.data.entities.PlaylistEntity
import com.simohypers.limusic.domain.data.model.searchResult.playlists.PlaylistsResult
import com.simohypers.limusic.domain.foryou.ForYouRepository
import com.simohypers.limusic.domain.foryou.HiddenPlaylist
import com.simohypers.limusic.domain.foryou.Hiding
import com.simohypers.limusic.domain.foryou.LIKED_MUSIC
import com.simohypers.limusic.domain.foryou.MOST_PLAYED
import com.simohypers.limusic.domain.foryou.editHiding
import com.simohypers.limusic.domain.foryou.localPlaylistKey
import com.simohypers.limusic.domain.foryou.playlistKey
import com.simohypers.limusic.domain.manager.DataStoreManager
import com.simohypers.limusic.domain.data.type.PlaylistType
import com.simohypers.limusic.domain.utils.LocalResource
import com.simohypers.limusic.ui.component.ActionButton
import com.simohypers.limusic.ui.icon.Add
import com.simohypers.limusic.ui.icon.Close
import com.simohypers.limusic.ui.icon.LimusicIcons
import com.simohypers.limusic.ui.screen.library.LibraryDynamicPlaylistType
import com.simohypers.limusic.viewModel.Shortcut
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import limusic.composeapp.generated.resources.Res
import limusic.composeapp.generated.resources.hide
import limusic.composeapp.generated.resources.show
import org.koin.compose.koinInject

@Composable
fun hiding(): Hiding {
    val hiding by koinInject<ForYouRepository>().hiding.collectAsStateWithLifecycle()
    return hiding
}

/** What a card in Library stands for, as [Hiding] spells it; null for an album or a podcast. */
fun Any.hidingId(): String? =
    when (this) {
        is LocalPlaylistEntity -> localPlaylistKey(id)
        is PlaylistsResult -> browseId
        is PlaylistEntity -> id
        is Shortcut ->
            when (kind) {
                Shortcut.Kind.LOCAL_PLAYLIST -> id.toLongOrNull()?.let(::localPlaylistKey)
                Shortcut.Kind.PLAYLIST, Shortcut.Kind.OWN_PLAYLIST -> id
                Shortcut.Kind.COLLECTION ->
                    when (id) {
                        LibraryDynamicPlaylistType.Favorite.toStringParams() -> LIKED_MUSIC
                        LibraryDynamicPlaylistType.MostPlayed.toStringParams() -> MOST_PLAYED
                        else -> null
                    }
                else -> null
            }
        else -> null
    }

/** Library's downloaded playlists without the ones out of sight. */
fun LocalResource<List<PlaylistType>>.without(hiding: Hiding): LocalResource<List<PlaylistType>> =
    if (this is LocalResource.Success) LocalResource.Success(data.orEmpty().filterNot { hiding.hidesEverywhere(it.hidingId()) }) else this

// Its own scope: the menu closes, and is gone, before the write is done.
private val writes = CoroutineScope(SupervisorJob() + Dispatchers.Default)

/** A playlist menu's Hide, or Show for one that is hidden. */
@Composable
fun HideRow(
    playlist: HiddenPlaylist?,
    run: (() -> Unit) -> Unit,
) {
    playlist ?: return
    val store: DataStoreManager = koinInject()
    val hidden = hiding().playlists.any { it.id == playlistKey(playlist.id) }
    ActionButton(icon = if (hidden) LimusicIcons.Add else LimusicIcons.Close, text = if (hidden) Res.string.show else Res.string.hide) {
        run { writes.launch { store.editHiding { it.with(playlist, !hidden) } } }
    }
}
