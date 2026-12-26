package com.simohypers.limusic.ui.navigation.destination.foryou

import kotlinx.serialization.Serializable

@Serializable
data class MixDestination(
    val id: String,
)

@Serializable
data object ForYouSettingsDestination

@Serializable
data object HidingSettingsDestination

@Serializable
data object HiddenPlaylistsDestination

@Serializable
data object RecogniseDestination
