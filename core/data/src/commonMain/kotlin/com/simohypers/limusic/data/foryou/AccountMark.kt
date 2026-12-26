package com.simohypers.limusic.data.foryou

import com.simohypers.limusic.data.db.datasource.LocalDataSource
import com.simohypers.limusic.domain.manager.DataStoreManager
import com.simohypers.limusic.kotlinytmusicscraper.YouTube
import com.simohypers.limusic.logger.Logger
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import okio.ByteString.Companion.encodeUtf8

/** The first 16 hex digits of a channel id's SHA-256: enough to tell two accounts apart, and no more is sent. */
internal fun accountMark(channelId: String): String =
    channelId
        .encodeUtf8()
        .sha256()
        .hex()
        .take(16)

/** Which account is signed in, as linked devices compare it. YouTube is asked once per account. */
internal class AccountMark(
    private val store: DataStoreManager,
    private val local: LocalDataSource,
    private val youTube: YouTube,
) {
    private val asking = Mutex()

    /** Empty signed out; null while YouTube has not said which channel it is. */
    suspend fun now(): String? =
        asking.withLock {
            if (store.loggedIn.first() != DataStoreManager.TRUE) return@withLock ""
            val account = local.getUsedGoogleAccount() ?: return@withLock null
            val key = accountMark("${account.email} ${account.pageId}")
            store
                .getString(KEY)
                .first()
                ?.split(' ')
                ?.takeIf { it.size == 2 && it[0] == key }
                ?.let { return@withLock it[1] }
            val channel = youTube.channelId().onFailure { Logger.w(TAG, "channel not known: ${it.message}") }.getOrNull() ?: return@withLock null
            // Another account was picked while YouTube answered: whose answer it is can't be told.
            if (local.getUsedGoogleAccount()?.let { accountMark("${it.email} ${it.pageId}") } != key) return@withLock null
            accountMark(channel).also { store.putString(KEY, "$key $it") }
        }

    private companion object {
        const val TAG = "ForYou"
        const val KEY = "xrnzic_account"
    }
}
