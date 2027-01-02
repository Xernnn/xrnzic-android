package com.simohypers.limusic.ui.screen.home

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.simohypers.limusic.domain.data.model.home.HomeItem
import com.simohypers.limusic.domain.foryou.Mix
import com.simohypers.limusic.viewModel.HomeLayout
import com.simohypers.limusic.viewModel.PODCASTS_SECTION
import com.simohypers.limusic.viewModel.PodcastsViewModel
import com.simohypers.limusic.viewModel.VIDEOS_SECTION
import com.simohypers.limusic.viewModel.hides
import com.simohypers.limusic.viewModel.videosIn
import limusic.composeapp.generated.resources.Res
import limusic.composeapp.generated.resources.podcasts
import limusic.composeapp.generated.resources.videos
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

/** Podcasts and Videos, as long as they are on and have something: the section and what it shows. */
@Composable
internal fun askedFor(
    layout: HomeLayout,
    mixes: List<Mix>,
    viewModel: PodcastsViewModel = koinViewModel(),
): List<Pair<String, HomeItem>> {
    val podcasts by viewModel.cards.collectAsStateWithLifecycle()
    val (withPodcasts, withVideos) = !layout.hides(PODCASTS_SECTION) to !layout.hides(VIDEOS_SECTION)
    // Home can stay open for days: looked at again whenever it is come back to.
    LifecycleResumeEffect(withPodcasts) {
        if (withPodcasts) viewModel.load()
        onPauseOrDispose { }
    }
    val videos = remember(mixes, withVideos) { if (withVideos) videosIn(mixes) else emptyList() }
    val titles = stringResource(Res.string.podcasts) to stringResource(Res.string.videos)
    return remember(podcasts, withPodcasts, videos, titles) {
        listOf(
            PODCASTS_SECTION to HomeItem(if (withPodcasts) podcasts else emptyList(), titles.first),
            VIDEOS_SECTION to HomeItem(videos, titles.second),
        ).filter { it.second.contents.isNotEmpty() }
    }
}
