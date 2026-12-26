package com.simohypers.limusic.ui.screen.foryou

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.simohypers.limusic.ui.component.LimusicLoader
import com.simohypers.limusic.ui.icon.ArrowForwardIos
import com.simohypers.limusic.ui.icon.LimusicIcons
import com.simohypers.limusic.viewModel.ForYouViewModel
import com.simohypers.limusic.viewModel.playlistOf
import limusic.composeapp.generated.resources.Res
import limusic.composeapp.generated.resources.add
import limusic.composeapp.generated.resources.playlist_link
import limusic.composeapp.generated.resources.playlist_link_failed
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

/** A pasted YouTube playlist link: its songs become a playlist on this phone, and [onCopied] gets its id. */
@Composable
fun PlaylistLinkField(onCopied: (Long) -> Unit) {
    val viewModel: ForYouViewModel = koinViewModel()
    var link by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    val id = playlistOf(link)

    fun copy() {
        if (id == null || busy) return
        busy = true
        viewModel.copyPlaylist(id) { copy ->
            busy = false
            failed = copy == null
            copy?.let(onCopied)
        }
    }
    OutlinedTextField(
        value = link,
        onValueChange = {
            link = it
            failed = false
        },
        label = { Text(stringResource(Res.string.playlist_link)) },
        singleLine = true,
        isError = failed,
        supportingText = if (failed) ({ Text(stringResource(Res.string.playlist_link_failed)) }) else null,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions { copy() },
        trailingIcon = {
            when {
                busy -> LimusicLoader(Modifier.size(20.dp))
                id != null -> IconButton(onClick = ::copy) { Icon(LimusicIcons.ArrowForwardIos, stringResource(Res.string.add), Modifier.size(16.dp)) }
            }
        },
        modifier = Modifier.fillMaxWidth(),
    )
}
