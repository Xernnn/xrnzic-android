package com.simohypers.limusic.ui.screen.foryou

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.simohypers.limusic.domain.foryou.Hiding
import com.simohypers.limusic.domain.foryou.LIKED_MUSIC
import com.simohypers.limusic.domain.foryou.editHiding
import com.simohypers.limusic.domain.manager.DataStoreManager
import com.simohypers.limusic.ui.component.EndOfPage
import com.simohypers.limusic.ui.component.SettingGroup
import com.simohypers.limusic.ui.component.SettingItem
import com.simohypers.limusic.ui.icon.LimusicIcons
import com.simohypers.limusic.ui.icon.QueueMusic
import com.simohypers.limusic.ui.icon.Star
import com.simohypers.limusic.ui.navigation.destination.foryou.ForYouSettingsDestination
import com.simohypers.limusic.ui.navigation.destination.foryou.HiddenPlaylistsDestination
import com.simohypers.limusic.ui.navigation.destination.foryou.HidingSettingsDestination
import com.simohypers.limusic.ui.screen.home.SettingTopBar
import com.simohypers.limusic.viewModel.ForYouViewModel
import kotlinx.coroutines.launch
import limusic.composeapp.generated.resources.Res
import limusic.composeapp.generated.resources.all_playlists
import limusic.composeapp.generated.resources.automatic_playlists
import limusic.composeapp.generated.resources.for_you
import limusic.composeapp.generated.resources.hidden_playlists
import limusic.composeapp.generated.resources.hide_playlists
import limusic.composeapp.generated.resources.learns_from
import limusic.composeapp.generated.resources.liked_music
import limusic.composeapp.generated.resources.playlist_list
import limusic.composeapp.generated.resources.show
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinViewModel

/** xrnzic's rows on the first page of Settings. */
@Composable
fun ForYouSettingsRows(navController: NavController) {
    SettingItem(
        title = stringResource(Res.string.for_you),
        leading = { Icon(LimusicIcons.Star, contentDescription = null) },
        navigates = true,
        onClick = { navController.navigate(ForYouSettingsDestination) },
    )
    SettingItem(
        title = stringResource(Res.string.hide_playlists),
        leading = { Icon(LimusicIcons.QueueMusic, contentDescription = null) },
        navigates = true,
        onClick = { navController.navigate(HidingSettingsDestination) },
    )
}

/** The playlists For you learns from: all of them, or the ones switched on. */
@Composable
fun ForYouSettingsScreen(
    innerPadding: PaddingValues,
    navController: NavController,
    viewModel: ForYouViewModel = koinViewModel(),
) {
    LaunchedEffect(Unit) { viewModel.loadLibrary() }
    val library by viewModel.library.collectAsStateWithLifecycle()
    val picked by viewModel.picked.collectAsStateWithLifecycle()
    Page(stringResource(Res.string.for_you), innerPadding, navController) {
        val lists = library ?: return@Page
        SettingGroup(title = stringResource(Res.string.learns_from)) {
            val all = lists.none { it.id in picked }
            SwitchRow(stringResource(Res.string.all_playlists), all) { on -> if (on) viewModel.pickAll() }
            lists.forEach { list ->
                SwitchRow(if (list.id == LIKED_MUSIC) stringResource(Res.string.liked_music) else list.title, list.id in picked) { on ->
                    viewModel.pick(list.id, on)
                }
            }
        }
    }
}

@Composable
fun HidingSettingsScreen(
    innerPadding: PaddingValues,
    navController: NavController,
) {
    val store: DataStoreManager = koinInject()
    val scope = rememberCoroutineScope()
    val hiding = hiding()

    fun edit(change: (Hiding) -> Hiding) {
        scope.launch { store.editHiding(change) }
    }
    Page(stringResource(Res.string.hide_playlists), innerPadding, navController) {
        SettingGroup(title = null) {
            SwitchRow(stringResource(Res.string.automatic_playlists), hiding.automatic) { on -> edit { it.copy(automatic = on) } }
            SwitchRow(stringResource(Res.string.liked_music), hiding.liked) { on -> edit { it.copy(liked = on) } }
            SwitchRow(stringResource(Res.string.playlist_list), hiding.lists) { on -> edit { it.copy(lists = on) } }
        }
        SettingGroup(title = null) {
            SettingItem(
                title = stringResource(Res.string.hidden_playlists),
                value = hiding.playlists.size.toString(),
                navigates = true,
                onClick = { navController.navigate(HiddenPlaylistsDestination) },
            )
        }
    }
}

@Composable
fun HiddenPlaylistsScreen(
    innerPadding: PaddingValues,
    navController: NavController,
) {
    val store: DataStoreManager = koinInject()
    val scope = rememberCoroutineScope()
    val hidden = hiding().playlists
    Page(stringResource(Res.string.hidden_playlists), innerPadding, navController) {
        if (hidden.isNotEmpty()) {
            SettingGroup(title = null) {
                hidden.forEach { playlist ->
                    SettingItem(
                        title = playlist.title,
                        otherView = {
                            TextButton(onClick = { scope.launch { store.editHiding { it.with(playlist, false) } } }) {
                                Text(stringResource(Res.string.show))
                            }
                        },
                    )
                }
            }
        }
    }
}

/** The whole row switches, not only the switch at its end. */
@Composable
private fun SwitchRow(
    title: String,
    on: Boolean,
    change: (Boolean) -> Unit,
) = SettingItem(title = title, switch = on to change, onClick = { change(!on) })

@Composable
private fun Page(
    title: String,
    innerPadding: PaddingValues,
    navController: NavController,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        Modifier
            .fillMaxSize()
            .padding(top = innerPadding.calculateTopPadding())
            .verticalScroll(rememberScrollState()),
    ) {
        SettingTopBar(title = title, onBack = { navController.navigateUp() }, windowInsets = WindowInsets(0))
        Column(Modifier.padding(horizontal = 16.dp), content = content)
        EndOfPage()
    }
}
