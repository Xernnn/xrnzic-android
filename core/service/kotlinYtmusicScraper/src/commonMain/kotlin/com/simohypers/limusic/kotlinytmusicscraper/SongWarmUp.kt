package com.simohypers.limusic.kotlinytmusicscraper

import com.simohypers.limusic.common.AppVisible
import com.simohypers.limusic.kotlinytmusicscraper.cipher.FaradayCipherEngine
import com.simohypers.limusic.kotlinytmusicscraper.extractor.WebPoTokens
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlin.time.Duration.Companion.seconds

/** Shaped like a video id; minting for it is local and only proves that BotGuard runs. */
private const val NO_SONG = "AAAAAAAAAAA"

/** Leaves the main thread, where BotGuard's WebView is made, to the first screen. */
private val FIRST_SCREEN = 2.seconds

/**
 * Has the player, its solver and BotGuard ready before the first song asks for them. Waits for a
 * screen, so a process started for a widget or a background job fetches nothing.
 */
internal fun CoroutineScope.warmUpForSongs(ytMusic: Ytmusic): Job =
    launch {
        AppVisible.state.first { it }
        buildSolver(ytMusic.cipher) { ytMusic.cipher.playerInfo() }
        delay(FIRST_SCREEN)
        timed("warm-up PoToken") { ytMusic.webPoTokens(NO_SONG) }
    }

/**
 * What a `/player` request needs: the player and the tokens, asked for together. The solver its
 * answer will need is built meanwhile, in [scope].
 */
internal suspend fun Ytmusic.readyForPlayer(
    videoId: String,
    scope: CoroutineScope,
): Pair<FaradayCipherEngine.PlayerInfo?, WebPoTokens?> =
    coroutineScope {
        val tokens = async { timed("PoToken") { webPoTokens(videoId) } }
        val info = timed("player info") { cipher.playerInfo() }
        scope.buildSolver(cipher) { info }
        info to tokens.await()
    }

/** A failure is left for the song's own deciphering, which meets it again and is allowed to fail. */
private fun CoroutineScope.buildSolver(
    cipher: FaradayCipherEngine,
    player: suspend () -> FaradayCipherEngine.PlayerInfo?,
) = launch {
    try {
        player()?.let { cipher.prepare(it.playerId) }
    } catch (e: CancellationException) {
        throw e
    } catch (_: Throwable) {
    }
}
