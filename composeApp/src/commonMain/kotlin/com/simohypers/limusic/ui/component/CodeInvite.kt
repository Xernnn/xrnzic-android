package com.simohypers.limusic.ui.component

/**
 * The invite once the code's field holds [text]. The field shows only the code of a pasted
 * `CODE@host` and reports itself again when its cursor moves or the keyboard looks at it: the same
 * code then is no change, and the host stays.
 */
internal fun inviteAfter(
    invite: String,
    text: String,
    length: Int,
): String =
    when {
        '@' in text -> text.trim()
        codeOf(text, length) == codeOf(invite, length) -> invite
        else -> codeOf(text, length)
    }
