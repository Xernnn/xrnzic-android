package com.simohypers.limusic.ui.screen.home

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp
import com.simohypers.limusic.ui.component.SurfaceDarkColors
import com.simohypers.limusic.ui.theme.rounded
import com.simohypers.limusic.ui.theme.typo
import com.simohypers.limusic.viewModel.HomeLayout
import com.simohypers.limusic.viewModel.SECTION_DAYS
import com.simohypers.limusic.viewModel.hides
import com.simohypers.limusic.viewModel.showFor
import limusic.composeapp.generated.resources.Res
import limusic.composeapp.generated.resources.days
import limusic.composeapp.generated.resources.hide_for
import limusic.composeapp.generated.resources.show_for
import limusic.composeapp.generated.resources.until_day
import org.jetbrains.compose.resources.stringResource
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** The day a section goes back to how it was, when it is shown or hidden for some days. */
@Composable
internal fun SectionUntil(
    layout: HomeLayout,
    section: String,
    colors: SurfaceDarkColors,
) {
    val at = layout.until[section] ?: return
    val day = DateTimeFormatter.ofPattern("d MMM", Locale.getDefault()).format(Instant.ofEpochSecond(at).atZone(ZoneId.systemDefault()))
    Text(stringResource(Res.string.until_day, day), style = typo().bodySmall, color = colors.subtitle, maxLines = 1)
}

/** Shows a hidden section for some days, or hides a shown one. */
@Composable
internal fun SectionDays(
    layout: HomeLayout,
    section: String,
    colors: SurfaceDarkColors,
    onChange: ((HomeLayout) -> HomeLayout) -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    val hidden = layout.hides(section)
    val title = stringResource(if (hidden) Res.string.show_for else Res.string.hide_for)
    Box {
        IconButton(onClick = { open = true }, modifier = Modifier.size(40.dp)) {
            Icon(
                Clock,
                contentDescription = title,
                tint = if (section in layout.until) MaterialTheme.colorScheme.primary else colors.subtitle,
                modifier = Modifier.size(18.dp),
            )
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }, shape = rounded(12.dp)) {
            Text(title, style = typo().bodySmall, color = colors.subtitle, modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp))
            SECTION_DAYS.forEach { days ->
                DropdownMenuItem(
                    text = { Text(stringResource(Res.string.days, days)) },
                    onClick = {
                        open = false
                        onChange { it.showFor(section, on = hidden, days, Instant.now().epochSecond) }
                    },
                )
            }
        }
    }
}

/** A plain clock, which Limusic's icons have not. */
private val Clock: ImageVector by lazy {
    ImageVector
        .Builder(name = "Clock", defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f)
        .addPath(
            addPathNodes("M12,2A10,10 0 1,0 12,22A10,10 0 1,0 12,2ZM12,4A8,8 0 1,1 12,20A8,8 0 1,1 12,4ZM11,7V12.4L15.3,15L16.1,13.7L12.5,11.6V7Z"),
            pathFillType = PathFillType.EvenOdd,
            fill = SolidColor(Color.Black),
        ).build()
}
