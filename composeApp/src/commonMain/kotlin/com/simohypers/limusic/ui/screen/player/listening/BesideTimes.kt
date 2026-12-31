package com.simohypers.limusic.ui.screen.player.listening

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.takeOrElse
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.simohypers.limusic.domain.listening.Listening
import com.simohypers.limusic.domain.listening.episodeSpeed
import com.simohypers.limusic.domain.listening.songSkips
import com.simohypers.limusic.domain.manager.DataStoreManager
import com.simohypers.limusic.extension.formatDuration
import com.simohypers.limusic.ui.screen.player.content.NowPlayingContentActions
import com.simohypers.limusic.ui.screen.player.content.NowPlayingContentState
import com.simohypers.limusic.ui.theme.typo
import com.simohypers.limusic.viewModel.UIEvent
import kotlinx.coroutines.delay
import limusic.composeapp.generated.resources.Res
import limusic.composeapp.generated.resources.way_back
import limusic.composeapp.generated.resources.skip_back_seconds
import limusic.composeapp.generated.resources.skip_forward_seconds
import limusic.composeapp.generated.resources.start_over
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject

/** How long the way back is offered once it is on screen. */
private const val STANDS_MS = 8_000L

/** Whether the player has the seconds: always in an episode, in a song unless switched off. */
@Composable
internal fun skipsShown(state: NowPlayingContentState): Boolean {
    val store: DataStoreManager = koinInject()
    val inSongs by remember { store.songSkips() }.collectAsStateWithLifecycle(true)
    return !state.timelineState.isLive && (state.controllerState.isEpisode || inSongs)
}

/** The colour of a style's times. It may leave it to its text style, which an icon has none of. */
@Composable
internal fun Color.orTimes(): Color = takeOrElse { typo().bodySmall.color }.takeOrElse { MaterialTheme.colorScheme.onSurface }

/** The way back is offered: it needs the room in the middle of the row. */
@Composable
internal fun wayBackStands(): Boolean =
    koinInject<Listening>()
        .offer
        .collectAsStateWithLifecycle()
        .value != null

/** The [time] played, and beside it a song's seconds back or, for a while, the way back from a jump. */
@Composable
internal fun ElapsedAndBack(
    state: NowPlayingContentState,
    actions: NowPlayingContentActions,
    color: Color,
    modifier: Modifier,
    time: @Composable () -> Unit,
) {
    val listening: Listening = koinInject()
    val offer by listening.offer.collectAsStateWithLifecycle()
    LaunchedEffect(offer) {
        offer?.let {
            delay(STANDS_MS)
            listening.drop(it)
        }
    }
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
        time()
        val way = offer
        when {
            way != null ->
                SmallPill(
                    if (way.startOver) stringResource(Res.string.start_over) else stringResource(Res.string.way_back, formatDuration((way.to * 1000).toLong())),
                    color.orTimes(),
                ) { listening.accept(way) }
            !state.controllerState.isEpisode && skipsShown(state) -> SmallSkip(back = true, color.orTimes(), actions)
        }
    }
}

/** The [time] there is, and beside it a song's seconds forward, or an episode's speed. */
@Composable
internal fun ForwardAndLength(
    state: NowPlayingContentState,
    actions: NowPlayingContentActions,
    color: Color,
    modifier: Modifier,
    time: @Composable () -> Unit,
) {
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End), verticalAlignment = Alignment.CenterVertically) {
        when {
            state.controllerState.isEpisode -> SpeedPill(color.orTimes())
            skipsShown(state) -> SmallSkip(back = false, color.orTimes(), actions)
        }
        time()
    }
}

@Composable
private fun SpeedPill(color: Color) {
    val store: DataStoreManager = koinInject()
    val speed by remember { store.episodeSpeed() }.collectAsStateWithLifecycle(1f)
    var choosing by remember { mutableStateOf(false) }
    SmallPill(speedText(speed), color) { choosing = true }
    if (choosing) ListeningSheet { choosing = false }
}

/** As high in the row as its text, and a finger's width to the touch. */
@Composable
internal fun SmallPill(
    text: String,
    color: Color,
    onClick: () -> Unit,
) {
    Box(Modifier.height(16.dp).wrapContentHeight(unbounded = true), contentAlignment = Alignment.Center) {
        Box(Modifier.height(40.dp).clip(CircleShape).clickable(onClick = onClick), contentAlignment = Alignment.Center) {
            Text(
                text,
                style = typo().bodySmall.copy(fontWeight = FontWeight.SemiBold),
                color = color,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier.clip(CircleShape).background(color.copy(alpha = 0.16f)).padding(horizontal = 10.dp, vertical = 4.dp),
            )
        }
    }
}

@Composable
private fun SmallSkip(
    back: Boolean,
    color: Color,
    actions: NowPlayingContentActions,
) {
    val listening: Listening = koinInject()
    val skips by listening.skips.collectAsStateWithLifecycle()
    var choosing by remember { mutableStateOf(false) }
    SmallSkip(back, skips.of(back), color, onLongClick = { choosing = true }) {
        actions.onUIEvent(if (back) UIEvent.Backward else UIEvent.Forward)
    }
    if (choosing) ListeningSheet { choosing = false }
}

@Composable
internal fun SmallSkip(
    back: Boolean,
    secs: Int,
    color: Color,
    onLongClick: () -> Unit,
    onClick: () -> Unit,
) {
    Box(Modifier.size(24.dp, 16.dp), contentAlignment = Alignment.Center) {
        Box(
            Modifier.requiredSize(44.dp, 40.dp).clip(CircleShape).combinedClickable(onLongClick = onLongClick, onClick = onClick),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                skipIcon(back, secs),
                contentDescription = stringResource(if (back) Res.string.skip_back_seconds else Res.string.skip_forward_seconds, secs),
                tint = color,
                modifier = Modifier.size(24.dp),
            )
        }
    }
}
