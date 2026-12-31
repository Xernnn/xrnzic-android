package com.simohypers.limusic.ui.screen.player.listening

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.simohypers.limusic.domain.listening.Listening
import com.simohypers.limusic.ui.screen.player.content.NowPlayingContentActions
import com.simohypers.limusic.ui.screen.player.content.NowPlayingContentState
import com.simohypers.limusic.ui.theme.typo
import com.simohypers.limusic.viewModel.UIEvent
import kotlinx.coroutines.delay
import org.koin.compose.koinInject
import kotlin.math.abs
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.TimeMark
import kotlin.time.TimeSource

/**
 * Two taps on the left or right third of a cover skip, and each further tap skips again
 * (docs/xrnzic/listening.md). [skip] does it and says how many seconds that was.
 */
@Stable
class CoverSkips(
    private val time: TimeSource = TimeSource.Monotonic,
    private val skip: (back: Boolean) -> Int,
) {
    /** The seconds so far, for the cover to say. Another object each time, so that it is said again. */
    class Said(
        val back: Boolean,
        val secs: Int,
        internal val at: TimeMark,
    )

    var said by mutableStateOf<Said?>(null)
        private set

    /** Two taps at [x] on a cover [width] wide: whether they were for this. */
    fun twoTaps(
        x: Float,
        width: Int,
    ): Boolean {
        val back = side(x, width) ?: return false
        if (goingOn(back) != null) press(back)
        press(back)
        return true
    }

    /** One tap: only while the skipping goes on. */
    fun oneTap(
        x: Float,
        width: Int,
    ): Boolean {
        val back = side(x, width) ?: return false
        if (goingOn(back) == null) return false
        press(back)
        return true
    }

    private fun side(
        x: Float,
        width: Int,
    ): Boolean? =
        when {
            x < width / 3f -> true
            x > width * 2 / 3f -> false
            else -> null
        }

    private fun goingOn(back: Boolean): Said? = said?.takeIf { it.back == back && it.at.elapsedNow() < GOES_ON }

    private fun press(back: Boolean) {
        val before = goingOn(back)?.secs ?: 0
        said = Said(back, before + skip(back), time.markNow())
    }

    private companion object {
        /** A single tap is known to be one only 300 ms after it. */
        val GOES_ON = 1200.milliseconds
    }
}

/** Null where a cover has no skips: then two taps like the song wherever they are. */
@Composable
internal fun rememberCoverSkips(
    state: NowPlayingContentState,
    actions: NowPlayingContentActions,
): CoverSkips? {
    val listening: Listening = koinInject()
    val lengths by listening.skips.collectAsStateWithLifecycle()
    val press by rememberUpdatedState { back: Boolean ->
        actions.onUIEvent(if (back) UIEvent.Backward else UIEvent.Forward)
        lengths.of(back)
    }
    val skips = remember { CoverSkips { press(it) } }
    return skips.takeIf { skipsShown(state) }
}

/** "+15" on the side that was tapped, for a moment. */
@Composable
fun Modifier.saysSkips(skips: CoverSkips): Modifier {
    val measurer = rememberTextMeasurer()
    val style = typo().titleLarge.copy(color = Color.White)
    val shown = remember { Animatable(0f) }
    LaunchedEffect(skips.said) {
        if (skips.said == null) return@LaunchedEffect
        shown.snapTo(1f)
        delay(600)
        shown.animateTo(0f, tween(400))
    }
    return drawWithContent {
        drawContent()
        val said = skips.said
        if (said == null || shown.value == 0f) return@drawWithContent
        val text = measurer.measure((if (said.back) "\u2212" else "+") + abs(said.secs), style)
        val centre = Offset(size.width * if (said.back) 1 / 6f else 5 / 6f, size.height / 2)
        drawCircle(Color.Black, radius = 36.dp.toPx(), center = centre, alpha = 0.45f * shown.value)
        drawText(text, topLeft = centre - Offset(text.size.width / 2f, text.size.height / 2f), alpha = shown.value)
    }
}
