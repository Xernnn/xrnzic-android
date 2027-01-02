package com.simohypers.limusic.media3.twins

import android.content.Context
import androidx.core.net.toUri
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSourceException
import androidx.media3.datasource.DataSpec
import com.arthenica.ffmpegkit.FFmpegKit
import com.arthenica.ffmpegkit.ReturnCode
import com.simohypers.limusic.domain.data.player.PlaybackRefusals
import com.simohypers.limusic.domain.twins.SOUND_RATE
import com.simohypers.limusic.domain.twins.Sound
import com.simohypers.limusic.domain.twins.TrackSound
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import java.nio.ByteOrder
import java.nio.ShortBuffer
import java.nio.channels.FileChannel

/**
 * A track read the way the player reads it, through its caches and with its stream lookup, and made into
 * one channel. [tracks] hands out a piece at a time, as it does to the player.
 */
@UnstableApi
internal class PlayerSound(
    context: Context,
    private val tracks: DataSource.Factory,
) : TrackSound {
    private val work = context.cacheDir.resolve("twins")

    override suspend fun <T : Any> of(
        videoId: String,
        seconds: Int,
        hear: (Sound) -> T,
    ): T? =
        withContext(Dispatchers.IO) {
            PlaybackRefusals.blocked.value?.let { throw IOException("pushed back: $it") }
            work.deleteRecursively()
            work.mkdirs()
            try {
                val track = work.resolve("track")
                fetch(videoId, tracks.createDataSource(), track) { isActive }
                val plain = work.resolve("sound")
                decode(track, plain, seconds)
                ensureActive()
                val size = (plain.length() / 2).toInt()
                if (size >= seconds * SOUND_RATE) null else RandomAccessFile(plain, "r").use { hear(Mapped(it.channel)) }
            } finally {
                work.deleteRecursively()
            }
        }

    private fun decode(
        from: File,
        to: File,
        seconds: Int,
    ) {
        val args =
            arrayOf("-y", "-i", from.path, "-map", "0:a:0", "-t", "$seconds", "-ac", "1", "-ar", "$SOUND_RATE", "-f", "s16le", to.path)
        val session = FFmpegKit.executeWithArguments(args)
        if (!ReturnCode.isSuccess(session.returnCode)) throw IOException("ffmpeg: ${session.output?.takeLast(400)}")
    }
}

/** All of a track into a file, piece by piece: each piece says how long it may be, and the last one is shorter. */
@UnstableApi
internal fun fetch(
    videoId: String,
    source: DataSource,
    into: File,
    goOn: () -> Boolean = { true },
) {
    val buffer = ByteArray(64 * 1024)
    into.outputStream().use { out ->
        var at = 0L
        while (goOn()) {
            val spec = DataSpec.Builder().setUri(videoId.toUri()).setKey(videoId).setPosition(at).build()
            var got = 0L
            val asked =
                try {
                    val asked = source.open(spec)
                    while (goOn()) {
                        val n = source.read(buffer, 0, buffer.size)
                        if (n == C.RESULT_END_OF_INPUT) break
                        out.write(buffer, 0, n)
                        got += n
                    }
                    asked
                } catch (e: IOException) {
                    // The track ended just where a piece did.
                    if (at > 0 && got == 0L && DataSourceException.isCausedByPositionOutOfRange(e)) return
                    throw e
                } finally {
                    source.close()
                }
            at += got
            if (got == 0L || got < asked || asked == C.LENGTH_UNSET.toLong()) break
        }
        if (at == 0L) throw IOException("$videoId: nothing to hear")
    }
}

private class Mapped(
    channel: FileChannel,
) : Sound {
    private val samples: ShortBuffer = channel.map(FileChannel.MapMode.READ_ONLY, 0, channel.size()).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
    override val size = samples.limit()

    override fun get(i: Int) = samples[i] / 32768f
}
