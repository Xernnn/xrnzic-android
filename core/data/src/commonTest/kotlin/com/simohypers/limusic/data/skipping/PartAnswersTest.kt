package com.simohypers.limusic.data.skipping

import com.simohypers.limusic.data.io.fileSystem
import com.simohypers.limusic.domain.skipping.Marked
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.runBlocking
import okio.Path.Companion.toPath
import java.io.File
import java.nio.file.Files
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

private const val SONG = "9bZkp7q19f0"
private const val DAY = 86_400_000L

class PartAnswersTest {
    private val dir: File = Files.createTempDirectory("parts").toFile()
    private val asked = mutableListOf<String>()
    private var status = HttpStatusCode.OK
    private var body = """[{"videoID":"another","segments":[]},{"videoID":"$SONG","segments":[{"category":"music_offtopic","actionType":"skip","segment":[0,4.5],"videoDuration":252.2,"votes":9}]}]"""
    private var now = 1000 * DAY
    private val marked = listOf(Marked("music_offtopic", "skip", listOf(0.0, 4.5), 252.2))

    private fun answers() =
        PartAnswers(
            file = "$dir/kept/answers.json".toPath(),
            http =
                HttpClient(
                    MockEngine {
                        asked += it.url.toString()
                        respond(body, status)
                    },
                ),
            now = { now },
            downloaded = { false },
        )

    @AfterTest
    fun clean() {
        dir.deleteRecursively()
    }

    @Test
    fun theServiceIsNeverToldWhichSong() =
        runBlocking {
            assertEquals(marked, answers().of(SONG))
            assertTrue("/api/skipSegments/${prefixOf(SONG)}?" in asked.single())
            assertEquals(4, prefixOf(SONG).length)
            assertFalse(SONG in asked.single())
            assertTrue("music_offtopic" in asked.single() && "intro" !in asked.single())
        }

    @Test
    fun anAnswerIsKeptAWeekAndNothingADay() =
        runBlocking {
            answers().of(SONG)
            now += 7 * DAY - 1
            assertEquals(marked, answers().of(SONG))
            assertEquals(1, asked.size)
            now += 1
            status = HttpStatusCode.NotFound
            assertEquals(emptyList(), answers().of(SONG))
            now += DAY - 1
            answers().of(SONG)
            assertEquals(2, asked.size)
            now += 1
            answers().of(SONG)
            assertEquals(3, asked.size)
        }

    @Test
    fun anOldAnswerServesWhileTheServiceFails() =
        runBlocking {
            answers().of(SONG)
            now += 30 * DAY
            status = HttpStatusCode.InternalServerError
            assertEquals(marked, answers().of(SONG))
            body = "<html>"
            status = HttpStatusCode.OK
            assertEquals(marked, answers().of(SONG))
        }

    @Test
    fun aSongOfThePhoneIsNotAskedAbout() =
        runBlocking {
            assertEquals(emptyList(), answers().of("local:7"))
            assertTrue(asked.isEmpty() && !fileSystem().exists("$dir/kept".toPath()))
        }
}
