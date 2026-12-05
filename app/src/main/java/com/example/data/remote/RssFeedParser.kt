package com.example.data.remote

import android.util.Xml
import com.example.data.model.PodcastEpisode
import com.example.data.model.PodcastFeedDetail
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.xmlpull.v1.XmlPullParser
import java.io.StringReader
import java.security.MessageDigest

class RssFeedParser(private val okHttpClient: OkHttpClient) {

    suspend fun fetchAndParse(feedUrl: String): PodcastFeedDetail = withContext(Dispatchers.IO) {
        val normalizedUrl = normalizeUrl(feedUrl)
        val request = Request.Builder()
            .url(normalizedUrl)
            .header("User-Agent", "OpenWave/1.0 (Android Audio Reader)")
            .build()

        val xmlBody = okHttpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IllegalStateException("Feed returned HTTP ${response.code}")
            }
            response.body?.string() ?: throw IllegalStateException("Empty RSS feed response")
        }

        parseXml(normalizedUrl, xmlBody)
    }

    internal fun parseXml(feedUrl: String, xmlContent: String): PodcastFeedDetail {
        val parser = Xml.newPullParser()
        parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
        parser.setInput(StringReader(xmlContent.trim()))

        var inChannel = false
        var inItem = false
        var inImage = false

        var channelTitle = ""
        var channelAuthor = ""
        var channelDescription = ""
        var channelArtwork: String? = null

        var epTitle = ""
        var epDescription = ""
        var epPubDate = ""
        var epAudioUrl = ""
        var epMimeType = ""
        var epSizeBytes = 0L
        var epDurationSec = 0L
        var epArtwork: String? = null

        val episodes = mutableListOf<PodcastEpisode>()

        var eventType = parser.eventType
        while (eventType != XmlPullParser.END_DOCUMENT) {
            val tagName = parser.name?.lowercase() ?: ""
            when (eventType) {
                XmlPullParser.START_TAG -> {
                    when {
                        tagName == "channel" -> inChannel = true
                        tagName == "item" || tagName == "entry" -> {
                            inItem = true
                            epTitle = ""
                            epDescription = ""
                            epPubDate = ""
                            epAudioUrl = ""
                            epMimeType = ""
                            epSizeBytes = 0L
                            epDurationSec = 0L
                            epArtwork = null
                        }
                        tagName == "image" && inChannel && !inItem -> inImage = true
                        tagName == "itunes:image" -> {
                            val href = parser.getAttributeValue(null, "href")?.trim()
                            if (!href.isNullOrBlank()) {
                                if (inItem) epArtwork = href else if (channelArtwork.isNullOrBlank()) channelArtwork = href
                            }
                        }
                        tagName == "enclosure" && inItem -> {
                            val url = parser.getAttributeValue(null, "url")?.trim().orEmpty()
                            val type = parser.getAttributeValue(null, "type")?.trim().orEmpty()
                            val lengthStr = parser.getAttributeValue(null, "length")?.trim()
                            if (url.isNotBlank() && (type.isBlank() || type.startsWith("audio") || isAudioExtension(url))) {
                                epAudioUrl = url
                                epMimeType = type.ifBlank { guessMimeFromUrl(url) }
                                epSizeBytes = lengthStr?.toLongOrNull() ?: 0L
                            }
                        }
                        tagName == "media:content" && inItem && epAudioUrl.isBlank() -> {
                            val url = parser.getAttributeValue(null, "url")?.trim().orEmpty()
                            val type = parser.getAttributeValue(null, "type")?.trim().orEmpty()
                            val sizeStr = parser.getAttributeValue(null, "fileSize")?.trim()
                            if (url.isNotBlank() && (type.startsWith("audio") || isAudioExtension(url))) {
                                epAudioUrl = url
                                epMimeType = type.ifBlank { guessMimeFromUrl(url) }
                                epSizeBytes = sizeStr?.toLongOrNull() ?: 0L
                            }
                        }
                        tagName == "link" && inItem && epAudioUrl.isBlank() -> {
                            val rel = parser.getAttributeValue(null, "rel")?.trim()
                            val type = parser.getAttributeValue(null, "type")?.trim().orEmpty()
                            val href = parser.getAttributeValue(null, "href")?.trim().orEmpty()
                            if (rel == "enclosure" && href.isNotBlank()) {
                                epAudioUrl = href
                                epMimeType = type.ifBlank { guessMimeFromUrl(href) }
                                epSizeBytes = parser.getAttributeValue(null, "length")?.toLongOrNull() ?: 0L
                            }
                        }
                        tagName == "title" -> {
                            val text = safeNextText(parser)
                            if (inItem) {
                                if (epTitle.isBlank()) epTitle = cleanHtml(text)
                            } else if (inChannel && !inImage && channelTitle.isBlank()) {
                                channelTitle = cleanHtml(text)
                            }
                        }
                        tagName == "description" || tagName == "itunes:summary" || tagName == "content:encoded" || tagName == "summary" -> {
                            val text = safeNextText(parser)
                            if (inItem) {
                                if (epDescription.isBlank()) epDescription = cleanHtml(text)
                            } else if (inChannel && channelDescription.isBlank()) {
                                channelDescription = cleanHtml(text)
                            }
                        }
                        tagName == "itunes:author" || tagName == "author" -> {
                            val text = safeNextText(parser)
                            if (!inItem && inChannel && channelAuthor.isBlank()) {
                                channelAuthor = cleanHtml(text)
                            }
                        }
                        tagName == "pubdate" || tagName == "published" -> {
                            if (inItem && epPubDate.isBlank()) {
                                epPubDate = formatPubDate(safeNextText(parser))
                            }
                        }
                        tagName == "itunes:duration" -> {
                            if (inItem) {
                                epDurationSec = parseDurationSeconds(safeNextText(parser))
                            }
                        }
                        tagName == "url" && inImage && !inItem -> {
                            val text = safeNextText(parser).trim()
                            if (text.isNotBlank() && channelArtwork.isNullOrBlank()) {
                                channelArtwork = text
                            }
                        }
                    }
                }
                XmlPullParser.END_TAG -> {
                    when (tagName) {
                        "image" -> inImage = false
                        "item", "entry" -> {
                            if (inItem && epAudioUrl.isNotBlank()) {
                                val id = "rss_${sha1Short(epAudioUrl)}"
                                episodes.add(
                                    PodcastEpisode(
                                        id = id,
                                        title = epTitle.ifBlank { "Untitled Episode" },
                                        description = epDescription,
                                        pubDate = epPubDate,
                                        audioUrl = epAudioUrl,
                                        mimeType = epMimeType,
                                        formatLabel = formatLabelFromMimeOrUrl(epMimeType, epAudioUrl),
                                        sizeBytes = epSizeBytes,
                                        durationSeconds = epDurationSec,
                                        artworkUrl = epArtwork ?: channelArtwork
                                    )
                                )
                            }
                            inItem = false
                        }
                    }
                }
            }
            eventType = parser.next()
        }

        return PodcastFeedDetail(
            feedUrl = feedUrl,
            title = channelTitle.ifBlank { "Podcast Feed" },
            author = channelAuthor.ifBlank { "Open RSS Publisher" },
            description = channelDescription,
            artworkUrl = channelArtwork,
            episodes = episodes
        )
    }

    private fun safeNextText(parser: XmlPullParser): String {
        return try {
            if (parser.next() == XmlPullParser.TEXT) {
                val result = parser.text ?: ""
                parser.nextTag()
                result
            } else {
                ""
            }
        } catch (_: Exception) {
            ""
        }
    }

    private fun normalizeUrl(raw: String): String {
        val trimmed = raw.trim()
        return if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) {
            trimmed
        } else {
            "https://$trimmed"
        }
    }

    private fun isAudioExtension(url: String): Boolean {
        val lower = url.substringBefore('?').lowercase()
        return lower.endsWith(".mp3") ||
            lower.endsWith(".m4a") ||
            lower.endsWith(".aac") ||
            lower.endsWith(".ogg") ||
            lower.endsWith(".opus") ||
            lower.endsWith(".flac") ||
            lower.endsWith(".wav")
    }

    private fun guessMimeFromUrl(url: String): String {
        val lower = url.substringBefore('?').lowercase()
        return when {
            lower.endsWith(".m4a") -> "audio/mp4"
            lower.endsWith(".flac") -> "audio/flac"
            lower.endsWith(".ogg") || lower.endsWith(".opus") -> "audio/ogg"
            lower.endsWith(".wav") -> "audio/wav"
            else -> "audio/mpeg"
        }
    }

    companion object {
        fun formatLabelFromMimeOrUrl(mime: String, url: String): String {
            val lowerUrl = url.substringBefore('?').lowercase()
            val lowerMime = mime.lowercase()
            return when {
                lowerUrl.endsWith(".flac") || lowerMime.contains("flac") -> "FLAC"
                lowerUrl.endsWith(".m4a") || lowerMime.contains("mp4") || lowerMime.contains("aac") -> "M4A AAC"
                lowerUrl.endsWith(".ogg") || lowerUrl.endsWith(".opus") || lowerMime.contains("ogg") -> "OGG"
                lowerUrl.endsWith(".wav") || lowerMime.contains("wav") -> "WAV"
                else -> "MP3"
            }
        }

        fun parseDurationSeconds(raw: String): Long {
            val clean = raw.trim()
            if (clean.isBlank()) return 0L
            clean.toDoubleOrNull()?.let { return it.toLong() }
            val parts = clean.split(":").mapNotNull { it.trim().toLongOrNull() }
            return when (parts.size) {
                3 -> parts[0] * 3600 + parts[1] * 60 + parts[2]
                2 -> parts[0] * 60 + parts[1]
                1 -> parts[0]
                else -> 0L
            }
        }

        fun cleanHtml(raw: String): String {
            return raw
                .replace(Regex("<[^>]*>"), " ")
                .replace("&amp;", "&")
                .replace("&quot;", "\"")
                .replace("&#39;", "'")
                .replace("&apos;", "'")
                .replace("&lt;", "<")
                .replace("&gt;", ">")
                .replace("&nbsp;", " ")
                .replace(Regex("\\s+"), " ")
                .trim()
        }

        fun formatPubDate(raw: String): String {
            val clean = raw.trim()
            // Keep date compact e.g. "Mon, 12 May 2025"
            return if (clean.length > 16) clean.substring(0, 16).trimEnd(',') else clean
        }

        fun sha1Short(input: String): String {
            val digest = MessageDigest.getInstance("SHA-1").digest(input.toByteArray())
            return digest.take(10).joinToString("") { "%02x".format(it) }
        }
    }
}
