package com.simohypers.limusic.data.views

import com.simohypers.limusic.domain.views.Count
import com.simohypers.limusic.domain.views.Counted
import com.simohypers.limusic.kotlinytmusicscraper.models.MusicShelfRenderer.Content.MusicMultiRowListItemRenderer
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.toByteArray
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import okio.Path.Companion.toPath
import java.io.File
import java.nio.file.Files
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

private const val DAY = 86_400_000L

class ViewCountsTest {
    private val sample = Json.parseToJsonElement(File("../../docs/xrnzic/views-sample.json").readText()).jsonObject
    private val album = sample.getValue("album").jsonObject
    private val podcast = sample.getValue("podcast").jsonObject
    private val dir: File = Files.createTempDirectory("views").toFile()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    /** What each request was about. */
    private val asked = CopyOnWriteArrayList<String>()
    private val gone = CopyOnWriteArrayList<String>()
    private var status = HttpStatusCode.OK
    private var feed: String? = sample.getValue("feed").jsonObject.getValue("answer").jsonPrimitive.content
    private var gate = CompletableDeferred(Unit)

    @Volatile private var now = 1000 * DAY
    private var language = "en"

    /** A queue has 1.8B views for each video, unless one of them is [gone] or the sample says something else. */
    private fun answer(body: JsonObject): String? {
        val ids = body["videoIds"]?.jsonArray?.map { it.jsonPrimitive.content }
        val page = body["browseId"]?.jsonPrimitive?.content
        asked += ids?.joinToString() ?: page ?: "more ${body.getValue("continuation").jsonPrimitive.content}"
        if (ids == null) {
            val of =
                when (page) {
                    "MPREa" -> album
                    null -> podcast.getValue("next").jsonObject
                    else -> podcast.getValue("first").jsonObject
                }
            return of.getValue("answer").toString()
        }
        if (ids.any { it in gone }) return null
        val queue = sample.getValue("queue").jsonObject.getValue("answer").jsonObject
        val rows = queue.getValue("queueDatas").jsonArray.map { it.toString() }
        val video = rows.first { "ccccccccccc" in it }
        return ids.joinToString(",", "{\"queueDatas\":[", "]}") { id ->
            rows.firstOrNull { "\"videoId\":\"$id\"" in it } ?: video.replace("ccccccccccc", id)
        }
    }

    private fun counts() =
        ViewCounts(
            scope,
            ViewAnswers(
                HttpClient(
                    MockEngine { request ->
                        val answer =
                            if (request.method == HttpMethod.Get) {
                                feed.also { asked += "feed ${request.url.parameters["playlist_id"]}" }
                            } else {
                                answer(Json.parseToJsonElement(request.body.toByteArray().decodeToString()).jsonObject)
                            }
                        gate.await()
                        respond(answer.orEmpty(), if (answer == null) HttpStatusCode.NotFound else status)
                    },
                ),
            ) { language },
            "$dir/kept/views.json".toPath(),
            { language },
            { now },
        )

    private fun video(id: String) = Counted(id, "A video", null)

    private suspend fun ViewCounts.told(id: String) = withTimeout(5_000) { counts.first { id in it }.getValue(id) }

    private fun plays(of: JsonObject) =
        of.getValue("plays").jsonArray.map { it.jsonObject }.map { p ->
            Plays(p.getValue("id").jsonPrimitive.content, p.getValue("title").jsonPrimitive.content, p.getValue("count").jsonPrimitive.content)
        }

    private val views = Count("1.8B", plays = false)

    @AfterTest
    fun clean() {
        scope.cancel()
        dir.deleteRecursively()
    }

    @Test
    fun `counts are read as the laptop app reads them`() {
        val queue = sample.getValue("queue").jsonObject
        val lines =
            queue.getValue("lines").jsonArray.map { it.jsonObject }.map { l ->
                Line(l.getValue("id").jsonPrimitive.content, l.getValue("count").jsonPrimitive.contentOrNull, l.getValue("page").jsonPrimitive.contentOrNull)
            }
        assertEquals(lines, linesIn(queue.getValue("answer")))
        val feed = sample.getValue("feed").jsonObject
        assertEquals(plays(feed), feedIn(feed.getValue("answer").jsonPrimitive.content))
        sample.getValue("short").jsonArray.map { it.jsonObject }.forEach {
            assertEquals(it.getValue("count").jsonPrimitive.content, short(it.getValue("views").jsonPrimitive.long))
        }
        val plays = playsIn(album.getValue("answer"))
        assertEquals(plays(album), plays)
        listOf("first", "next").map { podcast.getValue(it).jsonObject }.forEach {
            assertEquals(Listed(plays(it), it.getValue("more").jsonPrimitive.contentOrNull), listedIn(it.getValue("answer")))
        }
        sample.getValue("found").jsonArray.map { it.jsonObject }.forEach {
            assertEquals(it.getValue("count").jsonPrimitive.contentOrNull, plays.of(it.getValue("id").jsonPrimitive.content, it.getValue("title").jsonPrimitive.content), "$it")
        }
    }

    @Test
    fun `the row of an episode has its views and its day`() {
        val json = Json { ignoreUnknownKeys = true; explicitNulls = false }
        sample.getValue("rows").jsonArray.map { it.jsonObject }.forEach {
            val row = json.decodeFromJsonElement<MusicMultiRowListItemRenderer>(it.getValue("row"))
            assertEquals(it.getValue("said").jsonPrimitive.contentOrNull, row.views, "$it")
            assertEquals(it.getValue("day").jsonPrimitive.contentOrNull, row.day, "$it")
        }
    }

    @Test
    fun `a screen of videos is one request, and an album one for all its songs`() =
        runBlocking {
            val counts = counts()
            val videos = (10..29).map { "ddddddddd$it" }
            videos.forEach { counts.want(video(it)) }
            counts.want(Counted("aaaaaaaaaa1", "Harbour Lights", "MPREa"))
            counts.want(Counted("bbbbbbbbbb1", "harbour lights", "MPREa"))
            assertEquals(Count("42M", plays = true), counts.told("bbbbbbbbbb1"))
            assertEquals(Count("42M", plays = true), counts.told("aaaaaaaaaa1"))
            assertEquals(views, counts.told(videos.last()))
            assertEquals(listOf(videos.joinToString(), "MPREa"), asked.toList())
        }

    @Test
    fun `what comes without its album is told it by the queue`() =
        runBlocking {
            val counts = counts()
            counts.want(Counted("aaaaaaaaaa1", "Harbour Lights", null))
            assertEquals(Count("42M", plays = true), counts.told("aaaaaaaaaa1"))
            assertEquals(listOf("aaaaaaaaaa1", "MPREa"), asked.toList())
        }

    @Test
    fun `a song its album has no count for is asked for by itself`() =
        runBlocking {
            val counts = counts()
            counts.want(Counted("aaaaaaaaaa3", "Out Today", "MPREa"))
            assertEquals(views, counts.told("aaaaaaaaaa3"))
        }

    /** They stayed on screen, and were kept for a week as the new language's. */
    @Test
    fun `another language asks again`() =
        runBlocking {
            val counts = counts()
            counts.want(video("ccccccccccc"))
            assertEquals(views, counts.told("ccccccccccc"))
            language = "ja"
            counts.want(video("ccccccccccc"))
            withTimeout(5_000) { while (asked.size < 2) delay(10) }
            assertEquals(views, counts.told("ccccccccccc"))
        }

    @Test
    fun `an episode is looked for further down its podcast`() =
        runBlocking {
            val counts = counts()
            counts.want(Counted("eeeeeeeeee1", "A long talk about gardens", null))
            assertEquals(Count("6.8M", plays = false), counts.told("eeeeeeeeee1"))
            assertEquals(listOf("eeeeeeeeee1", "feed PLgarden", "VLPLgarden", "more NEXT"), asked.toList())
        }

    @Test
    fun `a new episode takes no more than the feed of its podcast`() =
        runBlocking {
            val counts = counts()
            counts.want(Counted("eeeeeeeeee9", "What the bees did next", "MPSPPLgarden"))
            assertEquals(Count("1.6M", plays = false), counts.told("eeeeeeeeee9"))
            delay(400)
            assertEquals(listOf("feed PLgarden"), asked.toList())
        }

    @Test
    fun `a podcast without a feed has its list all the same`() =
        runBlocking {
            feed = null
            val counts = counts()
            counts.want(Counted("eeeeeeeeee1", "A long talk about gardens", "MPSPPLgarden"))
            assertEquals(Count("6.8M", plays = false), counts.told("eeeeeeeeee1"))
            assertEquals(listOf("feed PLgarden", "VLPLgarden", "more NEXT"), asked.toList())
        }

    @Test
    fun `an episode is not taken for another of its name, nor looked for for ever`() {
        val learnt = mutableMapOf<String, Count?>()
        val board = Board { id, count -> learnt[id] = count }
        board.want(Counted("eeeeeeeeee1", "Live", null))
        board.lined((board.next() as Job.Lines).asks, listOf(Line("eeeeeeeeee1", null, "MPSPa")))
        var parts = 0
        while (board.next() is Job.Page) board.paged("MPSPa", Listed(listOf(Plays("other${parts++}", "Live", "9K")), "more"))
        assertEquals(PAGES, parts)
        assertEquals(null, learnt.getValue("eeeeeeeeee1"))
    }

    @Test
    fun `a video that is gone does not take the others with it`() =
        runBlocking {
            val counts = counts()
            val videos = (10..29).map { "ddddddddd$it" }
            gone += videos[7]
            videos.forEach { counts.want(video(it)) }
            withTimeout(5_000) { counts.counts.first { it.size == 19 } }
            assertEquals(videos.toSet() - gone, counts.counts.value.keys)
            assertTrue(asked.size in 5..12, "$asked")
        }

    @Test
    fun `what is known is not asked for again for a week`() =
        runBlocking {
            val counts = counts()
            counts.want(video("ccccccccccc"))
            counts.told("ccccccccccc")
            now += 7 * DAY - 1
            counts.want(video("ccccccccccc"))
            delay(400)
            assertEquals(1, asked.size)
            now += 1
            counts.want(video("ccccccccccc"))
            withTimeout(5_000) { while (asked.size < 2) delay(5) }
            assertEquals(views, counts.told("ccccccccccc"), "the old one shows meanwhile")
        }

    @Test
    fun `only what is still on screen is asked for`() =
        runBlocking {
            gate = CompletableDeferred()
            val counts = counts()
            val ids = (100..199).map { "ddddddd$it" + "e" }
            ids.take(3).forEach { counts.want(video(it)) }
            withTimeout(5_000) { while (asked.isEmpty()) delay(5) }
            ids.drop(3).forEach { counts.want(video(it)) }
            gate.complete(Unit)
            counts.told(ids.last())
            assertEquals(listOf(ids.take(3), ids.takeLast(WAITING)).map { it.joinToString() }, asked.toList())
        }

    @Test
    fun `a refusal is left alone for a while`() =
        runBlocking {
            status = HttpStatusCode.TooManyRequests
            val counts = counts()
            counts.want(video("ccccccccccc"))
            withTimeout(5_000) { while (asked.isEmpty()) delay(5) }
            delay(400)
            now += 14 * 60_000
            counts.want(video("ccccccccccc"))
            delay(400)
            assertEquals(1, asked.size)
            status = HttpStatusCode.OK
            now += 60_000
            counts.want(video("ccccccccccc"))
            assertEquals(views, counts.told("ccccccccccc"))
        }

    @Test
    fun `counts are kept in a file until the language changes`() =
        runBlocking {
            counts().run {
                want(video("ccccccccccc"))
                told("ccccccccccc")
            }
            val file = File(dir, "kept/views.json")
            withTimeout(10_000) { while (!file.exists()) delay(20) }
            val again = counts()
            again.want(video("ccccccccccc"))
            assertEquals(views, again.told("ccccccccccc"))
            assertEquals(1, asked.size)
            language = "ja"
            counts().want(video("ccccccccccc"))
            withTimeout(5_000) { while (asked.size < 2) delay(5) }
        }

    @Test
    fun `a file of ones own is never asked about`() =
        runBlocking {
            val counts = counts()
            listOf("", "local-12", "content://media/external/audio/12").forEach { counts.want(video(it)) }
            delay(400)
            assertFalse(asked.any())
        }
}
