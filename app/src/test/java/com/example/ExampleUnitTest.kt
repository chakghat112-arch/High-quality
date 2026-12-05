package com.example

import com.example.data.remote.ArchiveJsonAdapters
import com.example.data.remote.ArchiveSearchResponse
import com.example.data.remote.RssFeedParser
import com.example.data.repository.OpenWaveRepository
import com.example.util.Formatters
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ExampleUnitTest {

    @Test
    fun `archive moshi adapter handles mixed string and array creator`() {
        val json = """
            {
              "response": {
                "numFound": 2,
                "docs": [
                  {
                    "identifier": "item_one",
                    "title": "Symphony No. 5",
                    "creator": ["Beethoven", "Public Orchestra"],
                    "downloads": 5400,
                    "format": "Flac"
                  },
                  {
                    "identifier": "item_two",
                    "title": ["Jazz Sessions", "Vol 1"],
                    "creator": "Blue Quartet",
                    "downloads": 1200,
                    "format": ["VBR MP3", "Ogg Vorbis"]
                  }
                ]
              }
            }
        """.trimIndent()

        val moshi = Moshi.Builder()
            .add(ArchiveJsonAdapters())
            .addLast(KotlinJsonAdapterFactory())
            .build()
        val adapter = moshi.adapter(ArchiveSearchResponse::class.java)
        val parsed = adapter.fromJson(json)!!

        val docs = parsed.response!!.docs
        assertEquals(2, docs.size)
        assertEquals("Beethoven, Public Orchestra", docs[0].creator?.text)
        assertEquals(listOf("Flac"), docs[0].format?.items)
        assertEquals("Jazz Sessions, Vol 1", docs[1].title?.text)
        assertEquals(listOf("VBR MP3", "Ogg Vorbis"), docs[1].format?.items)
    }

    @Test
    fun `rss helpers parse durations clean html and classify formats`() {
        assertEquals(930L, RssFeedParser.parseDurationSeconds("15:30"))
        assertEquals(3665L, RssFeedParser.parseDurationSeconds("01:01:05"))
        assertEquals(245L, RssFeedParser.parseDurationSeconds("245.8"))

        assertEquals(
            "Hello world & friends",
            RssFeedParser.cleanHtml("<p>Hello <b>world</b> &amp; friends</p>")
        )

        assertEquals(
            "FLAC",
            RssFeedParser.formatLabelFromMimeOrUrl("audio/flac", "https://example.org/audio.flac")
        )
        assertEquals(
            "M4A AAC",
            RssFeedParser.formatLabelFromMimeOrUrl("audio/mp4", "https://example.org/ep.m4a")
        )
    }

    @Test
    fun `quality classifier ranks flac above mp3 and formats sizes`() {
        val (flacBadge, flacRank) = OpenWaveRepository.classifyArchiveQuality("flac", "Flac", null)
        val (mp3Badge, mp3Rank) = OpenWaveRepository.classifyArchiveQuality("mp3", "VBR MP3", "320")

        assertEquals("FLAC Lossless", flacBadge)
        assertEquals("MP3 320k", mp3Badge)
        assertTrue(flacRank > mp3Rank)

        assertEquals("02:05", Formatters.formatDuration(125L))
        assertEquals("1:01:05", Formatters.formatDuration(3665L))
        assertEquals("12.0 MB", Formatters.formatBytes(12L * 1024L * 1024L))
    }
}
