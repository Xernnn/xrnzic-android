package com.simohypers.limusic.ui.screen.player.listening

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.simohypers.limusic.domain.listening.Listening
import limusic.composeapp.generated.resources.Res
import limusic.composeapp.generated.resources.skip_seconds
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject

/** The ring of Limusic's Replay5, without its figure: Material draws 5, 10 and 30 only. */
private const val RING =
    "M8.49,21.29Q6.85,20.58 5.64,19.36T3.71,16.51T3,13Q3,12.58 3.29,12.29T4,12t0.71,0.29T5,13" +
        "q0,2.92 2.04,4.96T12,20t4.96,-2.04Q19,15.93 19,13Q19,10.07 16.96,8.04T12,6H11.85L12.7,6.85" +
        "q0.3,0.3 0.29,0.7T12.7,8.25q-0.3,0.3 -0.71,0.31Q11.58,8.57 11.28,8.27L8.7,5.7Q8.4,5.4 8.4,5T8.7,4.3" +
        "L11.28,1.72q0.3,-0.3 0.71,-0.29T12.7,1.75q0.28,0.3 0.29,0.7T12.7,3.15L11.85,4H12q1.88,0 3.51,0.71" +
        "q1.64,0.71 2.85,1.93t1.93,2.85T21,13t-0.71,3.51t-1.93,2.85t-2.85,1.93T12,22T8.49,21.29z"

private const val HIGH = 5.2f
private const val GAP = 1.5f

/** The figures the lengths are made of, as lines: how wide, and the way of the pen. */
private val figures =
    mapOf(
        '0' to (2.8f to "M0,1.4C0,0.6 0.6,0 1.4,0C2.2,0 2.8,0.6 2.8,1.4V3.8C2.8,4.6 2.2,5.2 1.4,5.2C0.6,5.2 0,4.6 0,3.8Z"),
        '1' to (1.3f to "M0,0.9L1.3,0V5.2"),
        '3' to (2.8f to "M0.1,0H2.6L1.3,2C2.3,2 2.8,2.8 2.8,3.6C2.8,4.5 2.2,5.2 1.35,5.2C0.7,5.2 0.2,4.9 0,4.4"),
        '5' to (2.8f to "M2.5,0H0.4L0.2,2.4C0.5,2.1 0.9,1.9 1.4,1.9C2.2,1.9 2.8,2.6 2.8,3.5C2.8,4.5 2.2,5.2 1.35,5.2C0.7,5.2 0.2,4.9 0,4.4"),
        '6' to (2.8f to "M2.2,0C0.9,0.7 0,2 0,3.7C0,4.6 0.6,5.2 1.4,5.2C2.2,5.2 2.8,4.6 2.8,3.7C2.8,2.8 2.2,2.2 1.4,2.2C0.7,2.2 0.1,2.6 0,3.3"),
    )

private val icons = mutableMapOf<Pair<Boolean, Int>, ImageVector>()

/** An arrow round [secs], counterclockwise for [back]. */
fun skipIcon(
    back: Boolean,
    secs: Int,
): ImageVector =
    icons.getOrPut(back to secs) {
        ImageVector
            .Builder(name = "Skip$secs", defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f)
            .apply {
                addGroup(scaleX = if (back) 1f else -1f, pivotX = 12f)
                addPath(addPathNodes(RING), fill = SolidColor(Color.Black))
                clearGroup()
                val drawn = secs.toString().mapNotNull(figures::get)
                var x = 12f - (drawn.sumOf { it.first.toDouble() }.toFloat() + GAP * (drawn.size - 1)) / 2
                drawn.forEach { (width, pen) ->
                    addGroup(translationX = x, translationY = 13f - HIGH / 2)
                    addPath(
                        addPathNodes(pen),
                        stroke = SolidColor(Color.Black),
                        strokeLineWidth = 1.3f,
                        strokeLineCap = StrokeCap.Round,
                        strokeLineJoin = StrokeJoin.Round,
                    )
                    clearGroup()
                    x += width + GAP
                }
            }.build()
    }

/** With the seconds a press goes. */
@Composable
fun skipIcon(back: Boolean): ImageVector {
    val listening: Listening = koinInject()
    val skips by listening.skips.collectAsStateWithLifecycle()
    return skipIcon(back, skips.of(back))
}

/** "15 s" */
@Composable
fun skipText(back: Boolean): String {
    val listening: Listening = koinInject()
    val skips by listening.skips.collectAsStateWithLifecycle()
    return stringResource(Res.string.skip_seconds, skips.of(back))
}
