package com.simohypers.limusic.ui.screen.foryou

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.simohypers.limusic.domain.data.model.browse.album.Track
import com.simohypers.limusic.domain.foryou.SavedPlaylist
import com.simohypers.limusic.domain.foryou.playlistKey
import com.simohypers.limusic.domain.utils.toSongEntity
import com.simohypers.limusic.ui.component.CollectionHero
import com.simohypers.limusic.ui.component.CollectionTitle
import com.simohypers.limusic.ui.component.EndOfPage
import com.simohypers.limusic.ui.component.NowPlayingBottomSheet
import com.simohypers.limusic.ui.component.SongFullWidthItems
import com.simohypers.limusic.ui.component.pillSurface
import com.simohypers.limusic.ui.icon.LimusicIcons
import com.simohypers.limusic.ui.icon.PlaylistAdd
import com.simohypers.limusic.ui.navigation.destination.list.LocalPlaylistDestination
import com.simohypers.limusic.ui.navigation.destination.list.PlaylistDestination
import com.simohypers.limusic.ui.theme.rounded
import com.simohypers.limusic.ui.theme.typo
import com.simohypers.limusic.viewModel.ForYouViewModel
import com.simohypers.limusic.viewModel.SharedViewModel
import com.simohypers.limusic.viewModel.UIEvent
import kotlinx.coroutines.flow.map
import limusic.composeapp.generated.resources.Res
import limusic.composeapp.generated.resources.keep_playlist
import limusic.composeapp.generated.resources.liked_songs_count
import limusic.composeapp.generated.resources.mix_kicker
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinViewModel

/** Discover or a mix, as a playlist that can be played and saved. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MixScreen(
    id: String,
    innerPadding: PaddingValues,
    navController: NavController,
    viewModel: ForYouViewModel = koinViewModel(),
    sharedViewModel: SharedViewModel = koinInject(),
) {
    LaunchedEffect(id) { viewModel.open(id) }
    val open by viewModel.open.collectAsStateWithLifecycle()
    val playingId by viewModel.nowPlayingVideoId.collectAsStateWithLifecycle()
    val isPlaying by remember { sharedViewModel.controllerState.map { it.isPlaying } }.collectAsStateWithLifecycle(false)
    val queue by sharedViewModel.getQueueDataState().collectAsStateWithLifecycle()
    var chosen by remember { mutableStateOf<Track?>(null) }
    val mix = open ?: return
    val title = mix.title()
    val thisPlaying = isPlaying && queue?.data?.playlistId == null && queue?.data?.playlistName == title

    LazyColumn(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        item(key = "hero", contentType = "hero") {
            CollectionHero(
                thumbnail = null,
                onBack = { navController.navigateUp() },
                art = { MixCovers(mix, Modifier.fillMaxSize()) },
                actions = {
                    Row(
                        Modifier.height(48.dp).pillSurface(rounded(24.dp)).padding(horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        IconButton(
                            onClick = {
                                viewModel.keep(mix, title) { saved ->
                                    when (saved) {
                                        is SavedPlaylist.OnPhone -> navController.navigate(LocalPlaylistDestination(saved.id))
                                        is SavedPlaylist.InAccount -> {
                                            sharedViewModel.playlistCreatedOnYouTube(title, saved.id)
                                            navController.navigate(PlaylistDestination("VL" + playlistKey(saved.id), isYourYouTubePlaylist = true))
                                        }
                                    }
                                }
                            },
                            modifier = Modifier.size(40.dp),
                        ) {
                            Icon(LimusicIcons.PlaylistAdd, stringResource(Res.string.keep_playlist), tint = MaterialTheme.colorScheme.onSurface)
                        }
                    }
                },
            ) {
                CollectionTitle(
                    kicker = stringResource(Res.string.mix_kicker),
                    title = title,
                    playing = thisPlaying,
                    onPlay = { if (thisPlaying) sharedViewModel.onUIEvent(UIEvent.PlayPause) else viewModel.play(mix, title) },
                    onShuffle = { viewModel.play(mix, title, shuffle = true) },
                )
                Text(
                    pluralStringResource(Res.plurals.liked_songs_count, mix.songs.size, mix.songs.size),
                    style = typo().bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 8.dp),
                )
            }
        }
        itemsIndexed(mix.songs, key = { _, track -> track.videoId }) { index, track ->
            // Wrapped: SongFullWidthItems puts its modifier on two nodes.
            Column {
                SongFullWidthItems(
                    track = track,
                    isPlaying = isPlaying && track.videoId == playingId,
                    onMoreClickListener = { chosen = track },
                    onLongClick = { chosen = track },
                    onClickListener = { viewModel.play(mix, title, index) },
                    onAddToQueue = { sharedViewModel.addListToQueue(arrayListOf(track)) },
                    onPlayNext = { sharedViewModel.playListNext(arrayListOf(track)) },
                    modifier = Modifier,
                    padding = PaddingValues(start = 16.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                )
            }
        }
        item(key = "end") { EndOfPage() }
    }
    chosen?.let { NowPlayingBottomSheet(onDismiss = { chosen = null }, navController = navController, song = it.toSongEntity()) }
}
