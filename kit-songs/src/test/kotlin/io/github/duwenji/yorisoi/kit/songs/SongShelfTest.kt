package io.github.duwenji.yorisoi.kit.songs

import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.util.Calendar

class SongShelfTest {
    @get:Rule val tmp = TemporaryFolder()

    private fun song(id: String, season: String, bytes: Int) = """
        {"id":"$id","title":"$id","seasons":["$season"],"timesOfDay":[],"weather":[],"durationSec":30,
         "file":"$id.m4a","bytes":$bytes,"sha256":"${"0".repeat(64)}",
         "rights":{"lyricist":{"name":"a","died":1900},"composer":{"name":"b","died":1900},"score":"s"}}
    """.trimIndent()

    private fun library(vararg kept: Pair<String, Int>): SongLibrary {
        val dir = tmp.newFolder("songs")
        File(dir, "catalog.json").writeText(
            """{"format":"yorisoi-songs","version":1,"updatedAt":"2026-11-10T00:00:00Z","credit":"c","songs":[""" +
                listOf(song("momiji", "autumn", 10), song("hana", "spring", 10), song("furusato", "all", 10), song("akatombo", "autumn", 10)).joinToString(",") +
                "]}",
        )
        File(dir, "audio").mkdirs()
        kept.forEach { (id, size) -> File(dir, "audio/$id.m4a").writeBytes(ByteArray(size)) }
        return SongLibrary(dir, "https://example.invalid/", "test")
    }

    private val autumn = Calendar.getInstance().apply { set(2026, Calendar.NOVEMBER, 15, 12, 0) }.timeInMillis

    @Test
    fun `counts the songs of the season now and of all seasons that are kept whole`() {
        // momiji (autumn) and furusato (all) whole; hana is spring; akatombo is cut short.
        assertEquals(2, SongShelf.keptNow(library("momiji" to 10, "furusato" to 10, "hana" to 10, "akatombo" to 3), autumn))
    }

    @Test
    fun `none before a catalog or a sound was fetched`() {
        assertEquals(0, SongShelf.keptNow(library(), autumn))
        assertEquals(0, SongShelf.keptNow(SongLibrary(tmp.newFolder("empty"), "https://example.invalid/", "test"), autumn))
    }

    @Test
    fun `the line under the switch (REQ-KOYOMI F-41)`() {
        assertEquals("今の季節の曲: 2 曲", SongShelf.line(2))
        assertEquals("まだ取っていません（Wi-Fi のときに取ります）", SongShelf.line(0))
        assertEquals("まだ取っていません（通信できるときに取ります）", SongShelf.line(0, mobileData = true))
        assertEquals("今の季節の曲: 2 曲", SongShelf.line(2, mobileData = true))
    }
}
