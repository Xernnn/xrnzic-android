package com.simohypers.limusic.data.dataStore

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import com.simohypers.limusic.domain.manager.DataStoreManager.Values.FALSE
import com.simohypers.limusic.domain.manager.DataStoreManager.Values.TRUE
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals

class XrnzicDefaultsTest {
    private class Memory : DataStore<Preferences> {
        override val data = MutableStateFlow(emptyPreferences())

        override suspend fun updateData(transform: suspend (t: Preferences) -> Preferences): Preferences = transform(data.value).also { data.value = it }
    }

    @Test
    fun aFreshInstallLevelsVolumeRemembersTheQueueAndSendsNoHistory() =
        runBlocking {
            val store = DataStoreManagerImpl(Memory())
            assertEquals(TRUE, store.normalizeVolume.first())
            assertEquals(TRUE, store.saveRecentSongAndQueue.first())
            assertEquals(FALSE, store.sendBackToGoogle.first())
        }

    @Test
    fun aSettingAlreadySwitchedOffStaysOff() =
        runBlocking {
            val store = DataStoreManagerImpl(Memory())
            store.setNormalizeVolume(false)
            store.setSaveRecentSongAndQueue(false)
            assertEquals(FALSE, store.normalizeVolume.first())
            assertEquals(FALSE, store.saveRecentSongAndQueue.first())
        }
}
