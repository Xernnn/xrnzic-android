package com.simohypers.limusic.viewModel

import androidx.lifecycle.viewModelScope
import com.simohypers.limusic.common.SELECTED_LANGUAGE
import com.simohypers.limusic.domain.data.model.browse.album.Track
import com.simohypers.limusic.domain.data.model.home.Content
import com.simohypers.limusic.domain.data.model.home.HomeItem
import com.simohypers.limusic.domain.data.model.searchResult.songs.Artist
import com.simohypers.limusic.domain.data.model.searchResult.songs.Thumbnail
import com.simohypers.limusic.domain.foryou.Mix
import com.simohypers.limusic.domain.foryou.places
import com.simohypers.limusic.domain.listening.Place
import com.simohypers.limusic.domain.manager.DataStoreManager
import com.simohypers.limusic.domain.repository.HomeRepository
import com.simohypers.limusic.domain.utils.MusicVideoType
import com.simohypers.limusic.domain.utils.Resource
import com.simohypers.limusic.viewModel.base.BaseViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import limusic.composeapp.generated.resources.Res
import limusic.composeapp.generated.resources.song
import limusic.composeapp.generated.resources.view_count
import kotlin.time.Clock

// What Home's Podcasts and Videos hold. docs/xrnzic/for-you.md has the rules.

private const val MOST = 20

/** The most of one artist, or of one podcast. */
private const val EACH = 2

/** A show, or an episode of one, as it is kept. */
@Serializable
data class PodcastCard(
    val title: String,
    /** An episode's. */
    val videoId: String? = null,
    /** A show's page. */
    val page: String? = null,
    /** The podcast an episode is from, or whose show it is. */
    val by: String? = null,
    val views: String? = null,
    val thumbnails: List<Thumbnail> = emptyList(),
) {
    val id get() = videoId ?: page.orEmpty()

    fun content() =
        Content(
            album = null,
            artists = listOfNotNull(by?.let { Artist(null, it) }),
            description = by.takeIf { videoId == null },
            isExplicit = false,
            playlistId = null,
            browseId = page,
            thumbnails = thumbnails,
            title = title,
            videoId = videoId,
            views = views,
            videoType = videoId?.let { "MUSIC_VIDEO_TYPE_PODCAST_EPISODE" },
        )
}

private fun Content.podcast(): PodcastCard? {
    val episode = videoId?.takeIf { it.isNotEmpty() }
    val show = browseId?.takeIf { episode == null && it.startsWith("MPSP") }
    if (episode == null && show == null) return null
    val by = artists?.firstOrNull()?.name?.takeIf { it.isNotEmpty() } ?: description.takeIf { show != null }
    return PodcastCard(title, episode, show, by, views, thumbnails)
}

/** The shows and episodes of the page's shelves, in their order. */
fun podcastsIn(
    page: List<HomeItem>,
    places: Map<String, Place>,
): List<PodcastCard> = page.flatMap { it.contents }.mapNotNull { it?.podcast() }.unheard(places).few({ it.id }) { it.by ?: it.id }

/** Without the episodes heard to their end. */
fun List<PodcastCard>.unheard(places: Map<String, Place>): List<PodcastCard> = filter { it.videoId?.let(places::get)?.s != 0 }

/** The music videos among the songs of the mixes, one of each mix by turns. */
fun videosIn(mixes: List<Mix>): List<Content> {
    val longest = mixes.maxOfOrNull { it.songs.size } ?: 0
    return (0 until longest)
        .flatMap { i -> mixes.mapNotNull { it.songs.getOrNull(i) } }
        .filter { MusicVideoType.isVideoSong(it.videoType) && !MusicVideoType.isPodcast(it.videoType) }
        .few({ it.videoId }) { song -> song.artists.orEmpty().joinToString { it.name } }
        .map(Track::card)
}

private fun <T> List<T>.few(
    id: (T) -> String,
    by: (T) -> String,
): List<T> {
    val of = HashMap<String, Int>()
    return distinctBy(id).filter { card -> of.merge(by(card).lowercase(), 1, Int::plus)!! <= EACH }.take(MOST)
}

private fun Track.card() =
    Content(
        album = album,
        artists = artists,
        description = null,
        isExplicit = isExplicit,
        playlistId = null,
        browseId = null,
        // Home draws a card as wide as its picture says it is.
        thumbnails = thumbnails.orEmpty().map { if (it.width == it.height) it.copy(width = it.height * 16 / 9) else it },
        title = title,
        videoId = videoId,
        views = views,
        durationSeconds = durationSeconds,
        videoType = videoType,
    )

/** Home's Podcasts, from YouTube Music's own page of them. */
class PodcastsViewModel(
    private val home: HomeRepository,
    private val store: DataStoreManager,
) : BaseViewModel() {
    /** [who]: the account and the language it was asked for. */
    @Serializable
    private data class Kept(
        val who: Int,
        val at: Long,
        val cards: List<PodcastCard>,
    )

    private val read = MutableStateFlow<List<PodcastCard>>(emptyList())

    val cards: StateFlow<List<Content>> =
        combine(read, store.places()) { cards, places -> cards.unheard(places).map(PodcastCard::content) }
            .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    private var reading: Job? = null

    /** Asks YouTube at most once in [FRESH_SECS]. */
    fun load() {
        if (reading?.isActive == true) return
        reading =
            viewModelScope.launch {
                val who = listOf(store.cookie.first().sapisid(), store.pageId.first(), store.getString(SELECTED_LANGUAGE).first(), store.location.first()).hashCode()
                val kept = store.getString(KEPT).first()?.let { runCatching { json.decodeFromString<Kept>(it) }.getOrNull() }?.takeIf { it.who == who }
                read.value = kept?.cards.orEmpty()
                val now = Clock.System.now().epochSeconds
                if (kept != null && now - kept.at in 0 until FRESH_SECS) return@launch
                val page = home.getHomeData(PAGE, getString(Res.string.view_count), getString(Res.string.song)).first() as? Resource.Success
                val cards = podcastsIn(page?.data?.second ?: return@launch, store.places().first())
                read.value = cards
                store.putString(KEPT, json.encodeToString(Kept(who, now, cards)))
            }
    }

    private companion object {
        /** Home's "Podcasts" chip, the same in every language. */
        const val PAGE = "ggMGSgQIDBAD"
        const val KEPT = "xrnzic_podcasts"
        const val FRESH_SECS = 6 * 3600
        val json = Json { ignoreUnknownKeys = true }

        /** The part of a sign-in that stays while the rest of it is renewed. */
        fun String.sapisid() = substringAfter("SAPISID=", "").substringBefore(';')
    }
}
