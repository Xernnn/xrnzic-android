package com.simohypers.limusic.media3.extension

import android.os.Bundle
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.CommandButton
import androidx.media3.session.SessionCommand
import com.simohypers.limusic.common.MEDIA_CUSTOM_COMMAND
import com.simohypers.limusic.domain.data.player.GenericCommandButton

/** The notification's seconds back and forward, with the number on them where Media3 draws one. */
@OptIn(UnstableApi::class)
internal fun skipButton(skip: GenericCommandButton.Skip): CommandButton {
    val icon =
        when (skip.secs) {
            5 -> if (skip.back) CommandButton.ICON_SKIP_BACK_5 else CommandButton.ICON_SKIP_FORWARD_5
            10 -> if (skip.back) CommandButton.ICON_SKIP_BACK_10 else CommandButton.ICON_SKIP_FORWARD_10
            15 -> if (skip.back) CommandButton.ICON_SKIP_BACK_15 else CommandButton.ICON_SKIP_FORWARD_15
            30 -> if (skip.back) CommandButton.ICON_SKIP_BACK_30 else CommandButton.ICON_SKIP_FORWARD_30
            else -> if (skip.back) CommandButton.ICON_SKIP_BACK else CommandButton.ICON_SKIP_FORWARD
        }
    return CommandButton
        .Builder(icon)
        .setDisplayName(if (skip.back) "-${skip.secs}" else "+${skip.secs}")
        .setSessionCommand(SessionCommand(if (skip.back) MEDIA_CUSTOM_COMMAND.SKIP_BACK else MEDIA_CUSTOM_COMMAND.SKIP_FORWARD, Bundle()))
        .build()
}
