package com.simohypers.limusic.ui.screen.player.listening

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Dp
import com.simohypers.limusic.domain.mediaservice.handler.ControlState
import com.simohypers.limusic.ui.icon.LimusicIcons
import com.simohypers.limusic.ui.icon.SkipNext
import com.simohypers.limusic.ui.icon.SkipPrevious
import com.simohypers.limusic.viewModel.UIEvent

/** One button of a player's transport. */
internal class TransportKey(
    val icon: ImageVector,
    val enabled: Boolean,
    val event: UIEvent,
)

/** The previous and next song, with the player style's own [icon]. */
internal fun ControlState.step(
    back: Boolean,
    icon: ImageVector = if (back) LimusicIcons.SkipPrevious else LimusicIcons.SkipNext,
) = if (back) TransportKey(icon, isPreviousAvailable, UIEvent.Previous) else TransportKey(icon, isNextAvailable, UIEvent.Next)

/** What stands right beside play: an episode's seconds, or the previous and next song. */
@Composable
internal fun ControlState.besidePlay(
    back: Boolean,
    icon: ImageVector = if (back) LimusicIcons.SkipPrevious else LimusicIcons.SkipNext,
): TransportKey = if (isEpisode) TransportKey(skipIcon(back), true, if (back) UIEvent.Backward else UIEvent.Forward) else step(back, icon)

/** An episode's previous and next, where shuffle and repeat are for a song. */
@Composable
internal fun EpisodeStep(
    state: ControlState,
    back: Boolean,
    size: Dp,
    iconSize: Dp,
    color: Color,
    onUIEvent: (UIEvent) -> Unit,
) {
    val key = state.step(back)
    Box(Modifier.size(size).clip(CircleShape).clickable(enabled = key.enabled) { onUIEvent(key.event) }, contentAlignment = Alignment.Center) {
        Icon(key.icon, contentDescription = null, tint = color.copy(alpha = if (key.enabled) 1f else 0.4f), modifier = Modifier.size(iconSize))
    }
}
