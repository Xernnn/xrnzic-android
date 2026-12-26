package com.simohypers.limusic.kotlinytmusicscraper.cipher

import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import okio.FileSystem
import okio.SYSTEM
import kotlin.random.Random
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull

private const val OLD = "0a1b2c3d"
private const val NEW = "4e5f6a7b"
private const val TABLE = """{"schemaVersion":1,"players":{
  "$OLD":{"sig":"aB(1,2,INPUT)","nClass":"cD","sts":20001},
  "$NEW":{"sig":"eF(3,4,INPUT)","nClass":"gH","sts":20002}}}"""

/** A new engine on the same folder stands for a new process. */
class SavedPlayerTest {
    private val files = FileSystem.SYSTEM
    private val dir = FileSystem.SYSTEM_TEMPORARY_DIRECTORY / "saved-player-${Random.nextLong().toULong()}"
    private val asked = mutableListOf<String>()
    private var player = OLD
    private var script: suspend () -> String = { "var player = '$player';" }

    private val http =
        HttpClient(
            MockEngine { request ->
                val path = request.url.encodedPath
                when {
                    path == "/iframe_api" -> {
                        respond("""var u = 'https:\/\/www.youtube.com\/s\/player\/$player\/www-widgetapi.vflset\/';""")
                    }
                    path.endsWith("base.js") -> {
                        asked += "script"
                        respond(script())
                    }
                    request.headers[HttpHeaders.IfNoneMatch] == "\"one\"" -> {
                        asked += "table unchanged"
                        respond("", HttpStatusCode.NotModified, headersOf(HttpHeaders.ETag, "\"one\""))
                    }
                    else -> {
                        asked += "table"
                        respond(TABLE, headers = headersOf(HttpHeaders.ETag, "\"one\""))
                    }
                }
            },
        )

    private fun newProcess() = FaradayCipherEngine(http, Dispatchers.Default, saved = SavedPlayer(dir))

    private suspend fun FaradayCipherEngine.load(): String? = playerScript(playerInfo()!!.playerId)

    private fun damage(start: String) {
        val file = files.list(dir).single { it.name.startsWith(start) }
        val text = files.read(file) { readUtf8() }
        files.write(file) { writeUtf8(text.dropLast(5)) }
    }

    @AfterTest
    fun cleanUp() = files.deleteRecursively(dir)

    @Test
    fun aNewProcessDownloadsNeitherTheScriptNorTheTableAgain() =
        runBlocking {
            val first = newProcess().load()
            assertEquals(listOf("table", "script"), asked)
            assertEquals(first, newProcess().load())
            assertEquals(listOf("table", "script"), asked)
        }

    @Test
    fun anOldTableIsAskedForByItsEtag() =
        runBlocking {
            newProcess().load()
            SavedPlayer(dir).table(FaradayCipherEngine.PLAYER_CONFIG_URLS[0]).cachedAtMs = 0L
            asked.clear()
            assertEquals(20001, newProcess().playerInfo()?.signatureTimestamp)
            assertEquals(listOf("table unchanged"), asked)
            newProcess().playerInfo()
            assertEquals(1, asked.size)
        }

    @Test
    fun aDamagedFileIsReplaced() =
        runBlocking {
            val whole = newProcess().load()
            damage("player_script_")
            damage("player_table_")
            asked.clear()
            assertEquals(whole, newProcess().load())
            assertEquals(listOf("table", "script"), asked)
            newProcess().load()
            assertEquals(2, asked.size)
        }

    @Test
    fun aNewPlayerDropsTheOldScript() =
        runBlocking {
            newProcess().load()
            player = NEW
            assertEquals("var player = '$NEW';", newProcess().load())
            assertEquals(listOf("player_script_$NEW.js"), files.list(dir).map { it.name }.filter { "script" in it })
        }

    @Test
    fun aSongIsAskedForWhileTheSolverIsStillBeingBuilt() =
        runBlocking {
            val started = CompletableDeferred<Unit>()
            script = {
                started.complete(Unit)
                CompletableDeferred<String>().await()
            }
            val engine = newProcess()
            val building = launch(Dispatchers.Default) { engine.prepare(OLD) }
            withTimeout(10_000) {
                started.await()
                assertNotNull(engine.playerInfo())
            }
            building.cancel()
        }
}
