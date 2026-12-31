package com.simohypers.limusic.ui.component.views

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.simohypers.limusic.domain.data.entities.SongEntity
import com.simohypers.limusic.domain.data.model.browse.album.Track
import com.simohypers.limusic.domain.data.model.home.Content
import com.simohypers.limusic.domain.utils.MusicVideoType
import com.simohypers.limusic.domain.views.Counted
import com.simohypers.limusic.domain.views.Views
import com.simohypers.limusic.viewModel.SharedViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.map
import limusic.composeapp.generated.resources.Res
import limusic.composeapp.generated.resources.plays
import limusic.composeapp.generated.resources.view_count
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject

/** A row scrolled past in less than this is not asked about. */
private const val SETTLED_MS = 150L

/** [line], a song's artists, with how often it was played once that is known: "Artist • 42M plays". */
@Composable
fun withViews(
    line: String,
    track: Track?,
    song: SongEntity?,
): String =
    when {
        track != null -> withViews(line, track.videoId, track.title, track.album?.id, track.videoType)
        song != null -> withViews(line, song.videoId, song.title, song.albumId, song.videoType)
        else -> line
    }

/** The same on a card, unless YouTube sent it with a figure. */
@Composable
fun withViews(
    line: String,
    card: Content,
): String {
    val id = card.videoId
    return if (id.isNullOrBlank() || card.isLive || !card.views.isNullOrBlank()) {
        line
    } else {
        withViews(line, id, card.title, card.album?.id, card.videoType)
    }
}

/** The same for what is playing. */
@Composable
fun withViews(line: String): String {
    val player: SharedViewModel = koinInject()
    val state by player.nowPlayingState.collectAsStateWithLifecycle()
    return withViews(line, null, state?.songEntity)
}

@Composable
fun withViews(
    line: String,
    id: String,
    title: String,
    album: String?,
    type: String?,
): String {
    val views: Views = koinInject()
    val count by remember(id) { views.counts.map { it[id] } }.collectAsStateWithLifecycle(views.counts.value[id])
    val video = if (MusicVideoType.isKnown(type)) MusicVideoType.isVideoSong(type) else album.isNullOrBlank()
    LaunchedEffect(id, album) {
        delay(SETTLED_MS)
        views.want(Counted(id, title, album.takeUnless { video || it.isNullOrBlank() }))
    }
    val said = count?.let { stringResource(if (it.plays) Res.string.plays else Res.string.view_count, it.figure) }
    return listOfNotNull(line.ifBlank { null }, said).joinToString(" • ")
}
