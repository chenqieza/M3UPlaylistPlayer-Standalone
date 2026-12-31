package com.m3u.standalone

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

class PlaylistStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun load(): List<PlaylistConfig> {
        val raw = prefs.getString(KEY_PLAYLISTS, "[]") ?: "[]"
        return runCatching {
            val json = JSONArray(raw)
            buildList {
                for (index in 0 until json.length()) {
                    val item = json.optJSONObject(index) ?: continue
                    val url = item.optString("url").trim()
                    val name = item.optString("name").trim()
                    if (url.isBlank() || name.isBlank()) continue
                    add(
                        PlaylistConfig(
                            id = item.optString("id").ifBlank { UUID.randomUUID().toString() },
                            name = name,
                            url = url,
                            epgUrl = item.optString("epgUrl"),
                            enabled = item.optBoolean("enabled", true),
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    fun save(items: List<PlaylistConfig>) {
        val json = JSONArray()
        items.forEach { item ->
            json.put(
                JSONObject()
                    .put("id", item.id)
                    .put("name", item.name)
                    .put("url", item.url)
                    .put("epgUrl", item.epgUrl)
                    .put("enabled", item.enabled)
            )
        }
        prefs.edit().putString(KEY_PLAYLISTS, json.toString()).apply()
    }

    fun saveGroupCache(playlistId: String, groups: List<String>) {
        val key = "groups_${playlistId.hashCode()}"
        prefs.edit().putString(key, JSONArray(groups).toString()).apply()
    }

    fun loadGroupCache(playlistId: String): List<String> {
        val raw = prefs.getString("groups_${playlistId.hashCode()}", "[]") ?: "[]"
        return runCatching {
            val json = JSONArray(raw)
            (0 until json.length()).mapNotNull { json.optString(it).takeIf(String::isNotBlank) }
        }.getOrDefault(emptyList())
    }

    companion object {
        private const val PREFS_NAME = "m3u_standalone_settings"
        private const val KEY_PLAYLISTS = "saved_playlists_list"
    }
}
