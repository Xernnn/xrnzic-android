package com.simohypers.limusic.expect.ui

import android.Manifest
import android.annotation.SuppressLint
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.SystemClock
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import com.simohypers.limusic.domain.recognising.HEARD_RATE
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn

// The page asks for the permission before it collects.
@SuppressLint("MissingPermission")
actual fun microphone(): Flow<ShortArray> =
    flow {
        val least = AudioRecord.getMinBufferSize(HEARD_RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        val record =
            AudioRecord(
                // Without the clean-up a phone call gets, which takes music for noise.
                MediaRecorder.AudioSource.VOICE_RECOGNITION,
                HEARD_RATE,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                maxOf(least, HEARD_RATE * 2),
            )
        try {
            check(record.state == AudioRecord.STATE_INITIALIZED) { "no microphone" }
            record.startRecording()
            val chunk = ShortArray(HEARD_RATE / 10)
            while (true) {
                currentCoroutineContext().ensureActive()
                val read = record.read(chunk, 0, chunk.size)
                check(read >= 0) { "microphone stopped: $read" }
                emit(chunk.copyOf(read))
            }
        } finally {
            record.release()
        }
    }.flowOn(Dispatchers.IO)

@Composable
actual fun rememberMicrophonePermission(): MicrophonePermission {
    val context = LocalContext.current
    val waiting = remember { Waiting() }
    val launcher =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { allowed ->
            if (allowed) {
                waiting.onAllowed()
            } else {
                waiting.onDenied()
                // Refused for good, Android answers without asking: its settings are the way back.
                if (SystemClock.elapsedRealtime() - waiting.since < 300) {
                    context.startActivity(
                        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, "package:${context.packageName}".toUri()).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                    )
                }
            }
        }
    return remember(context, launcher) {
        object : MicrophonePermission {
            override fun ask(
                onAllowed: () -> Unit,
                onDenied: () -> Unit,
            ) {
                if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) return onAllowed()
                waiting.onAllowed = onAllowed
                waiting.onDenied = onDenied
                waiting.since = SystemClock.elapsedRealtime()
                launcher.launch(Manifest.permission.RECORD_AUDIO)
            }
        }
    }
}

private class Waiting {
    var onAllowed: () -> Unit = {}
    var onDenied: () -> Unit = {}
    var since = 0L
}
