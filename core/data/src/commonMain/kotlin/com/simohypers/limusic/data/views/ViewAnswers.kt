package com.simohypers.limusic.data.views

import com.simohypers.limusic.kotlinytmusicscraper.models.YouTubeClient
import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.parameter
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject

/**
 * A track and its count: on an album its plays, as YouTube Music counts them, every version of a song
 * together; in a podcast's list an episode's views.
 */
internal data class Plays(
    val id: String,
    val title: String,
    val count: String,
)

/** What a queue says about one of its rows: a video's views, or the album or podcast whose [page] has the count. */
internal data class Line(
    val id: String,
    val count: String?,
    val page: String?,
)

/** A podcast's newest episodes, or a hundred of its list, and what to ask for what follows with. */
internal data class Listed(
    val plays: List<Plays> = emptyList(),
    val more: String? = null,
)

/** YouTube wouldn't answer; [refused] when it said it was asked too much. */
internal class NoAnswer(
    val refused: Boolean,
) : Exception()

/** The questions a count takes, each about many at once and asked without the account. */
internal class ViewAnswers(
    private val http: HttpClient,
    private val language: () -> String,
) {
    /** The rows a queue of [ids] has (1 KB for each). Null: the whole of it is refused when one of them is gone. */
    suspend fun lines(ids: List<String>): List<Line>? =
        ask("$MUSIC/music/get_queue", YouTubeClient.WEB_REMIX, ENGLISH) { putJsonArray("videoIds") { ids.forEach { add(it) } } }?.let(::linesIn)

    /** An album's own page (8 KB). */
    suspend fun plays(album: String): Listed =
        Listed(ask("$MUSIC/browse", YouTubeClient.WEB_REMIX, language()) { put("browseId", album) }?.let(::playsIn).orEmpty())

    /**
     * A podcast's newest episodes (12 KB), then with [more] all of them, a hundred at a time (50 KB).
     * On the podcast's own page in YouTube Music they come with each row ([views]).
     */
    suspend fun episodes(
        podcast: String,
        more: String?,
    ): Listed {
        val playlist = podcast.removePrefix("MPSP")
        if (more == null) return Listed(newest(playlist), "VL$playlist")
        val list = ask("$YOUTUBE/browse", YouTubeClient.WEB, ENGLISH) { put(if (more.startsWith("VL")) "browseId" else "continuation", more) }
        return list?.let(::listedIn) ?: Listed()
    }

    /** A podcast can be without a feed, and has its list all the same. */
    private suspend fun newest(playlist: String): List<Plays> {
        val feed =
            http.get(FEED) {
                parameter("playlist_id", playlist)
                header(HttpHeaders.UserAgent, YouTubeClient.WEB.userAgent)
            }
        return when {
            feed.status.isSuccess() -> feedIn(feed.bodyAsText())
            feed.isRefusal() -> throw NoAnswer(refused = true)
            else -> emptyList()
        }
    }

    private fun HttpResponse.isRefusal() = status.value == 403 || status.value == 429

    /** Null when there is no such thing: that is an answer, not a failure. */
    private suspend fun ask(
        url: String,
        client: YouTubeClient,
        language: String,
        what: JsonObjectBuilder.() -> Unit,
    ): JsonElement? {
        val answer =
            http.post("$url?prettyPrint=false") {
                contentType(ContentType.Application.Json)
                header(HttpHeaders.UserAgent, client.userAgent)
                header(HttpHeaders.Origin, url.substringBefore("/youtubei"))
                setBody(
                    buildJsonObject {
                        putJsonObject("context") {
                            putJsonObject("client") {
                                put("clientName", client.clientName)
                                put("clientVersion", client.clientVersion)
                                put("hl", language)
                                put("gl", "US")
                            }
                        }
                        what()
                    }.toString(),
                )
            }
        return when {
            answer.status.isSuccess() -> Json.parseToJsonElement(answer.bodyAsText())
            answer.status.value == 400 || answer.status.value == 404 -> null
            else -> throw NoAnswer(answer.isRefusal())
        }
    }

    private companion object {
        const val MUSIC = "https://music.youtube.com/youtubei/v1"
        const val YOUTUBE = "https://www.youtube.com/youtubei/v1"
        const val FEED = "https://www.youtube.com/feeds/videos.xml"

        /** The word a count stands with is only known in English. */
        const val ENGLISH = "en"
    }
}

private operator fun JsonElement?.get(key: String): JsonElement? = (this as? JsonObject)?.get(key)

private operator fun JsonElement?.get(at: Int): JsonElement? = (this as? JsonArray)?.getOrNull(at)

private val JsonElement?.text: String? get() = (this as? JsonPrimitive)?.contentOrNull

private fun JsonElement?.all(): List<JsonElement> = (this as? JsonArray).orEmpty()

/** "1.8B" of "1.8B views". "No views" is no figure. */
private fun figure(text: String): String? =
    (text.removeSuffix(" views").takeIf { it != text } ?: text.removeSuffix(" view").takeIf { it != text })
        ?.takeIf { it.firstOrNull()?.isDigit() == true }

/** YouTube's short figure for a whole one: cut off, not rounded. */
internal fun short(count: Long): String {
    val (unit, letter) =
        when {
            count < 1_000 -> return "$count"
            count < 1_000_000 -> 1_000L to "K"
            count < 1_000_000_000 -> 1_000_000L to "M"
            else -> 1_000_000_000L to "B"
        }
    val tenth = count % unit * 10 / unit
    return "${count / unit}" + (if (count / unit < 10 && tenth > 0) ".$tenth" else "") + letter
}

/** The episodes of a feed that have been watched, without their titles. */
internal fun feedIn(feed: String): List<Plays> =
    feed.split("<entry>").drop(1).mapNotNull { entry ->
        val id = entry.substringAfter("<yt:videoId>", "").substringBefore("</yt:videoId>", "")
        val views = entry.substringAfter("<media:statistics views=\"", "").substringBefore('"', "").toLongOrNull() ?: 0
        if (id.isEmpty() || views <= 0) null else Plays(id, "", short(views))
    }

internal fun linesIn(queue: JsonElement): List<Line> =
    queue["queueDatas"].all().mapNotNull {
        val content = it["content"]
        val row =
            content["playlistPanelVideoRenderer"]
                ?: content["playlistPanelVideoWrapperRenderer"]["primaryRenderer"]["playlistPanelVideoRenderer"]
        val runs = row["longBylineText"]["runs"].all()
        val id = row["videoId"].text ?: return@mapNotNull null
        Line(
            id,
            // What links somewhere is a name, whatever it says.
            runs.filter { run -> run["navigationEndpoint"] == null }.firstNotNullOfOrNull { run -> run["text"].text?.let(::figure) },
            runs.firstNotNullOfOrNull { run -> run["navigationEndpoint"]["browseEndpoint"]["browseId"].text?.takeIf(::isPage) },
        )
    }

internal fun isPage(id: String) = id.startsWith("MPRE") || isPodcast(id)

internal fun isPodcast(id: String) = id.startsWith("MPSP")

internal fun playsIn(album: JsonElement): List<Plays> =
    rowsIn(album).mapNotNull { row ->
        val columns = row["flexColumns"]
        val runs = { at: Int -> (columns[at]["musicResponsiveListItemFlexColumnRenderer"]["text"]["runs"] as? JsonArray).orEmpty() }
        val said = { at: Int -> runs(at).joinToString("") { it["text"].text.orEmpty() }.trim() }
        // What links somewhere is an album's name, what has a colon a length.
        val count = said(2).takeIf { it.firstOrNull()?.isDigit() == true && ':' !in it && runs(2).none { run -> run["navigationEndpoint"] != null } }
        val id = row["playlistItemData"]["videoId"].text ?: runs(0).firstNotNullOfOrNull { it["navigationEndpoint"]["watchEndpoint"]["videoId"].text }
        if (count == null || id == null) null else Plays(id, said(0), count.substringBeforeLast(' '))
    }

private fun rowsIn(all: JsonElement): List<JsonElement> =
    when (all) {
        is JsonObject -> all["musicResponsiveListItemRenderer"]?.let { listOf(it) } ?: all.values.flatMap(::rowsIn)
        is JsonArray -> all.flatMap(::rowsIn)
        else -> emptyList()
    }

internal fun listedIn(list: JsonElement): Listed {
    val plays = mutableListOf<Plays>()
    var more: String? = null

    fun read(all: JsonElement) {
        when (all) {
            is JsonArray -> all.forEach(::read)
            is JsonObject -> {
                val row = all["lockupViewModel"]
                val token = all["continuationCommand"]["token"].text
                when {
                    row != null -> episodeIn(row)?.let(plays::add)
                    // The list's own comes first, then one for what YouTube suggests under it.
                    token != null -> more = more ?: token
                    else -> all.values.forEach(::read)
                }
            }
            else -> Unit
        }
    }
    read(list)
    return Listed(plays, more)
}

private fun episodeIn(row: JsonElement): Plays? {
    val about = row["metadata"]["lockupMetadataViewModel"]
    val parts = about["metadata"]["contentMetadataViewModel"]["metadataRows"].all().flatMap { it["metadataParts"].all() }
    return Plays(
        row["contentId"].text ?: return null,
        about["title"]["content"].text.orEmpty(),
        parts.firstNotNullOfOrNull { part -> part["text"]["content"].text?.let(::figure) } ?: return null,
    )
}

/** The same track, or the one of its name, since a playlist can hold another version of it. */
internal fun List<Plays>.of(
    id: String,
    title: String,
): String? = (firstOrNull { it.id == id } ?: firstOrNull { title.isNotBlank() && it.title.trim().equals(title.trim(), ignoreCase = true) })?.count
