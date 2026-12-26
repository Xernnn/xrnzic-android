package com.simohypers.limusic.domain.mediaservice.queue

/** The rows one queue has left behind it by playing them; another queue ([QueueState.epoch]) starts afresh. */
class HeardRows {
    private var epoch = 0L
    private val ids = HashSet<String>()

    fun add(
        epoch: Long,
        videoId: String?,
    ) {
        if (epoch != this.epoch) ids.clear()
        this.epoch = epoch
        videoId?.let(ids::add)
    }

    fun has(
        epoch: Long,
        videoId: String,
    ) = epoch == this.epoch && videoId in ids
}

/**
 * Shuffle is being turned on. A playlist started from its tenth song holds nine in front of the
 * playing one that nobody has heard: they join what is still to come, so that the whole playlist is
 * mixed. Those already played stay behind, for Previous. A radio has nothing to bring back.
 */
fun QueueState.bringBackUnheard() {
    if (radio || current !in items.indices) return
    val playing = items[current].videoId
    val (back, played) =
        items.subList(0, current).toList().partition {
            it.videoId != playing && !heard.has(epoch, it.videoId) && !it.queued && !it.queuedEnd && !it.autoplay && !it.suggested
        }
    if (back.isEmpty()) return
    val rest = items.subList(current, items.size).toList()
    // Behind what waits under Play next: that block keeps its place.
    val at = 1 + rest.drop(1).takeWhile { it.queued }.size
    items = (played + rest.take(at) + back + rest.drop(at)).toMutableList()
    current = played.size
}
