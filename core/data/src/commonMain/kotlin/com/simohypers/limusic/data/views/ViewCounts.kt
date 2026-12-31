package com.simohypers.limusic.data.views

import com.simohypers.limusic.data.io.fileDir
import com.simohypers.limusic.data.io.fileSystem
import com.simohypers.limusic.domain.views.Count
import com.simohypers.limusic.domain.views.Counted
import com.simohypers.limusic.domain.views.Views
import com.simohypers.limusic.kotlinytmusicscraper.YouTube
import com.simohypers.limusic.ktorext.getEngine
import com.simohypers.limusic.logger.Logger
import io.ktor.client.HttpClient
import io.ktor.client.plugins.HttpTimeout
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okio.Path
import okio.Path.Companion.toPath
import kotlin.concurrent.Volatile

private const val DAY_MS = 86_400_000L
private const val KEPT = 5_000

/** A screen comes row by row: this is waited for, so that it is asked about in one go. */
private const val GATHER_MS = 150L

/** One video that is gone spoils a request for many, which is then halved. This often at most. */
private const val HALVINGS = 12

/** How long nothing is asked after YouTube could not be reached, or said it was too much. */
private const val REST_MS = 60_000L
private const val LONG_REST_MS = 15 * 60_000L
private const val SAVE_AFTER_MS = 3_000L
private val VIDEO_ID = Regex("[A-Za-z0-9_-]{11}")
private val json = Json { ignoreUnknownKeys = true }

/** No [count]: YouTube has none. */
@Serializable
internal data class Learnt(
    val at: Long,
    val count: Count?,
) {
    /** A week, and a day for what had none. */
    fun isFresh(now: Long): Boolean = now - at in 0 until if (count == null) DAY_MS else 7 * DAY_MS
}

@Serializable
internal data class KeptCounts(
    /** "1.8B" is 「18億」 in another language. */
    val lang: String,
    val counts: Map<String, Learnt>,
)

fun viewCounts(youTube: YouTube): Views {
    val language = { youTube.locale.hl }
    val http =
        HttpClient(getEngine()) {
            expectSuccess = false
            install(HttpTimeout) { requestTimeoutMillis = 10_000 }
        }
    return ViewCounts(
        CoroutineScope(SupervisorJob() + Dispatchers.IO),
        ViewAnswers(http, language),
        "${fileDir()}/views/counts.json".toPath(),
        language,
        System::currentTimeMillis,
    )
}

/** Asked for as rows come on screen, many in one request, and kept a week (docs/xrnzic/views.md). */
internal class ViewCounts(
    private val scope: CoroutineScope,
    private val answers: ViewAnswers,
    private val file: Path,
    private val language: () -> String,
    private val now: () -> Long,
) : Views {
    /** Null until the file is read. */
    private val known = MutableStateFlow<Map<String, Learnt>?>(null)

    /** The language [known] is in. */
    @Volatile private var spoken = ""
    private val news = mutableMapOf<String, Learnt>()
    private val board = Board { id, count -> news[id] = Learnt(now(), count) }
    private val called = Channel<Unit>(Channel.CONFLATED)

    @Volatile private var restUntil = 0L

    override val counts: StateFlow<Map<String, Count>> =
        known
            .map { all -> buildMap { all?.forEach { (id, one) -> one.count?.let { put(id, it) } } } }
            .stateIn(scope, SharingStarted.Eagerly, emptyMap())

    /** From the first row on: YouTube is told the app's language a moment after the start. */
    private val reading by lazy {
        scope.launch {
            known.value = read()
            known.drop(1).collectLatest { all -> delay(SAVE_AFTER_MS).also { save(all.orEmpty()) } }
        }
    }

    init {
        scope.launch {
            known.filterNotNull().first()
            synchronized(board) { board.forget(::isKnown) }
            for (call in called) work()
        }
    }

    override fun want(what: Counted) {
        if (!VIDEO_ID.matches(what.id) || now() < restUntil) return
        reading
        if (known.value != null && language() != spoken) speak()
        if (isKnown(what.id)) return
        synchronized(board) { board.want(what) }
        called.trySend(Unit)
    }

    /** The app has another language now, which writes the counts another way: they are asked for again. */
    private fun speak() {
        synchronized(board) {
            if (language() == spoken) return
            spoken = language()
            known.value = emptyMap()
        }
    }

    private fun isKnown(id: String) = known.value?.get(id)?.isFresh(now()) == true

    /** Asks for all that waits, one request at a time. */
    private suspend fun work() {
        while (true) {
            delay(GATHER_MS)
            val job = tellingNews { board.next() } ?: return
            try {
                ask(job)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Logger.w("Views", "not asked: ${e.message}")
                restUntil = now() + if ((e as? NoAnswer)?.refused == true) LONG_REST_MS else REST_MS
                synchronized(board) { board.drop() }
            }
        }
    }

    private suspend fun ask(job: Job) {
        when (job) {
            is Job.Lines -> {
                val lines = lines(job.asks.map { it.id })
                tellingNews { board.lined(job.asks, lines) }
            }
            is Job.Page -> {
                val page = if (isPodcast(job.id)) answers.episodes(job.id, job.more) else answers.plays(job.id)
                tellingNews { board.paged(job.id, page) }
            }
        }
    }

    private suspend fun lines(ids: List<String>): List<Line> {
        val lines = mutableListOf<Line>()
        val groups = ArrayDeque(listOf(ids))
        var halvings = 0
        while (groups.isNotEmpty()) {
            val group = groups.removeFirst()
            val some = answers.lines(group)
            if (some != null) {
                lines += some
            } else if (group.size > 1 && halvings++ < HALVINGS) {
                groups += group.chunked((group.size + 1) / 2)
            }
        }
        return lines
    }

    private fun <T> tellingNews(what: () -> T): T =
        synchronized(board) {
            what().also {
                if (news.isNotEmpty()) {
                    val fresh = news.toMap()
                    news.clear()
                    known.update { it.orEmpty() + fresh }
                }
            }
        }

    private fun read(): Map<String, Learnt> {
        spoken = language()
        return runCatching { json.decodeFromString<KeptCounts>(fileSystem().read(file) { readUtf8() }) }
            .getOrNull()
            ?.takeIf { it.lang == spoken }
            ?.counts
            .orEmpty()
    }

    private fun save(all: Map<String, Learnt>) {
        val newest = if (all.size <= KEPT) all else all.entries.sortedByDescending { it.value.at }.take(KEPT).associate { it.toPair() }
        runCatching {
            file.parent?.let { fileSystem().createDirectories(it) }
            val next = file.parent!! / "${file.name}.tmp"
            fileSystem().write(next) { writeUtf8(json.encodeToString(KeptCounts(spoken, newest))) }
            fileSystem().atomicMove(next, file)
        }.onFailure { Logger.w("Views", "counts not kept: ${it.message}") }
    }
}
