package com.simohypers.limusic.data.dataStore

import com.simohypers.limusic.domain.manager.DataStoreManager.Values.TRUE

// Where xrnzic starts a setting nobody has touched differently from Limusic. One already set, either
// way, is stored and stays as it is. Sending plays to YouTube's history stays off, as in Limusic.
internal const val XRNZIC_NORMALIZE_VOLUME = TRUE
internal const val XRNZIC_SAVE_RECENT_SONG = TRUE
