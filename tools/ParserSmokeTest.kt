package com.m3u.standalone

fun main() {
    val sample = """#EXTM3U url-tvg="../guide.xml"
#EXTINF:-1 tvg-id="news.id" tvg-name="News ID" tvg-logo="logos/news.png" group-title="News",News Indonesia
#EXTVLCOPT:http-user-agent=TestAgent/1.0
#EXTVLCOPT:http-referrer=https://example.com/
https://cdn.example.com/live/news/index.m3u8
#EXTINF:-1 group-title="Sports",Sports HD
../streams/sports.m3u8
#EXTINF:-1 tvg-name="World, News" group-title="News",World News
https://cdn.example.com/world.m3u8|User-Agent=VLC%2F3.0&Referer=https%3A%2F%2Fportal.example
""".trimIndent()
    val parsed = M3uParser.parse(sample, "https://playlist.example.com/list/main.m3u")
    check(parsed.channels.size == 3) { "Expected three channels, got ${parsed.channels.size}" }
    check(parsed.channels[0].name == "News Indonesia")
    check(parsed.channels[0].group == "News")
    check(parsed.channels[0].logo == "https://playlist.example.com/list/logos/news.png")
    check(parsed.channels[0].headers["User-Agent"] == "TestAgent/1.0")
    check(parsed.channels[1].url == "https://playlist.example.com/streams/sports.m3u8")
    check(parsed.channels[2].name == "World News")
    check(parsed.channels[2].headers["User-Agent"] == "VLC/3.0")
    check(parsed.channels[2].headers["Referer"] == "https://portal.example")
    check(parsed.epgUrl == "https://playlist.example.com/guide.xml")
    println("PASS: parser smoke test (${parsed.channels.size} channels, ${parsed.channels.map { it.group }.distinct().size} groups; relative URLs, EPG, metadata and IPTV headers)")
}
