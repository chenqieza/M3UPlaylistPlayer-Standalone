package com.m3u.standalone

import android.util.Xml
import org.xmlpull.v1.XmlPullParser
import java.io.StringReader
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

internal data class EpgProgramme(
    val startMs: Long,
    val stopMs: Long,
    val title: String,
    val description: String,
)

internal object EpgXmltv {
    fun parse(xml: String): Map<String, List<EpgProgramme>> {
        val parser = Xml.newPullParser()
        parser.setInput(StringReader(xml))
        val result = linkedMapOf<String, MutableList<EpgProgramme>>()
        var channelId = ""
        var start = ""
        var stop = ""
        var title = ""
        var description = ""
        var inTitle = false
        var inDesc = false
        var inProgramme = false

        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> when (parser.name.lowercase(Locale.ROOT)) {
                    "programme" -> {
                        inProgramme = true
                        channelId = parser.getAttributeValue(null, "channel").orEmpty()
                        start = parser.getAttributeValue(null, "start").orEmpty()
                        stop = parser.getAttributeValue(null, "stop").orEmpty()
                        title = ""
                        description = ""
                    }
                    "title" -> if (inProgramme) inTitle = true
                    "desc" -> if (inProgramme) inDesc = true
                }
                XmlPullParser.TEXT -> {
                    if (inTitle) title += parser.text
                    if (inDesc) description += parser.text
                }
                XmlPullParser.END_TAG -> when (parser.name.lowercase(Locale.ROOT)) {
                    "title" -> inTitle = false
                    "desc" -> inDesc = false
                    "programme" -> {
                        val startMs = parseXmltvDate(start)
                        val stopMs = parseXmltvDate(stop)
                        if (channelId.isNotBlank() && startMs != null && stopMs != null && title.isNotBlank()) {
                            result.getOrPut(channelId) { mutableListOf() } += EpgProgramme(
                                startMs, stopMs, title.trim(), description.trim()
                            )
                        }
                        inProgramme = false
                    }
                }
            }
            event = parser.next()
        }
        return result.mapValues { (_, programmes) -> programmes.sortedBy { it.startMs } }
    }

    fun nowAndNext(channelId: String, guide: Map<String, List<EpgProgramme>>, now: Long = System.currentTimeMillis()): String {
        val entries = guide[channelId].orEmpty()
        val current = entries.firstOrNull { now in it.startMs until it.stopMs }
        val next = entries.firstOrNull { it.startMs >= now }
        return buildString {
            if (current != null) {
                append("Now: ").append(current.title)
                if (current.description.isNotBlank()) append("\n").append(current.description)
            }
            if (next != null) {
                if (isNotEmpty()) append("\n\n")
                append("Next: ").append(next.title)
            }
        }
    }

    private fun parseXmltvDate(value: String): Long? {
        if (value.isBlank()) return null
        val formats = listOf("yyyyMMddHHmmss Z", "yyyyMMddHHmmss")
        for (format in formats) {
            runCatching {
                val sdf = SimpleDateFormat(format, Locale.US)
                sdf.isLenient = true
                if (!value.contains(' ')) sdf.timeZone = TimeZone.getTimeZone("UTC")
                return sdf.parse(value)?.time
            }
        }
        return null
    }
}
