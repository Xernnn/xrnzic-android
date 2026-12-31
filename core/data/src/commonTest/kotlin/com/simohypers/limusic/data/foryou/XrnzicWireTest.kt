package com.simohypers.limusic.data.foryou

import com.simohypers.limusic.data.io.fileSystem
import com.simohypers.limusic.domain.foryou.ForYou
import com.simohypers.limusic.domain.foryou.HiddenPlaylist
import com.simohypers.limusic.domain.foryou.Hiding
import com.simohypers.limusic.domain.foryou.Mix
import com.simohypers.limusic.domain.foryou.SKIPS_KEPT
import com.simohypers.limusic.domain.foryou.SharedSettings
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import kotlinx.serialization.json.put
import okio.Path.Companion.toPath
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class XrnzicWireTest {
    /** The file laptop xrnzic keeps an identical copy of. */
    private val sample =
        Json.parseToJsonElement(fileSystem().read("../../docs/xrnzic/sync-sample.json".toPath()) { readUtf8() }).jsonObject
    private val now = sample.getValue("now_ms").jsonPrimitive.long
    private val account = sample.getValue("account").jsonPrimitive.content

    private data class Here(
        val settings: SharedSettings = SharedSettings(),
        val mixes: ForYou? = null,
    )

    private fun Here.after(
        message: JsonObject,
        account: String?,
    ): Here {
        val theirs = mixesFrom(message, account, now)
        return Here(settings.with(message, now), theirs?.takeIf { it.madeAt > (mixes?.madeAt ?: 0) } ?: mixes)
    }

    private fun Here.wire(): JsonObject = assertNotNull(settings.toWire(mixes, mixes?.account))

    private val mine = Here().after(sample.getValue("mine").jsonObject, account)

    @Test
    fun theSampleGoesInAndComesOutTheSame() {
        assertEquals(sample.getValue("message"), Here().after(sample.getValue("message").jsonObject, account).wire())
    }

    @Test
    fun everySampleCaseEndsAsWritten() {
        val cases = sample.getValue("cases").jsonArray.map { it.jsonObject }
        assertTrue(cases.size >= 20)
        cases.forEach { case ->
            val own = case["account"].let { if (it == null) account else it.jsonPrimitive.contentOrNull }
            val after = JsonObject(mine.after(case.getValue("message").jsonObject, own).wire() - "kind" - "v")
            assertEquals(case.getValue("after"), after, case.getValue("name").jsonPrimitive.content)
        }
    }

    @Test
    fun theAccountIsTheFirstHalfOfAHash() {
        assertEquals(account, accountMark(sample.getValue("channel").jsonPrimitive.content))
    }

    private val ofThisPhone = HiddenPlaylist("local:3", "Demos")

    @Test
    fun whatIsOnlyHereIsNeverSentAndStays() {
        val here =
            SharedSettings(
                tasteAt = 5,
                taste = setOf("local:7", "PLmadeUpTaste01"),
                hidingAt = 5,
                hiding = Hiding(lists = true, playlists = listOf(ofThisPhone, HiddenPlaylist("app:most_played", "Most played"))),
            )
        val sent = assertNotNull(here.toWire(null, "")).toString()
        listOf("local:", "app:", "Demos", "\"lists\"").forEach { assertTrue(it !in sent, it) }

        val new = here.with(sample.getValue("message").jsonObject, now)
        assertEquals(setOf("PLmadeUpTaste01", "LM", "local:7"), new.taste)
        assertTrue(ofThisPhone in new.hiding.playlists)
        assertTrue(new.hiding.lists)
    }

    @Test
    fun mixesGoOnlyUnderTheAccountThatIsSignedIn() {
        listOf(null, "", "0123456789abcdef").forEach { assertNull(mine.settings.toWire(mine.mixes, it)!!["mixes"]) }
        // Made before accounts were noted, or while YouTube did not say which it was.
        assertNull(mine.settings.toWire(mine.mixes!!.copy(account = null), null)!!["mixes"])
    }

    @Test
    fun aMessageTooLongForTheServerGoesWithoutItsMixes() {
        val song = mine.mixes!!.mixes.first().songs.first()
        val long = song.copy(title = "ộ".repeat(1000))
        val mixes = mine.mixes.copy(mixes = List(7) { Mix("mix$it", listOf("A"), List(40) { long }) })
        val sent = assertNotNull(mine.settings.toWire(mixes, account))
        assertNull(sent["mixes"])
        assertNotNull(sent["taste"])
    }

    @Test
    fun whatArrivesIsCapped() {
        val song = sample.getValue("message").jsonObject.getValue("mixes").jsonObject.getValue("lists").jsonArray[0].jsonObject.getValue("songs").jsonArray[0].jsonObject

        fun id(n: Int) = "v" + n.toString().padStart(10, '0')
        val message =
            buildJsonObject {
                put(
                    "taste",
                    buildJsonObject {
                        put("at_ms", now)
                        put("ids", JsonArray(List(5000) { JsonPrimitive("PLmadeUp$it") }))
                    },
                )
                put("skips", JsonObject((0 until 5000).associate { id(it) to JsonPrimitive(2) }))
                put(
                    "mixes",
                    buildJsonObject {
                        put("made_ms", now)
                        put("day", "2026-01-31")
                        put("account", account)
                        val songs = JsonArray(List(1000) { JsonObject(song + mapOf("id" to JsonPrimitive(id(it)), "title" to JsonPrimitive("x".repeat(9999)))) })
                        put(
                            "lists",
                            JsonArray(
                                List(50) {
                                    buildJsonObject {
                                        put("title", "y".repeat(9999))
                                        put("songs", songs)
                                    }
                                },
                            ),
                        )
                    },
                )
            }
        val after = Here().after(message, account)
        assertEquals(500, after.settings.taste.size)
        assertEquals(SKIPS_KEPT, after.settings.skips.size)
        val mixes = assertNotNull(after.mixes).mixes
        assertEquals(7, mixes.size)
        assertEquals(100, mixes[0].songs.size)
        assertEquals(200, mixes[0].songs[0].title.length)
        assertEquals(200, mixes[0].artists.single().length)
    }

    @Test
    fun aPictureComesOnlyFromYouTube() {
        fun picture(url: String): String? {
            val text = sample.getValue("message").toString().replace("https://lh3.googleusercontent.com/made-up=w544-h544", url)
            return mixesFrom(Json.parseToJsonElement(text).jsonObject, account, now)!!.mixes[0].songs[0].thumbnails?.single()?.url
        }
        assertEquals("https://i.ytimg.com/vi/x/hq720.jpg", picture("https://i.ytimg.com/vi/x/hq720.jpg"))
        listOf("http://i.ytimg.com/a", "https://example.com/i.ytimg.com/a", "https://i.ytimg.com.example.com/a", "file:///data/a").forEach { assertNull(picture(it), it) }
    }

    @Test
    fun junkInEveryPlaceChangesNothing() {
        val junk = listOf(JsonNull, JsonPrimitive(-1), JsonPrimitive(1e99), JsonPrimitive("x"), JsonArray(listOf(JsonNull)), JsonObject(mapOf("a" to JsonNull)))
        val message = sample.getValue("message").jsonObject
        for (part in listOf("taste", "hiding", "skips", "places", "mixes")) {
            for (thing in junk) {
                assertEquals(mine, mine.after(JsonObject(mapOf(part to thing)), account), "$part $thing")
                for (field in message.getValue(part).jsonObject.keys) {
                    // Must not throw, whatever it makes of the rest.
                    mine.after(JsonObject(mapOf(part to JsonObject(message.getValue(part).jsonObject + (field to thing)))), account)
                }
            }
        }
    }
}
