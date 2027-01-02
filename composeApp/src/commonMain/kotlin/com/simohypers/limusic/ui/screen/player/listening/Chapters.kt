package com.simohypers.limusic.ui.screen.player.listening

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.simohypers.limusic.domain.listening.Chapter
import com.simohypers.limusic.domain.listening.at
import com.simohypers.limusic.domain.listening.chaptersIn
import com.simohypers.limusic.domain.listening.end
import com.simohypers.limusic.domain.listening.heard
import com.simohypers.limusic.extension.formatDuration
import com.simohypers.limusic.ui.component.SettingSheet
import com.simohypers.limusic.ui.component.SurfaceDarkColors
import com.simohypers.limusic.ui.icon.KeyboardArrowDown
import com.simohypers.limusic.ui.icon.LimusicIcons
import com.simohypers.limusic.ui.screen.player.content.NowPlayingContentActions
import com.simohypers.limusic.ui.screen.player.content.NowPlayingContentState
import com.simohypers.limusic.ui.theme.rounded
import com.simohypers.limusic.ui.theme.typo
import com.simohypers.limusic.viewModel.UIEvent
import limusic.composeapp.generated.resources.Res
import limusic.composeapp.generated.resources.chapters
import org.jetbrains.compose.resources.stringResource
import kotlin.math.abs

/** What the uploader wrote under the playing song or episode says its chapters. */
@Composable
private fun rememberChapters(state: NowPlayingContentState): List<Chapter> {
    val about = state.screenData.songInfoData?.description.takeUnless { state.timelineState.isLive }
    val length = (state.timelineState.total / 1000).toInt()
    return remember(about, length) { if (about == null || length <= 0) emptyList() else chaptersIn(about, length) }
}

/** The chapter being played, or under the finger on the seek bar. A tap lists them all. */
@Composable
internal fun ChapterLine(
    state: NowPlayingContentState,
    actions: NowPlayingContentActions,
    color: Color,
    modifier: Modifier = Modifier,
) {
    val chapters = rememberChapters(state)
    var choosing by remember { mutableStateOf(false) }
    // The description comes a moment after the song: the room for the line opens, not jumps.
    Box(modifier.fillMaxWidth().animateContentSize()) {
        if (chapters.isNotEmpty()) {
            val length = state.timelineState.total / 1000.0
            val place = length * state.sliderValue / 100
            val now = chapters.at(place).coerceAtLeast(0)
            val tint = color.orTimes()
            val style = typo().bodySmall
            Row(
                Modifier.clip(rounded(8.dp)).clickable { choosing = true }.padding(vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("${now + 1}/${chapters.size}", style = style, color = tint.copy(alpha = tint.alpha * .7f), maxLines = 1)
                Text(
                    chapters[now].title,
                    style = style.copy(fontWeight = FontWeight.SemiBold),
                    color = tint,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                Icon(LimusicIcons.KeyboardArrowDown, contentDescription = null, tint = tint.copy(alpha = tint.alpha * .7f), modifier = Modifier.size(16.dp))
            }
            if (choosing) {
                SettingSheet(stringResource(Res.string.chapters), { choosing = false }) { colors ->
                    ChapterList(chapters, place, length, colors) {
                        choosing = false
                        actions.onUIEvent(UIEvent.UpdateProgress(it.at * 100_000f / state.timelineState.total))
                    }
                }
            }
        }
    }
}

/** When each chapter starts, its name and how long it is: those heard dimmed, and how far the one at [place] is. */
@Composable
internal fun ChapterList(
    chapters: List<Chapter>,
    place: Double,
    length: Double,
    colors: SurfaceDarkColors,
    onPick: (Chapter) -> Unit,
) {
    val now = chapters.at(place).coerceAtLeast(0)
    // As wide as any start can be: the handwritten 1 is narrow.
    val widest = time(chapters.last().at.toDouble()).replace(Regex("\\d"), "0")
    // One of those heard stays in sight above it.
    LazyColumn(Modifier.fillMaxWidth().heightIn(max = 480.dp), rememberLazyListState((now - 1).coerceAtLeast(0))) {
        itemsIndexed(chapters) { i, chapter ->
            val lit = i == now
            val primary = MaterialTheme.colorScheme.primary
            val heard = if (lit) chapters.heard(i, place, length) else 0f
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(rounded(12.dp))
                    .background(if (lit) colors.content.copy(alpha = .08f) else Color.Transparent)
                    .drawBehind {
                        if (!lit) return@drawBehind
                        val (edge, thick) = 12.dp.toPx() to 2.dp.toPx()
                        val (wide, y) = size.width - 2 * edge to size.height - thick / 2
                        val (from, to) = if (layoutDirection == LayoutDirection.Rtl) size.width - edge to -1f else edge to 1f
                        drawLine(primary.copy(alpha = .2f), Offset(from, y), Offset(from + to * wide, y), thick)
                        drawLine(primary, Offset(from, y), Offset(from + to * wide * heard, y), thick)
                    }.clickable { onPick(chapter) }
                    .heightIn(min = 48.dp)
                    .padding(horizontal = 12.dp, vertical = 8.dp)
                    .alpha(if (i < now) .5f else 1f),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(contentAlignment = Alignment.CenterEnd) {
                    Text(widest, style = typo().bodySmall, maxLines = 1, modifier = Modifier.alpha(0f).clearAndSetSemantics { })
                    Text(time(chapter.at.toDouble()), style = typo().bodySmall, color = colors.subtitle, maxLines = 1)
                }
                Text(
                    chapter.title,
                    style = typo().bodyMedium.copy(fontWeight = if (lit) FontWeight.SemiBold else FontWeight.Normal),
                    color = colors.content,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Text(time(chapters.end(i, length) - chapter.at), style = typo().bodySmall, color = colors.subtitle, maxLines = 1)
            }
        }
    }
}

@Composable
private fun time(secs: Double) = formatDuration((secs * 1000).toLong())

/**
 * A gap in the seek bar where each chapter starts. The bar's ends are [inset] inside its box, and
 * nothing is cut within [thumb] of the place, where the bar has its handle.
 */
@Composable
internal fun chapterCuts(
    state: NowPlayingContentState,
    inset: Dp = 0.dp,
    thumb: Dp = 0.dp,
): Modifier {
    val chapters = rememberChapters(state)
    if (chapters.isEmpty()) return Modifier
    val length = state.timelineState.total / 1000f
    val played = state.sliderValue / 100f
    return Modifier.graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }.drawWithContent {
        drawContent()
        val width = size.width - 2 * inset.toPx()
        // Thirty on a narrow bar would leave a row of dots.
        if (width / chapters.size < 12.dp.toPx()) return@drawWithContent
        val gap = Size(2.dp.toPx(), size.height)
        chapters.drop(1).forEach {
            val share = it.at / length
            if (abs(share - played) * width < thumb.toPx() + gap.width) return@forEach
            val x = inset.toPx() + width * if (layoutDirection == LayoutDirection.Rtl) 1 - share else share
            drawRect(Color.Black, Offset(x - gap.width / 2, 0f), gap, blendMode = BlendMode.Clear)
        }
    }
}
