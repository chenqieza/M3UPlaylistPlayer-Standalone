package com.m3u.standalone

import android.util.Base64
import org.json.JSONObject

object ChannelCodec {
    fun encode(channel: M3uChannel): String {
        val headers = JSONObject()
        channel.headers.forEach { (key, value) -> headers.put(key, value) }
        val json = JSONObject()
            .put("name", channel.name)
            .put("url", channel.url)
            .put("group", channel.group)
            .put("logo", channel.logo)
            .put("tvgId", channel.tvgId)
            .put("headers", headers)
        return Base64.encodeToString(json.toString().toByteArray(Charsets.UTF_8), Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
    }

    fun decode(value: String): M3uChannel? = runCatching {
        val jsonText = String(Base64.decode(value, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING), Charsets.UTF_8)
        val json = JSONObject(jsonText)
        val headersObject = json.optJSONObject("headers") ?: JSONObject()
        val headers = buildMap {
            headersObject.keys().forEach { key -> put(key, headersObject.optString(key)) }
        }
        M3uChannel(
            name = json.optString("name").ifBlank { "Channel" },
            url = json.optString("url"),
            group = json.optString("group", "Other"),
            logo = json.optString("logo"),
            tvgId = json.optString("tvgId"),
            headers = headers,
        ).takeIf { it.url.isNotBlank() }
    }.getOrNull()
}
