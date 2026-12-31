package com.simohypers.limusic.ui.screen.player.listening

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.simohypers.limusic.domain.listening.EPISODE_SPEEDS
import com.simohypers.limusic.domain.listening.EpisodeSound
import com.simohypers.limusic.domain.listening.Listening
import com.simohypers.limusic.domain.listening.SKIP_LENGTHS
import com.simohypers.limusic.domain.listening.Skips
import com.simohypers.limusic.domain.listening.episodeSpeed
import com.simohypers.limusic.domain.listening.evenVoices
import com.simohypers.limusic.domain.listening.setEpisodeSpeed
import com.simohypers.limusic.domain.listening.setEvenVoices
import com.simohypers.limusic.domain.listening.setShorterPauses
import com.simohypers.limusic.domain.listening.setSkip
import com.simohypers.limusic.domain.listening.setSongSkips
import com.simohypers.limusic.domain.listening.shorterPauses
import com.simohypers.limusic.domain.listening.songSkips
import com.simohypers.limusic.domain.manager.DataStoreManager
import com.simohypers.limusic.ui.component.SettingItem
import com.simohypers.limusic.ui.component.SettingSheet
import com.simohypers.limusic.ui.component.SurfaceDarkColors
import com.simohypers.limusic.ui.theme.rounded
import com.simohypers.limusic.ui.theme.typo
import com.simohypers.limusic.viewModel.SharedViewModel
import kotlinx.coroutines.launch
import limusic.composeapp.generated.resources.Res
import limusic.composeapp.generated.resources.even_voices
import limusic.composeapp.generated.resources.hours_minutes_left
import limusic.composeapp.generated.resources.minutes_left
import limusic.composeapp.generated.resources.playback_speed
import limusic.composeapp.generated.resources.shorter_pauses
import limusic.composeapp.generated.resources.skip_back
import limusic.composeapp.generated.resources.skip_buttons_in_songs
import limusic.composeapp.generated.resources.skip_forward
import limusic.composeapp.generated.resources.skip_lengths
import limusic.composeapp.generated.resources.skip_seconds
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject

/** 1x, 1.25x. */
internal fun speedText(speed: Float): String = speed.toString().removeSuffix(".0") + "x"

/** How an episode plays, and how far the skips go. */
@Composable
internal fun ListeningSheet(onDismiss: () -> Unit) {
    val listening: Listening = koinInject()
    val store: DataStoreManager = koinInject()
    val player: SharedViewModel = koinInject()
    val scope = rememberCoroutineScope()
    val episode by listening.episode.collectAsStateWithLifecycle()
    val skips by listening.skips.collectAsStateWithLifecycle()
    val speed by remember { store.episodeSpeed() }.collectAsStateWithLifecycle(1f)
    val voices by remember { store.evenVoices() }.collectAsStateWithLifecycle(false)
    val pauses by remember { store.shorterPauses() }.collectAsStateWithLifecycle(false)
    val time by player.timeline.collectAsStateWithLifecycle()
    SettingSheet(stringResource(if (episode) Res.string.playback_speed else Res.string.skip_lengths), onDismiss) { colors ->
        if (episode) {
            EpisodeChoices(colors, speed, time.total - time.current, EpisodeSound(voices, pauses), onSpeed = { scope.launch { store.setEpisodeSpeed(it) } }) {
                scope.launch {
                    if (it.evenVoices != voices) store.setEvenVoices(it.evenVoices)
                    if (it.shorterPauses != pauses) store.setShorterPauses(it.shorterPauses)
                }
            }
        }
        SkipChoices(colors, skips) { back, secs -> scope.launch { store.setSkip(back, secs) } }
    }
}

/** The speeds, with what is [left] of the episode at each, and its sound. */
@Composable
internal fun EpisodeChoices(
    colors: SurfaceDarkColors,
    speed: Float,
    left: Long,
    sound: EpisodeSound,
    onSpeed: (Float) -> Unit,
    onSound: (EpisodeSound) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        EPISODE_SPEEDS.chunked(4).forEach { some ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                some.forEach { Choice(speedText(it), colors, Modifier.weight(1f), it == speed, leftAt(it, left)) { onSpeed(it) } }
                repeat(4 - some.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
    Column {
        SwitchRow(stringResource(Res.string.even_voices), colors, sound.evenVoices) { onSound(sound.copy(evenVoices = it)) }
        SwitchRow(stringResource(Res.string.shorter_pauses), colors, sound.shorterPauses) { onSound(sound.copy(shorterPauses = it)) }
    }
}

@Composable
private fun leftAt(
    speed: Float,
    left: Long,
): String? {
    val minutes = (left / speed / 60_000).toInt()
    return when {
        minutes < 1 -> null
        minutes < 60 -> stringResource(Res.string.minutes_left, minutes)
        else -> stringResource(Res.string.hours_minutes_left, minutes / 60, minutes % 60)
    }
}

@Composable
internal fun SkipChoices(
    colors: SurfaceDarkColors,
    skips: Skips,
    onChoose: (back: Boolean, secs: Int) -> Unit,
) {
    listOf(true, false).forEach { back ->
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(if (back) Res.string.skip_back else Res.string.skip_forward), style = typo().bodyMedium, color = colors.subtitle)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SKIP_LENGTHS.forEach {
                    Choice(stringResource(Res.string.skip_seconds, it), colors, Modifier.weight(1f), it == skips.of(back)) { onChoose(back, it) }
                }
            }
        }
    }
}

/** The sleep timer's chip, with a second line. */
@Composable
private fun Choice(
    label: String,
    colors: SurfaceDarkColors,
    modifier: Modifier,
    chosen: Boolean,
    under: String? = null,
    onClick: () -> Unit,
) {
    val accent = MaterialTheme.colorScheme.primary
    Column(
        modifier
            .height(if (under == null) 48.dp else 56.dp)
            .clip(rounded(14.dp))
            .background(if (chosen) accent.copy(alpha = 0.16f) else colors.content.copy(alpha = 0.06f))
            .clickable(onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(label, style = typo().labelSmall, color = if (chosen) accent else colors.content, maxLines = 1)
        if (under != null) Text(under, style = typo().bodySmall, color = colors.subtitle, maxLines = 1)
    }
}

@Composable
private fun SwitchRow(
    title: String,
    colors: SurfaceDarkColors,
    on: Boolean,
    onChange: (Boolean) -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 52.dp).toggleable(on, role = Role.Switch, onValueChange = onChange),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, style = typo().bodyLarge, color = colors.content, modifier = Modifier.weight(1f))
        Switch(on, onCheckedChange = null)
    }
}

/** Settings: the skips in songs, and how far they go everywhere. */
@Composable
fun SkipButtonsRows() {
    val listening: Listening = koinInject()
    val store: DataStoreManager = koinInject()
    val scope = rememberCoroutineScope()
    val on by remember { store.songSkips() }.collectAsStateWithLifecycle(true)
    val skips by listening.skips.collectAsStateWithLifecycle()
    var choosing by remember { mutableStateOf(false) }

    fun set(now: Boolean) {
        scope.launch { store.setSongSkips(now) }
    }
    SettingItem(
        title = stringResource(Res.string.skip_buttons_in_songs),
        switch = on to ::set,
        onClick = { set(!on) },
    )
    SettingItem(
        title = stringResource(Res.string.skip_lengths),
        value = stringResource(Res.string.skip_seconds, skips.back) + " · " + stringResource(Res.string.skip_seconds, skips.forward),
        navigates = true,
        onClick = { choosing = true },
    )
    if (choosing) ListeningSheet { choosing = false }
}
