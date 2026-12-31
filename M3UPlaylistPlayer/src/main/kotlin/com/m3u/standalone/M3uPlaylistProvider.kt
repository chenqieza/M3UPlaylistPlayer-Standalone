package com.m3u.standalone

import com.lagradost.cloudstream3.HomePageList
import com.lagradost.cloudstream3.HomePageResponse
import com.lagradost.cloudstream3.LoadResponse
import com.lagradost.cloudstream3.MainAPI
import com.lagradost.cloudstream3.MainPageRequest
import com.lagradost.cloudstream3.SearchResponse
import com.lagradost.cloudstream3.SubtitleFile
import com.lagradost.cloudstream3.TvType
import com.lagradost.cloudstream3.app
import com.lagradost.cloudstream3.mainPageOf
import com.lagradost.cloudstream3.newHomePageResponse
import com.lagradost.cloudstream3.newLiveSearchResponse
import com.lagradost.cloudstream3.newLiveStreamLoadResponse
import com.lagradost.cloudstream3.utils.ExtractorLink
import com.lagradost.cloudstream3.utils.ExtractorLinkType
import com.lagradost.cloudstream3.utils.Qualities
import com.lagradost.cloudstream3.utils.newExtractorLink

class M3uPlaylistProvider(
    private val playlist: PlaylistConfig,
    private val store: PlaylistStore,
) : MainAPI() {
    override var name: String = "M3U Playlist Player - ${playlist.name}"
    override var mainUrl: String = playlist.url
    override var lang: String = "en"
    override val supportedTypes = setOf(TvType.Live)
    override val hasMainPage: Boolean = true
    override val hasQuickSearch: Boolean = true
    override val mainPage = mainPageOf("all" to "All channels")

    private var playlistCache: M3uDocument? = null
    private var playlistCacheAt = 0L
    private var epgCache: Map<String, List<EpgProgramme>> = emptyMap()
    private var epgCacheAt = 0L

    override suspend fun getMainPage(page: Int, request: MainPageRequest): HomePageResponse {
        val channels = loadDocument().channels
        val grouped = channels.groupBy { it.group.ifBlank { "Other" } }
            .toSortedMap(String.CASE_INSENSITIVE_ORDER)
        val rows = grouped.map { (group, entries) ->
            HomePageList(group, entries.map(::toSearchResponse), false)
        }
        return newHomePageResponse(rows.ifEmpty { listOf(HomePageList("Channels", emptyList())) }, false)
    }

    override suspend fun search(query: String): List<SearchResponse> {
        if (query.isBlank()) return emptyList()
        return loadDocument().channels
            .filter { it.name.contains(query, ignoreCase = true) || it.group.contains(query, ignoreCase = true) || it.tvgId.contains(query, ignoreCase = true) }
            .map(::toSearchResponse)
    }

    override suspend fun quickSearch(query: String): List<SearchResponse> = search(query)

    override suspend fun load(url: String): LoadResponse? {
        val channel = ChannelCodec.decode(url) ?: return null
        val document = loadDocument()
        val epg = loadEpg(document.epgUrl)
        val guideText = if (channel.tvgId.isNotBlank()) EpgXmltv.nowAndNext(channel.tvgId, epg) else ""
        val plot = buildString {
            append("Group: ").append(channel.group)
            if (channel.tvgId.isNotBlank()) append("\nEPG ID: ").append(channel.tvgId)
            if (guideText.isNotBlank()) append("\n\n").append(guideText)
            if (channel.headers.isNotEmpty()) append("\n\nStream headers: configured")
        }
        return newLiveStreamLoadResponse(channel.name, url, url) {
            posterUrl = channel.logo.ifBlank { null }
            this.plot = plot
        }
    }

    override suspend fun loadLinks(
        data: String,
        isCasting: Boolean,
        subtitleCallback: (SubtitleFile) -> Unit,
        callback: (ExtractorLink) -> Unit,
    ): Boolean {
        val channel = ChannelCodec.decode(data) ?: return false
        if (channel.url.isBlank()) return false
        val type = when {
            channel.url.substringBefore('?').endsWith(".m3u8", true) -> ExtractorLinkType.M3U8
            channel.url.substringBefore('?').endsWith(".mpd", true) -> ExtractorLinkType.DASH
            else -> ExtractorLinkType.VIDEO
        }
        callback(
            newExtractorLink(
                source = name,
                name = channel.name,
                url = channel.url,
                type = type,
            ) {
                headers = channel.headers
                referer = channel.headers.entries.firstOrNull { it.key.equals("Referer", true) }?.value.orEmpty()
                quality = Qualities.Unknown.value
            }
        )
        return true
    }

    private fun toSearchResponse(channel: M3uChannel): SearchResponse =
        newLiveSearchResponse(channel.name, ChannelCodec.encode(channel), TvType.Live, false) {
            posterUrl = channel.logo.ifBlank { null }
        }

    private suspend fun loadDocument(): M3uDocument {
        val now = System.currentTimeMillis()
        val cached = playlistCache
        if (cached != null && now - playlistCacheAt < PLAYLIST_CACHE_MS) return cached
        val text = app.get(playlist.url, cacheTime = 0).text
        require(text.isNotBlank()) { "Playlist returned an empty response" }
        require(text.contains("#EXTINF", ignoreCase = true)) { "The URL did not return a recognizable M3U playlist" }
        val parsed = M3uParser.parse(text, playlist.url)
        require(parsed.channels.isNotEmpty()) { "No channels were found in this playlist" }
        playlistCache = parsed
        playlistCacheAt = now
        store.saveGroupCache(playlist.id, parsed.channels.map { it.group }.distinct())
        return parsed
    }

    private suspend fun loadEpg(playlistEpgUrl: String): Map<String, List<EpgProgramme>> {
        val now = System.currentTimeMillis()
        if (epgCache.isNotEmpty() && now - epgCacheAt < EPG_CACHE_MS) return epgCache
        val url = playlist.epgUrl.ifBlank { playlistEpgUrl }
        if (url.isBlank()) return emptyMap()
        return runCatching {
            val text = app.get(url, cacheTime = 0).text
            EpgXmltv.parse(text).also {
                epgCache = it
                epgCacheAt = now
            }
        }.getOrDefault(emptyMap())
    }

    companion object {
        private const val PLAYLIST_CACHE_MS = 60_000L
        private const val EPG_CACHE_MS = 15 * 60_000L
    }
}


class M3uPlaylistSetupProvider : MainAPI() {
    override var name = "M3U Playlist Player - Setup"
    override var mainUrl = "NONE"
    override var lang = "en"

    override val supportedTypes = setOf(TvType.Live)
    override val hasMainPage = true
    override val hasQuickSearch = false

    override val mainPage = mainPageOf("setup" to "Setup")

    override suspend fun getMainPage(
        page: Int,
        request: MainPageRequest
    ): HomePageResponse {
        return newHomePageResponse(
            listOf(
                HomePageList("Playlist Setup", emptyList(), false)
            ),
            false
        )
    }

    override suspend fun search(query: String): List<SearchResponse> {
        return emptyList()
    }
}


class M3uPlaylistSetupProvider : MainAPI() {
    override var name = "M3U Playlist Player - Setup"
    override var mainUrl = "NONE"
    override var lang = "en"

    override val supportedTypes = setOf(TvType.Live)
    override val hasMainPage = true
    override val hasQuickSearch = false

    override val mainPage = mainPageOf("setup" to "Setup")

    override suspend fun getMainPage(
        page: Int,
        request: MainPageRequest
    ): HomePageResponse {
        return newHomePageResponse(
            listOf(
                HomePageList(
                    "Playlist Setup",
                    emptyList(),
                    false
                )
            ),
            false
        )
    }

    override suspend fun search(query: String): List<SearchResponse> {
        return emptyList()
    }
}
