package com.m3u.standalone

import android.content.Context
import com.lagradost.cloudstream3.plugins.CloudstreamPlugin
import com.lagradost.cloudstream3.plugins.Plugin

@CloudstreamPlugin
class M3uPlaylistPlayerPlugin : Plugin() {
    override fun load(context: Context) {
        val appContext = context.applicationContext
        val store = PlaylistStore(appContext)
        store.load().filter { it.enabled }.forEach { playlist ->
            registerMainAPI(M3uPlaylistProvider(playlist, store))
        }
        openSettings = { settingsContext ->
            PlaylistSettings.show(settingsContext, store)
        }
    }
}
