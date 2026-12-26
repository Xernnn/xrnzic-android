package com.simohypers.limusic.ui.navigation.graph

import androidx.compose.foundation.layout.PaddingValues
import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import androidx.navigation.toRoute
import com.simohypers.limusic.ui.navigation.destination.foryou.ForYouSettingsDestination
import com.simohypers.limusic.ui.navigation.destination.foryou.HiddenPlaylistsDestination
import com.simohypers.limusic.ui.navigation.destination.foryou.HidingSettingsDestination
import com.simohypers.limusic.ui.navigation.destination.foryou.MixDestination
import com.simohypers.limusic.ui.navigation.destination.foryou.RecogniseDestination
import com.simohypers.limusic.ui.screen.foryou.ForYouSettingsScreen
import com.simohypers.limusic.ui.screen.foryou.HiddenPlaylistsScreen
import com.simohypers.limusic.ui.screen.foryou.HidingSettingsScreen
import com.simohypers.limusic.ui.screen.foryou.MixScreen
import com.simohypers.limusic.ui.screen.recognising.RecogniseScreen

fun NavGraphBuilder.forYouGraph(
    innerPadding: PaddingValues,
    navController: NavController,
) {
    composable<MixDestination> { entry -> MixScreen(entry.toRoute<MixDestination>().id, innerPadding, navController) }
    composable<ForYouSettingsDestination> { ForYouSettingsScreen(innerPadding, navController) }
    composable<HidingSettingsDestination> { HidingSettingsScreen(innerPadding, navController) }
    composable<HiddenPlaylistsDestination> { HiddenPlaylistsScreen(innerPadding, navController) }
    composable<RecogniseDestination> { RecogniseScreen(innerPadding, navController) }
}
