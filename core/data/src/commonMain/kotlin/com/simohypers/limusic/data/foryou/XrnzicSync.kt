package com.simohypers.limusic.data.foryou

import com.simohypers.limusic.domain.foryou.ForYouRepository
import com.simohypers.limusic.domain.foryou.editShared
import com.simohypers.limusic.domain.foryou.sharedSettings
import com.simohypers.limusic.domain.manager.DataStoreManager
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.serialization.json.JsonObject
import kotlin.time.Clock
import kotlin.time.ExperimentalTime

/** xrnzic's part of LinkSync: what is picked, hidden and skipped, and the day's mixes. */
@OptIn(ExperimentalTime::class, FlowPreview::class)
internal class XrnzicSync(
    private val store: DataStoreManager,
    private val forYou: ForYouRepository,
    private val account: AccountMark,
) {
    /** Per device, when the mixes it is known to have were made. */
    private val has = MutableStateFlow<Map<String, Long>>(emptyMap())

    /** Something other devices should hear of. Also after what one of them sent: its answer ends there, for it brings nothing new. */
    val changes: Flow<Unit> =
        combine(store.sharedSettings(), forYou.made) { settings, made -> settings to made }
            .distinctUntilChanged()
            .drop(1)
            .debounce(2000)
            .map { }

    /** What to send [to]; [all] of it after a hello, else without mixes it already has. */
    suspend fun message(
        to: String,
        all: Boolean,
    ): JsonObject? {
        val made = forYou.made.value?.takeIf { all || it.madeAt != has.value[to] }
        val message = store.sharedSettings().first().toWire(made, if (made == null) null else account.now())
        if (made != null && message?.containsKey("mixes") == true) has.update { it + (to to made.madeAt) }
        return message
    }

    suspend fun receive(
        from: String,
        message: JsonObject,
    ) {
        // The picks first: mixes are kept under the ones they were made from.
        store.editShared { it.with(message, now()) }
        if ("mixes" !in message) return
        val theirs = mixesFrom(message, account.now(), now()) ?: return
        has.update { it + (from to theirs.madeAt) }
        forYou.receive(theirs)
    }

    private fun now() = Clock.System.now().toEpochMilliseconds()
}
