package com.simohypers.limusic.kotlinytmusicscraper.cipher

import okio.ByteString.Companion.encodeUtf8
import okio.FileSystem
import okio.Path
import okio.SYSTEM
import kotlin.concurrent.Volatile

/**
 * What a new process would otherwise fetch before its first song: the player script and the player
 * tables with their ETags, in [dir]. Every file starts with the SHA-256 of the rest, so one that is
 * cut short or damaged reads as missing and is fetched again. Nothing here throws: a phone that is
 * full plays as if nothing had been saved.
 */
class SavedPlayer(
    private val dir: Path,
) {
    private val files = FileSystem.SYSTEM

    internal fun script(playerId: String): String? = read(scriptName(playerId))?.takeIf { it.isNotBlank() }

    /** Keeps [code] and drops every other player's script. */
    internal fun saveScript(
        playerId: String,
        code: String,
    ) {
        dropScripts(except = scriptName(playerId))
        write(scriptName(playerId), code)
    }

    internal fun dropScripts(except: String? = null) {
        files.listOrNull(dir).orEmpty().filter { it.name.startsWith(SCRIPT) && it.name != except }.forEach {
            runCatching { files.delete(it) }
        }
    }

    internal fun table(url: String): PlayerConfigRepository = SavedTable(url)

    private fun scriptName(playerId: String) = "$SCRIPT$playerId.js"

    private fun read(name: String): String? =
        runCatching {
            val text = files.read(dir / name) { readUtf8() }
            text.substringAfter('\n').takeIf { it.encodeUtf8().sha256().hex() == text.substringBefore('\n') }
        }.getOrNull()

    private fun write(
        name: String,
        text: String,
    ) {
        val unfinished = dir / "$name.tmp"
        runCatching {
            files.createDirectories(dir)
            files.write(unfinished) { writeUtf8(text.encodeUtf8().sha256().hex() + "\n" + text) }
            files.atomicMove(unfinished, dir / name)
        }.onFailure { runCatching { files.delete(unfinished) } }
    }

    /** A table on disk as its time, its ETag and the JSON, a line each. */
    private inner class SavedTable(
        private val url: String,
    ) : PlayerConfigRepository {
        private val name = "player_table_${url.encodeUtf8().sha256().hex().take(12)}.txt"

        @Volatile
        private var loaded: Table? = null

        private var table: Table
            get() =
                loaded ?: (
                    read(name)?.split('\n', limit = 3)?.takeIf { it.size == 3 }?.let { (at, etag, json) ->
                        // A table that no longer parses would be answered with 304 for good.
                        Table(at.toLongOrNull() ?: 0L, etag, json)
                            .takeIf { RemotePlayerConfigParser.parse(json) is RemotePlayerConfigParser.ParseResult.Success }
                    } ?: Table()
                ).also { loaded = it }
            set(value) {
                loaded = value
            }

        private fun save() = write(name, table.let { "${it.atMs}\n${it.etag}\n${it.json}" })

        override val enabled = true
        override val sourceUrl = url
        override val defaultSourceUrl = url

        // The old ETag goes with the old JSON. The time, always set next, is what saves it.
        override var cachedJson: String
            get() = table.json
            set(value) {
                table = Table(table.atMs, "", value)
            }
        override var cachedAtMs: Long
            get() = table.atMs
            set(value) {
                table = Table(value, table.etag, table.json)
                save()
            }
        override var cachedSourceUrl: String
            get() = if (table.json.isEmpty()) "" else url
            set(_) {}
        override var cachedEtag: String
            get() = table.etag
            set(value) {
                if (value == table.etag) return
                table = Table(table.atMs, value, table.json)
                save()
            }
    }

    private class Table(
        val atMs: Long = 0L,
        val etag: String = "",
        val json: String = "",
    )

    private companion object {
        const val SCRIPT = "player_script_"
    }
}
