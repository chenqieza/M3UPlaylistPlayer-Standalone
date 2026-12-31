package com.m3u.standalone

import java.net.URI
import java.net.URLDecoder
import java.nio.charset.StandardCharsets
import java.util.Locale

/** A playlist configured by the user. */
data class PlaylistConfig(
    val id: String,
    val name: String,
    val url: String,
    val epgUrl: String = "",
    val enabled: Boolean = true,
)

data class M3uChannel(
    val name: String,
    val url: String,
    val group: String = "Other",
    val logo: String = "",
    val tvgId: String = "",
    val headers: Map<String, String> = emptyMap(),
)

data class M3uDocument(
    val channels: List<M3uChannel>,
    val epgUrl: String = "",
)

/** Pure Kotlin M3U parser; intentionally independent of CloudStream and Android APIs. */
object M3uParser {
    private val attributeRegex = Regex("""([A-Za-z0-9_-]+)\s*=\s*(?:\"([^\"]*)\"|'([^']*)')""")

    fun parse(text: String, playlistUrl: String): M3uDocument {
        val result = ArrayList<M3uChannel>()
        var currentName: String? = null
        var currentGroup = "Other"
        var currentLogo = ""
        var currentTvgId = ""
        var currentHeaders = linkedMapOf<String, String>()
        var epgUrl = ""

        text.lineSequence().forEach { raw ->
            val line = raw.trim().removePrefix("\uFEFF")
            if (line.isEmpty()) return@forEach

            when {
                line.startsWith("#EXTM3U", ignoreCase = true) -> {
                    val attrs = parseAttributes(line)
                    epgUrl = attrs["url-tvg"] ?: attrs["x-tvg-url"] ?: attrs["tvg-url"] ?: epgUrl
                }
                line.startsWith("#EXTINF", ignoreCase = true) -> {
                    val comma = findUnquotedComma(line)
                    val attributePart = if (comma >= 0) line.substring(0, comma) else line
                    val attrs = parseAttributes(attributePart)
                    val titlePart = if (comma >= 0) line.substring(comma + 1).trim() else ""
                    currentName = titlePart.ifBlank { attrs["tvg-name"].orEmpty() }.ifBlank { "Unnamed channel" }
                    currentGroup = attrs["group-title"]?.takeIf { it.isNotBlank() } ?: "Other"
                    currentLogo = attrs["tvg-logo"].orEmpty()
                    currentTvgId = attrs["tvg-id"].orEmpty()
                    currentHeaders = linkedMapOf()
                }
                line.startsWith("#EXTGRP:", ignoreCase = true) -> {
                    currentGroup = line.substringAfter(':').trim().ifBlank { "Other" }
                }
                line.startsWith("#EXTVLCOPT:", ignoreCase = true) -> {
                    val option = line.substringAfter(':')
                    val key = option.substringBefore('=', "").trim().lowercase(Locale.ROOT)
                    val value = option.substringAfter('=', "").trim()
                    when (key) {
                        "http-user-agent", "http-useragent" -> if (value.isNotBlank()) currentHeaders["User-Agent"] = value
                        "http-referrer", "http-referer" -> if (value.isNotBlank()) currentHeaders["Referer"] = value
                        "http-origin" -> if (value.isNotBlank()) currentHeaders["Origin"] = value
                        "http-cookie" -> if (value.isNotBlank()) currentHeaders["Cookie"] = value
                        else -> if (key.startsWith("http-header")) {
                            val headerName = value.substringBefore(':').trim()
                            val headerValue = value.substringAfter(':', "").trim()
                            if (headerName.isNotBlank() && headerValue.isNotBlank()) currentHeaders[headerName] = headerValue
                        }
                    }
                }
                line.startsWith("#EXTHTTP:", ignoreCase = true) -> {
                    // Accept the common JSON header object format without depending on Android's org.json.
                    val json = line.substringAfter(':').trim()
                    Regex("""\"([^\"]+)\"\s*:\s*\"([^\"]*)\"""").findAll(json).forEach { match ->
                        currentHeaders[match.groupValues[1]] = match.groupValues[2]
                    }
                }
                line.startsWith("#KODIPROP:", ignoreCase = true) -> {
                    val value = line.substringAfter(':')
                    if (value.startsWith("inputstream.adaptive.stream_headers=", ignoreCase = true)) {
                        value.substringAfter('=').split('&').forEach { pair ->
                            val key = pair.substringBefore('=', "").trim()
                            val headerValue = pair.substringAfter('=', "").trim()
                            if (key.isNotBlank() && headerValue.isNotBlank()) currentHeaders[key] = headerValue
                        }
                    }
                }
                line.startsWith('#') -> Unit
                currentName != null -> {
                    // IPTV playlists often append request headers after a pipe, e.g.
                    // https://host/live.m3u8|User-Agent=VLC&Referer=https%3A%2F%2Fhost
                    val streamUrl = line.substringBefore('|').trim()
                    val inlineHeaders = line.substringAfter('|', "").takeIf { '|' in line }
                        ?.let(::parseInlineHeaders).orEmpty()
                    currentHeaders.putAll(inlineHeaders)
                    val resolved = resolveUrl(playlistUrl, streamUrl)
                    result += M3uChannel(
                        name = currentName!!,
                        url = resolved,
                        group = currentGroup.ifBlank { "Other" },
                        logo = resolveOptionalUrl(playlistUrl, currentLogo),
                        tvgId = currentTvgId,
                        headers = currentHeaders.toMap(),
                    )
                    currentName = null
                    currentGroup = "Other"
                    currentLogo = ""
                    currentTvgId = ""
                    currentHeaders = linkedMapOf()
                }
            }
        }
        return M3uDocument(result, resolveOptionalUrl(playlistUrl, epgUrl))
    }

    private fun findUnquotedComma(input: String): Int {
        var quote: Char? = null
        input.forEachIndexed { index, char ->
            when {
                quote != null && char == quote -> quote = null
                quote == null && (char == '\"' || char == '\'') -> quote = char
                quote == null && char == ',' -> return index
            }
        }
        return -1
    }

    private fun parseInlineHeaders(value: String): Map<String, String> = buildMap {
        value.split('&').forEach { pair ->
            val separator = pair.indexOf('=')
            if (separator <= 0) return@forEach
            val key = decodeHeaderPart(pair.substring(0, separator)).trim()
            val headerValue = decodeHeaderPart(pair.substring(separator + 1)).trim()
            if (key.isNotBlank() && headerValue.isNotBlank()) put(key, headerValue)
        }
    }

    private fun decodeHeaderPart(value: String): String = runCatching {
        URLDecoder.decode(value, StandardCharsets.UTF_8.name())
    }.getOrDefault(value)

    private fun parseAttributes(input: String): Map<String, String> = buildMap {
        attributeRegex.findAll(input).forEach { match ->
            val key = match.groupValues[1].lowercase(Locale.ROOT)
            val value = match.groupValues[2].ifEmpty { match.groupValues[3] }
            put(key, value)
        }
    }

    private fun resolveOptionalUrl(base: String, value: String): String {
        if (value.isBlank()) return ""
        return resolveUrl(base, value)
    }

    private fun resolveUrl(base: String, value: String): String {
        val trimmed = value.trim().removeSurrounding("\"")
        return try {
            val uri = URI(trimmed)
            if (uri.isAbsolute) uri.toString() else URI(base).resolve(uri).toString()
        } catch (_: Exception) {
            trimmed
        }
    }
}
