package com.simohypers.limusic.ui.screen.foryou

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.simohypers.limusic.domain.manager.DataStoreManager
import com.simohypers.limusic.domain.skipping.setSkipsParts
import com.simohypers.limusic.domain.skipping.skipsParts
import com.simohypers.limusic.ui.component.SettingItem
import kotlinx.coroutines.launch
import limusic.composeapp.generated.resources.Res
import limusic.composeapp.generated.resources.skip_parts
import limusic.composeapp.generated.resources.skip_parts_credit
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject

/** Its hint is the credit the data's licence asks for. */
@Composable
fun SkipPartsRow() {
    val store: DataStoreManager = koinInject()
    val scope = rememberCoroutineScope()
    val on by remember { store.skipsParts() }.collectAsStateWithLifecycle(true)

    fun set(now: Boolean) {
        scope.launch { store.setSkipsParts(now) }
    }
    SettingItem(
        title = stringResource(Res.string.skip_parts),
        subtitle = stringResource(Res.string.skip_parts_credit),
        switch = on to ::set,
        onClick = { set(!on) },
    )
}
