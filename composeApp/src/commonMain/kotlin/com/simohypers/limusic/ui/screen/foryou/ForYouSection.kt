package com.simohypers.limusic.ui.screen.foryou

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import coil3.compose.AsyncImage
import com.simohypers.limusic.domain.foryou.DISCOVER
import com.simohypers.limusic.domain.foryou.Mix
import com.simohypers.limusic.ui.component.LimusicLoader
import com.simohypers.limusic.ui.component.LocalHomeCardSize
import com.simohypers.limusic.ui.component.rememberHolderPainter
import com.simohypers.limusic.ui.icon.LimusicIcons
import com.simohypers.limusic.ui.icon.RestartAlt
import com.simohypers.limusic.ui.navigation.destination.foryou.MixDestination
import com.simohypers.limusic.ui.theme.rounded
import com.simohypers.limusic.ui.theme.typo
import com.simohypers.limusic.viewModel.ForYouViewModel
import limusic.composeapp.generated.resources.Res
import limusic.composeapp.generated.resources.discover
import limusic.composeapp.generated.resources.for_you
import limusic.composeapp.generated.resources.refresh
import org.jetbrains.compose.resources.stringResource

/** Home's first section: Discover and the mixes, as cards. */
@Composable
fun ForYouSection(
    mixes: List<Mix>,
    viewModel: ForYouViewModel,
    navController: NavController,
) {
    val making by viewModel.making.collectAsStateWithLifecycle()
    Column {
        Row(Modifier.fillMaxWidth().padding(start = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(Res.string.for_you),
                style = typo().headlineMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                modifier = Modifier.weight(1f),
            )
            IconButton(onClick = viewModel::redraw, enabled = !making) {
                if (making) {
                    LimusicLoader(Modifier.size(20.dp))
                } else {
                    Icon(
                        LimusicIcons.RestartAlt,
                        contentDescription = stringResource(Res.string.refresh),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }
        LazyRow {
            items(mixes, key = { it.id }) { mix ->
                MixCard(mix, LocalHomeCardSize.current) { navController.navigate(MixDestination(mix.id)) }
            }
        }
    }
}

@Composable
fun Mix.title(): String = if (id == DISCOVER) stringResource(Res.string.discover) else artists.joinToString(" & ")

@Composable
private fun MixCard(
    mix: Mix,
    size: Dp,
    onClick: () -> Unit,
) {
    Column(
        Modifier
            .clip(rounded(8.dp))
            .clickable(onClick = onClick)
            .padding(start = 10.dp, top = 10.dp, end = 10.dp, bottom = 6.dp)
            .width(size)
            .heightIn(min = size + 48.dp),
    ) {
        MixCovers(mix, Modifier.size(size).clip(rounded(10.dp)))
        Spacer(Modifier.height(8.dp))
        Text(
            mix.title(),
            style = typo().titleSmall,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** The covers of a mix's first songs, two by two; one alone when there are fewer. */
@Composable
fun MixCovers(
    mix: Mix,
    modifier: Modifier,
) {
    val covers = mix.songs.mapNotNull { it.thumbnails?.lastOrNull()?.url }.distinct().take(4)
    if (covers.size < 4) {
        Cover(covers.firstOrNull(), modifier)
    } else {
        Column(modifier, verticalArrangement = Arrangement.Top) {
            covers.chunked(2).forEach { pair ->
                Row(Modifier.weight(1f).fillMaxWidth()) {
                    pair.forEach { Cover(it, Modifier.weight(1f).fillMaxHeight()) }
                }
            }
        }
    }
}

@Composable
private fun Cover(
    url: String?,
    modifier: Modifier,
) {
    val holder = rememberHolderPainter()
    AsyncImage(
        model = url,
        placeholder = holder,
        error = holder,
        fallback = holder,
        contentDescription = null,
        contentScale = ContentScale.Crop,
        modifier = modifier,
    )
}
