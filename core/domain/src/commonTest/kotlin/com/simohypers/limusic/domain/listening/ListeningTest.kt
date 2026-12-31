package com.simohypers.limusic.domain.listening

import com.simohypers.limusic.domain.data.player.GenericMediaItem
import com.simohypers.limusic.domain.data.player.GenericMediaMetadata
import com.simohypers.limusic.domain.foryou.notePlaces
import com.simohypers.limusic.domain.foryou.places
import com.simohypers.limusic.domain.foryou.sharedSettings
import com.simohypers.limusic.domain.manager.DataStoreManager
import com.simohypers.limusic.domain.mediaservice.player.MediaPlayerInterface
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.lang.reflect.Proxy
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Whatever the test doesn't say throws. */
private inline fun <reified T> nothing(): T =
    Proxy.newProxyInstance(T::class.java.classLoader, arrayOf(T::class.java)) { _, method, _ -> error("not here: ${method.name}") } as T

private class Store : DataStoreManager by nothing() {
    val kept = MutableStateFlow<Map<String, String>>(emptyMap())
    override val playbackSpeed: Flow<Float> = flowOf(1.3f)
    override val pitch: Flow<Int> = flowOf(2)

    override fun getString(key: String): Flow<String?> = kept.map { it[key] }

    override suspend fun putString(
        key: String,
        value: String,
    ) = kept.update { it + (key to value) }
}

private class Player : MediaPlayerInterface by nothing() {
    var id = ""
    var at = 0.0
    var length = 0.0
    override val currentPosition get() = (at * 1000).toLong()
    override val duration get() = (length * 1000).toLong()
    override val currentMediaItem get() = GenericMediaItem(mediaId = id, uri = null, metadata = GenericMediaMetadata())

    override fun seekTo(positionMs: Long) {
        at = positionMs / 1000.0
    }
}

class ListeningTest {
    @Serializable
    private class Long(
        val name: String,
        val episode: Boolean,
        val length: Double,
        val long: Boolean,
    )

    @Serializable
    private class At(
        val name: String,
        val at: Double,
        val length: Double,
        val place: Int?,
    )

    @Serializable
    private class Start(
        val name: String,
        val place: Int,
        val age: kotlin.Long,
        val start: Int?,
    )

    @Serializable
    private class Sample(
        val long: List<Long>,
        val places: List<At>,
        val starts: List<Start>,
    )

    /** The file laptop xrnzic keeps an identical copy of. */
    @Test
    fun theSampleComesOut() {
        val sample = Json.decodeFromString<Sample>(File("../../docs/xrnzic/listening-sample.json").readText())
        assertTrue(minOf(sample.long.size, sample.places.size, sample.starts.size) > 3)
        sample.long.forEach { assertEquals(it.long, isLong(it.episode, it.length), it.name) }
        sample.places.forEach { assertEquals(it.place, placeAt(it.at, it.length), it.name) }
        sample.starts.forEach { assertEquals(it.start, startFrom(it.place, it.age), it.name) }
    }

    private val store = Store()
    private val player = Player()
    private var room = false
    private var now = 1_769_800_000_000

    private fun listening() = Listening(store, { room }, CoroutineScope(Dispatchers.Unconfined)) { now }

    private val listening = listening()

    private fun Listening.play(
        id: String,
        episode: Boolean = true,
        length: Double = 3600.0,
    ) {
        player.id = id
        player.at = 0.0
        player.length = length
        began(id, episode, length, player, fromTop = true)
    }

    private fun Listening.hear(until: Double) {
        while (player.at < until) {
            player.at = minOf(player.at + 1, until)
            now += 1000
            tick(player, 1000, crossing = false)
        }
    }

    private fun places() = runBlocking { store.places().first() }

    private val offer get() = listening.offer.value

    @Test
    fun anEpisodeGoesOnWhereItWasLeft() {
        listening.play("aaaaaaaaaa1")
        assertEquals(0.0, player.at)
        listening.hear(754.0)
        listening.play("bbbbbbbbbb2")
        assertEquals(0.0, player.at)
        assertEquals(754, places().getValue("aaaaaaaaaa1").s)
        now += 3_600_000
        listening.play("aaaaaaaaaa1")
        assertEquals(749.0, player.at)
        // And the start is offered.
        listening.accept(offer!!)
        assertEquals(0.0, player.at)
        assertNull(offer)
        // Which loses nothing until it is really listened to again.
        listening.hear(20.0)
        listening.play("bbbbbbbbbb2")
        assertEquals(754, places().getValue("aaaaaaaaaa1").s)
    }

    @Test
    fun heardToItsEndItStartsOver() {
        listening.play("aaaaaaaaaa1")
        listening.hear(1000.0)
        listening.paused()
        listening.hear(3590.0)
        listening.play("aaaaaaaaaa1")
        assertEquals(0.0, player.at)
        assertEquals(0, places().getValue("aaaaaaaaaa1").s)
    }

    @Test
    fun aSongStartsAtTheTopAndALongOneDoesNot() {
        listening.play("aaaaaaaaaa1", episode = false, length = 240.0)
        listening.hear(100.0)
        listening.play("bbbbbbbbbb2", episode = false, length = 5400.0)
        listening.hear(600.0)
        listening.play("aaaaaaaaaa1", episode = false, length = 240.0)
        assertEquals(0.0, player.at)
        listening.play("bbbbbbbbbb2", episode = false, length = 5400.0)
        assertEquals(600.0, player.at)
        assertEquals(setOf("bbbbbbbbbb2"), places().keys)
    }

    @Test
    fun aLengthThatComesLateStillGoesOn() {
        runBlocking { store.notePlaces(mapOf("aaaaaaaaaa1" to Place(now, 600, 5400))) }
        player.id = "aaaaaaaaaa1"
        listening.began("aaaaaaaaaa1", false, 0.0, player, fromTop = true)
        listening.tick(player, 50, crossing = false)
        assertEquals(0.0, player.at)
        player.length = 5400.0
        listening.tick(player, 50, crossing = false)
        assertEquals(600.0, player.at)
    }

    @Test
    fun askedToStartFurtherInItDoes() {
        runBlocking { store.notePlaces(mapOf("aaaaaaaaaa1" to Place(now, 600, 3600))) }
        player.at = 90.0
        listening.began("aaaaaaaaaa1", true, 3600.0, player, fromTop = false)
        assertEquals(90.0, player.at)
        assertNull(offer)
    }

    @Test
    fun killedWithoutAPauseItLosesTenSecondsAtMost() {
        listening.play("aaaaaaaaaa1")
        listening.hear(757.0)
        // Not among those that linked devices are sent.
        assertEquals(emptyMap(), places())
        val again = listening()
        again.play("aaaaaaaaaa1")
        assertEquals(750.0, player.at)
    }

    /** Another device went on with it, and what it wrote down came here. */
    private fun elsewhere(s: Int) {
        now += 60_000
        runBlocking { store.notePlaces(mapOf("aaaaaaaaaa1" to Place(now, s, 3600))) }
        now += 1_000
    }

    /** A song put on next, or a stop, wrote where it was paused here over it, for every device. */
    @Test
    fun whatOnlyWaitedHereLeavesAnotherDevicesPlaceAlone() {
        listening.play("aaaaaaaaaa1")
        listening.hear(1200.0)
        listening.paused()
        elsewhere(2700)
        listening.play("bbbbbbbbbb2", episode = false, length = 240.0)
        assertEquals(2700, places().getValue("aaaaaaaaaa1").s)
    }

    @Test
    fun playedOnItGoesToWhereAnotherDeviceGot() {
        listening.play("aaaaaaaaaa1")
        listening.hear(1200.0)
        listening.paused()
        elsewhere(2700)
        listening.resumed()
        assertEquals(2700.0, player.at)
        assertEquals(Listening.Offer("aaaaaaaaaa1", 1200.0, startOver = false), offer)
        // Back to where it was here, if that is wanted: and there it stays.
        listening.accept(offer!!)
        listening.hear(1230.0)
        assertEquals(1230.0, player.at)
        listening.paused()
        assertEquals(1230, places().getValue("aaaaaaaaaa1").s)
    }

    /** The app was closed in between: it stands where it was closed, not at its top. */
    @Test
    fun afterARestartToo() {
        listening.play("aaaaaaaaaa1")
        listening.hear(1200.0)
        listening.paused()
        elsewhere(2700)
        val again = listening()
        again.began("aaaaaaaaaa1", true, 3600.0, player, fromTop = false)
        assertEquals(1200.0, player.at)
        again.resumed()
        assertEquals(2700.0, player.at)
    }

    /** The phone was off the net: the other device's place comes a moment after Play. */
    @Test
    fun aPlaceThatComesJustAfterPlayCountsToo() {
        listening.play("aaaaaaaaaa1")
        listening.hear(1200.0)
        listening.paused()
        now += 60_000
        val there = now
        now += 30_000
        listening.resumed()
        listening.hear(1204.0)
        runBlocking { store.notePlaces(mapOf("aaaaaaaaaa1" to Place(there, 2700, 3600))) }
        // Ten seconds after Play, which went on 5 seconds earlier.
        assertEquals(1204.0, player.at)
        listening.hear(1205.0)
        assertEquals(2700.0, player.at)
    }

    @Test
    fun itStaysWhereTheListenerPutIt() {
        listening.play("aaaaaaaaaa1")
        listening.hear(1200.0)
        listening.paused()
        elsewhere(2700)
        listening.jumping(player, 600.0)
        player.at = 600.0
        listening.resumed()
        listening.hear(615.0)
        assertEquals(615.0, player.at)
        // Only a little further there: not worth a jump.
        listening.paused()
        elsewhere(640)
        listening.resumed()
        assertTrue(player.at < 616)
    }

    @Test
    fun aRoomOrAnotherDeviceIsLeftAlone() {
        runBlocking { store.notePlaces(mapOf("aaaaaaaaaa1" to Place(now, 600, 3600))) }
        room = true
        listening.play("aaaaaaaaaa1")
        assertEquals(0.0, player.at)
        listening.hear(100.0)
        listening.jumping(player, 3000.0)
        assertNull(offer)
        listening.paused()
        now += 600_000
        listening.resumed()
        assertEquals(100.0, player.at)
        assertEquals(600, places().getValue("aaaaaaaaaa1").s)
    }

    @Test
    fun aLongPauseGoesBackALittle() {
        listening.play("aaaaaaaaaa1")
        listening.hear(300.0)
        listening.paused()
        now += 59_000
        listening.resumed()
        assertEquals(300.0, player.at)
        listening.paused()
        now += 60_000
        listening.resumed()
        assertEquals(295.0, player.at)
    }

    @Test
    fun aJumpOffersTheWayBackFromTheFirst() {
        listening.play("aaaaaaaaaa1")
        listening.hear(300.0)
        listening.jumping(player, 340.0)
        assertNull(offer)
        listening.jumping(player, 2000.0)
        player.at = 2000.0
        listening.jumping(player, 1500.0)
        player.at = 1500.0
        assertEquals(Listening.Offer("aaaaaaaaaa1", 300.0, startOver = false), offer)
        listening.accept(offer!!)
        assertEquals(300.0, player.at)
        listening.play("bbbbbbbbbb2", episode = false, length = 240.0)
        listening.jumping(player, 200.0)
        assertNull(offer)
    }

    @Test
    fun skipsGoAsFarAsChosenAndStayInside() {
        player.length = 100.0
        player.at = 50.0
        listening.skip(player, backwards = true)
        assertEquals(35.0, player.at)
        runBlocking { store.setSkip(backwards = false, secs = 60) }
        listening.skip(player, backwards = false)
        assertEquals(95.0, player.at)
        listening.skip(player, backwards = false)
        assertEquals(100.0, player.at)
        runBlocking { store.setSkip(backwards = true, secs = 7) }
        player.at = 10.0
        listening.skip(player, backwards = true)
        assertEquals(0.0, player.at)
        assertEquals(15, listening.skips.value.back)
    }

    @Test
    fun anEpisodeHasASpeedOfItsOwn() =
        runBlocking {
            store.setEpisodeSpeed(1.5f)
            store.setEvenVoices(true)
            listening.play("aaaaaaaaaa1", episode = false, length = 5400.0)
            assertEquals(1.3f to 2, listening.tempo.first())
            assertNull(listening.sound.first())
            listening.play("bbbbbbbbbb2")
            assertEquals(1.5f to 0, listening.tempo.first())
            assertEquals(EpisodeSound(evenVoices = true), listening.sound.first())
        }

    /** Where it plays is written every few seconds, and each time the skips, the places and the rest were read again. */
    @Test
    fun aPositionWrittenReadsNothingElseAgain() {
        runBlocking { store.notePlaces(mapOf("aaaaaaaaaa1" to Place(now, 600, 3600))) }
        var told = 0
        val following = CoroutineScope(Dispatchers.Unconfined).launch { store.sharedSettings().collect { told++ } }
        val before = told
        runBlocking { repeat(10) { store.putString("position", "$it") } }
        assertEquals(before, told)
        runBlocking { store.notePlaces(mapOf("aaaaaaaaaa1" to Place(now + 1, 700, 3600))) }
        assertTrue(told > before)
        following.cancel()
    }

    @Test
    fun theOldestPlacesGo() {
        val all = (1..PLACES_KEPT).associate { "id$it" to Place(it.toLong(), 60, 3600) }
        val new = all.newest(mapOf("new" to Place(1000, 60, 3600), "id5" to Place(4, 99, 3600)))
        assertEquals(PLACES_KEPT, new.size)
        assertFalse("id1" in new)
        assertEquals(60, new.getValue("id5").s)
    }
}
