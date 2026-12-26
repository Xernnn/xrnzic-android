package com.simohypers.limusic.expect.ui

import androidx.compose.runtime.Composable
import kotlinx.coroutines.flow.Flow

/** What the microphone hears, mono at 16 kHz, for as long as it is collected. */
expect fun microphone(): Flow<ShortArray>

interface MicrophonePermission {
    /** Runs [onAllowed] at once when allowed, else after Android has asked; [onDenied] when it may not. */
    fun ask(
        onAllowed: () -> Unit,
        onDenied: () -> Unit,
    )
}

@Composable
expect fun rememberMicrophonePermission(): MicrophonePermission
