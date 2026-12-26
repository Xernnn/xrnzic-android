package com.simohypers.limusic.ui.screen.recognising

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.simohypers.limusic.domain.data.model.browse.album.Track
import com.simohypers.limusic.domain.utils.toSongEntity
import com.simohypers.limusic.expect.ui.rememberMicrophonePermission
import com.simohypers.limusic.ui.component.EndOfPage
import com.simohypers.limusic.ui.component.NowPlayingBottomSheet
import com.simohypers.limusic.ui.component.SongFullWidthItems
import com.simohypers.limusic.ui.icon.LimusicIcons
import com.simohypers.limusic.ui.icon.Mic
import com.simohypers.limusic.ui.navigation.destination.foryou.RecogniseDestination
import com.simohypers.limusic.ui.screen.home.SettingTopBar
import com.simohypers.limusic.ui.theme.typo
import com.simohypers.limusic.viewModel.RecogniseViewModel
import com.simohypers.limusic.viewModel.Recognising
import com.simohypers.limusic.viewModel.SharedViewModel
import kotlinx.coroutines.flow.map
import limusic.composeapp.generated.resources.Res
import limusic.composeapp.generated.resources.heard_songs
import limusic.composeapp.generated.resources.listen
import limusic.composeapp.generated.resources.listening
import limusic.composeapp.generated.resources.microphone_off
import limusic.composeapp.generated.resources.recognise_failed
import limusic.composeapp.generated.resources.recognise_song
import limusic.composeapp.generated.resources.song_not_found
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinViewModel

/** Beside the search field: opens the page. */
@Composable
fun RecogniseButton(navController: NavController) {
    IconButton(onClick = { navController.navigate(RecogniseDestination) { launchSingleTop = true } }) {
        Icon(LimusicIcons.Mic, contentDescription = stringResource(Res.string.recognise_song))
    }
}

/** What song is this? */
@Composable
fun RecogniseScreen(
    innerPadding: PaddingValues,
    navController: NavController,
    viewModel: RecogniseViewModel = koinViewModel(),
    sharedViewModel: SharedViewModel = koinInject(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val heard by viewModel.heard.collectAsStateWithLifecycle()
    val playingId by viewModel.nowPlayingVideoId.collectAsStateWithLifecycle()
    val isPlaying by remember { sharedViewModel.controllerState.map { it.isPlaying } }.collectAsStateWithLifecycle(false)
    val permission = rememberMicrophonePermission()
    var chosen by remember { mutableStateOf<Track?>(null) }
    LifecycleStartEffect(viewModel) { onStopOrDispose { viewModel.stop() } }

    fun LazyListScope.songs(
        songs: List<Track>,
        group: String,
    ) = items(songs, key = { "$group ${it.videoId}" }) { track ->
        // Wrapped: SongFullWidthItems puts its modifier on two nodes.
        Column {
            SongFullWidthItems(
                track = track,
                isPlaying = isPlaying && track.videoId == playingId,
                onMoreClickListener = { chosen = track },
                onLongClick = { chosen = track },
                onClickListener = { viewModel.play(track) },
                onAddToQueue = { sharedViewModel.addListToQueue(arrayListOf(track)) },
                onPlayNext = { sharedViewModel.playListNext(arrayListOf(track)) },
                modifier = Modifier,
                padding = PaddingValues(start = 16.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
            )
        }
    }
    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).padding(top = innerPadding.calculateTopPadding())) {
        SettingTopBar(title = stringResource(Res.string.recognise_song), onBack = { navController.navigateUp() }, windowInsets = WindowInsets(0))
        LazyColumn(Modifier.fillMaxSize()) {
            item(key = "button") {
                Listener(state) { permission.ask(viewModel::listen, viewModel::denied) }
            }
            val found = (state as? Recognising.Found)?.songs.orEmpty().distinctBy { it.videoId }
            songs(found, "found")
            if (heard.isNotEmpty()) {
                item(key = "heard") {
                    Text(
                        stringResource(Res.string.heard_songs),
                        style = typo().titleMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.padding(start = 16.dp, top = 24.dp, bottom = 6.dp),
                    )
                }
                songs(heard, "heard")
            }
            item(key = "end") { EndOfPage() }
        }
    }
    chosen?.let { NowPlayingBottomSheet(onDismiss = { chosen = null }, navController = navController, song = it.toSongEntity()) }
}

@Composable
private fun Listener(
    state: Recognising,
    onClick: () -> Unit,
) {
    val listening = state == Recognising.Listening
    Column(
        Modifier.fillMaxWidth().padding(vertical = 24.dp, horizontal = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Box(Modifier.size(160.dp), contentAlignment = Alignment.Center) {
            if (listening) Ring()
            FilledIconButton(onClick = onClick, modifier = Modifier.size(104.dp)) {
                Icon(LimusicIcons.Mic, contentDescription = stringResource(Res.string.listen), modifier = Modifier.size(44.dp))
            }
        }
        val words =
            when (state) {
                Recognising.Idle -> ""
                Recognising.Listening -> stringResource(Res.string.listening)
                Recognising.NotFound -> stringResource(Res.string.song_not_found)
                Recognising.NoAnswer -> stringResource(Res.string.recognise_failed)
                Recognising.NoMicrophone -> stringResource(Res.string.microphone_off)
                is Recognising.Found -> state.song.title
            }
        Text(words, style = typo().titleMedium, color = MaterialTheme.colorScheme.onBackground, textAlign = TextAlign.Center)
        Text(
            (state as? Recognising.Found)?.song?.artist.orEmpty(),
            style = typo().bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.height(24.dp),
        )
    }
}

@Composable
private fun Ring() {
    val grow by rememberInfiniteTransition().animateFloat(0f, 1f, infiniteRepeatable(tween(1_400), RepeatMode.Restart))
    Box(
        Modifier
            .size(104.dp)
            .graphicsLayer {
                scaleX = 1f + grow * 0.5f
                scaleY = 1f + grow * 0.5f
                alpha = 0.4f * (1f - grow)
            }.background(MaterialTheme.colorScheme.primary, CircleShape),
    )
}
