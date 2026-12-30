package io.github.duwenji.yorisoi.kit.songs

import io.github.duwenji.yorisoi.core.text.AppLanguage
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import okio.Buffer
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.util.Calendar
import kotlin.random.Random

/** The songs kept on the device (platform API-SONGS「アプリの取り方」, エラー表). */
class SongLibraryTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val server = MockWebServer()
    private val requests = mutableListOf<RecordedRequest>()

    /** 10 November: autumn, winter next. */
    private var clock = Calendar.getInstance().apply { set(2026, Calendar.NOVEMBER, 10, 12, 0) }.timeInMillis

    private val sounds = mapOf(
        "momiji" to "紅葉の音".toByteArray(),
        "akatombo" to "赤とんぼの音".toByteArray(),
        "yuki" to "雪の音".toByteArray(),
        "haru" to "春の音".toByteArray(),
        "furusato" to "故郷の音".toByteArray(),
    )
    private val seasons = mapOf("momiji" to "autumn", "akatombo" to "autumn", "yuki" to "winter", "haru" to "spring", "furusato" to "all")
    private var catalogEtag = "\"v1\""

    private fun song(id: String, times: List<String> = emptyList(), weather: List<String> = emptyList(), sha: String? = null) = JSONObject(
        mapOf(
            "id" to id, "title" to id, "seasons" to JSONArray(listOf(seasons.getValue(id))), "timesOfDay" to JSONArray(times),
            "weather" to JSONArray(weather), "durationSec" to 40, "file" to "$id-0001.m4a", "bytes" to sounds.getValue(id).size,
            "sha256" to (sha ?: SongLibrary.sha256(sounds.getValue(id))),
            "rights" to JSONObject(
                mapOf(
                    "lyricist" to JSONObject(mapOf("name" to "高野辰之", "died" to 1947)),
                    "composer" to JSONObject(mapOf("name" to "不詳（文部省唱歌）", "died" to JSONObject.NULL)),
                    "score" to "尋常小学唱歌", "notesFrom" to JSONObject(mapOf("title" to "紅葉 - Wikipedia", "license" to "CC BY-SA 4.0")),
                ),
            ),
        ),
    )

    private var catalogJson = catalog(song("momiji", listOf("evening")), song("akatombo"), song("yuki"), song("haru"), song("furusato"))

    private fun catalog(vararg songs: JSONObject) = JSONObject(
        mapOf("format" to "yorisoi-songs", "version" to 1, "updatedAt" to "2026-11-10T00:00:00Z", "credit" to "演奏: yorisoi 運営", "songs" to JSONArray(songs.toList())),
    ).toString()

    @Before
    fun start() {
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                requests += request
                val path = request.path.orEmpty()
                return when {
                    path == "/songs/v1/catalog.json" ->
                        if (request.getHeader("If-None-Match") == catalogEtag) MockResponse().setResponseCode(304)
                        else MockResponse().setBody(catalogJson).setHeader("ETag", catalogEtag)
                    path.startsWith("/songs/v1/audio/") -> {
                        val id = path.removePrefix("/songs/v1/audio/").substringBefore("-0001")
                        sounds[id]?.let { MockResponse().setBody(Buffer().write(it)) } ?: MockResponse().setResponseCode(404)
                    }
                    else -> MockResponse().setResponseCode(404)
                }
            }
        }
        server.start()
    }

    @After
    fun stop() = server.shutdown()

    private fun library(random: Random = Random(1)) =
        SongLibrary(folder.root.resolve("songs"), server.url("/").toString(), "Test/1.0", now = { clock }, random = random)

    @Test
    fun `the catalog is fetched once a day, with its ETag after the first time (AS-1)`() = runBlocking {
        val lib = library()
        assertTrue(lib.refresh())
        assertEquals(5, lib.catalog!!.songs.size)
        lib.refresh()
        assertEquals(1, requests.size)
        clock += SongLibrary.DAY_MS
        lib.refresh()
        assertEquals("\"v1\"", requests.last().getHeader("If-None-Match"))
        assertEquals("Test/1.0", requests.last().getHeader("User-Agent"))
        // Kept across a new start of the app.
        assertEquals(5, library().catalog!!.songs.size)
    }

    @Test
    fun `this season's, the next's and all seasons' sounds are fetched ahead, checked by their hash (AS-2)`() = runBlocking {
        catalogJson = catalog(song("momiji"), song("akatombo", sha = "0".repeat(64)), song("yuki"), song("haru"), song("furusato"))
        val lib = library()
        lib.refresh()
        assertEquals(3, lib.prefetch())
        val byId = lib.catalog!!.songs.associateBy { it.id }
        assertNotNull(lib.fileOf(byId.getValue("momiji")))
        assertNotNull(lib.fileOf(byId.getValue("yuki")))
        assertNotNull(lib.fileOf(byId.getValue("furusato")))
        // Spring is two seasons away; the hash of 赤とんぼ doesn't match.
        assertNull(lib.fileOf(byId.getValue("haru")))
        assertNull(lib.fileOf(byId.getValue("akatombo")))
        // Kept ones aren't fetched again.
        requests.clear()
        assertEquals(0, lib.prefetch())
        assertTrue(requests.none { it.path!!.contains("/audio/momiji") })
    }

    @Test
    fun `a song the channel names is fetched whatever its season, and one the catalog hasn't is passed over (AS-2)`() = runBlocking {
        val lib = library()
        lib.refresh()
        val named = setOf("haru", "gone")
        assertTrue(lib.lacks(named))
        assertEquals(5, lib.prefetch(named))
        assertNotNull(lib.fileOf(lib.named("haru")!!))
        assertNull(lib.named("gone"))
        assertFalse(lib.lacks(named))
        // Still not one to pick for the season (autumn).
        assertTrue((1..20).none { lib.pick(null, null, emptySet())?.id == "haru" })
    }

    @Test
    fun `fetching ahead stops between songs when asked, as when a walk starts (AS-1)`() = runBlocking {
        val lib = library()
        lib.refresh()
        requests.clear()
        // A walk starts once the first sound is in.
        assertEquals(1, lib.prefetch(stop = { requests.isNotEmpty() }))
        assertEquals(1, requests.size)
        // Asked to stop before the first: nothing is fetched.
        requests.clear()
        assertEquals(0, lib.prefetch(stop = { true }))
        assertTrue(requests.isEmpty())
        // Not stopped: the rest come in (autumn's other, winter's and all seasons').
        assertEquals(3, lib.prefetch())
    }

    @Test
    fun `a song is picked from the kept ones of the season, fitting the time of day first, not played lately (AS-4)`() = runBlocking {
        val lib = library()
        lib.refresh()
        lib.prefetch()
        assertEquals("momiji", lib.pick("evening", null, emptySet())!!.id)
        // Not 紅葉 again: 赤とんぼ (this season's) before 故郷 (all seasons').
        assertEquals("akatombo", lib.pick("evening", null, setOf("momiji"))!!.id)
        assertEquals("furusato", lib.pick("evening", null, setOf("momiji", "akatombo"))!!.id)
        // Winter's 雪 is kept, but it isn't winter yet.
        assertNull(lib.pick(null, null, setOf("momiji", "akatombo", "furusato")))
    }

    /** What is picked at [time] in [weather] over many draws, all the catalog's autumn and all-season songs kept. */
    private fun picked(time: String?, weather: String?): Set<String> = runBlocking {
        val lib = library()
        lib.refresh()
        lib.prefetch()
        (1..50).map { lib.pick(time, weather, emptySet())!!.id }.toSet()
    }

    @Test
    fun `in rain or snow a song of it comes before the season's (AS-4)`() {
        catalogJson = catalog(song("momiji"), song("akatombo", weather = listOf("clear")), song("furusato", weather = listOf("rain", "snow")))
        assertEquals(setOf("furusato"), picked("day", "rain"))
        assertEquals(setOf("furusato"), picked("day", "snow"))
        assertEquals(setOf("akatombo"), picked("day", "clear"))
        // Weather not known: neither for nor against, the season's come first.
        assertEquals(setOf("momiji", "akatombo"), picked("day", null))
    }

    @Test
    fun `a song of another time or weather comes after one that names none (AS-4)`() {
        catalogJson = catalog(song("momiji", listOf("night")), song("akatombo"))
        assertEquals(setOf("akatombo"), picked("morning", null))
        assertEquals(setOf("momiji", "akatombo"), picked(null, null))
        catalogEtag = "\"v2\""
        clock += SongLibrary.DAY_MS
        catalogJson = catalog(song("momiji", weather = listOf("clear")), song("akatombo"))
        assertEquals(setOf("akatombo"), picked("morning", "rain"))
    }

    @Test
    fun `a song is picked even when none fits (AS-4)`() {
        catalogJson = catalog(song("momiji", listOf("night"), listOf("clear")))
        assertEquals(setOf("momiji"), picked("morning", "rain"))
    }

    @Test
    fun `the points of a song for now (AS-4)`() = runBlocking {
        catalogJson = catalog(song("momiji", listOf("evening"), listOf("clear", "rain")), song("furusato"))
        val lib = library()
        lib.refresh()
        val (momiji, furusato) = lib.catalog!!.songs
        assertEquals(4, lib.points(momiji, "evening", "rain"))
        assertEquals(3, lib.points(momiji, "evening", "clear"))
        assertEquals(-1, lib.points(momiji, "day", "cloudy"))
        assertEquals(1, lib.points(momiji, null, null))
        assertEquals(0, lib.points(furusato, "evening", "rain"))
    }

    @Test
    fun `the songs played on the last walk and this one aren't picked`() = runBlocking {
        val lib = library()
        lib.refresh()
        lib.prefetch()
        lib.startWalk()
        lib.played(lib.catalog!!.songs.first { it.id == "momiji" })
        lib.startWalk()
        lib.played(lib.catalog!!.songs.first { it.id == "akatombo" })
        assertEquals(setOf("momiji", "akatombo"), lib.recentlyPlayed())
        lib.startWalk()
        assertEquals(setOf("akatombo"), lib.recentlyPlayed())
    }

    @Test
    fun `sounds the catalog no longer names are removed`() = runBlocking {
        val lib = library()
        lib.refresh()
        lib.prefetch()
        catalogJson = catalog(song("akatombo"), song("yuki"), song("furusato"))
        catalogEtag = "\"v2\""
        lib.refresh(force = true)
        assertFalse(folder.root.resolve("songs/audio/momiji-0001.m4a").exists())
        assertTrue(folder.root.resolve("songs/audio/yuki-0001.m4a").exists())
    }

    @Test
    fun `a catalog of another format, or failing to ask, leaves the kept one`() = runBlocking {
        val lib = library()
        lib.refresh()
        catalogJson = "{\"format\":\"yorisoi-songs\",\"version\":2,\"songs\":[]}"
        catalogEtag = "\"v3\""
        assertFalse(lib.refresh(force = true))
        assertEquals(5, lib.catalog!!.songs.size)
        server.shutdown()
        assertFalse(lib.refresh(force = true))
        assertEquals(5, lib.catalog!!.songs.size)
    }

    @Test
    fun `songs with wrong fields are left out, unknown values dropped`() {
        val bad = song("momiji").apply { put("bytes", 2_000_000) }
        val odd = song("yuki").apply { put("seasons", JSONArray(listOf("winter", "monsoon"))) }
        val parsed = SongCatalog.parse(catalog(bad, odd, song("furusato")))!!
        assertEquals(listOf("yuki", "furusato"), parsed.songs.map { it.id })
        assertEquals(setOf("winter"), parsed.songs.first().seasons)
        assertEquals("紅葉 - Wikipedia（CC BY-SA 4.0）", parsed.songs.first().notesFrom)
        assertNull(parsed.songs.last().composer.died)
    }

    @Test
    fun `a song's note is kept, left out when missing or not one short line`() {
        val songs = SongCatalog.parse(
            catalog(
                song("momiji").apply { put("note", " 明治44年（1911）の小学校の唱歌。") }, song("akatombo"),
                song("yuki").apply { put("note", "雪".repeat(81)) }, song("haru").apply { put("note", "春\nです") },
                song("furusato").apply { put("note", JSONObject.NULL) },
            ),
        )!!.songs
        assertEquals(listOf("明治44年（1911）の小学校の唱歌。", null, null, null, null), songs.map { it.note })
    }

    @Test
    fun `in English a song goes by its title in Latin letters, when written`() {
        val (yuki, haru, momiji) = SongCatalog.parse(
            catalog(song("yuki").apply { put("title", "雪"); put("romaji", "Yuki") }, song("haru"), song("momiji").apply { put("romaji", "もみじ") }),
        )!!.songs
        assertEquals("Yuki", yuki.titleIn(AppLanguage.EN))
        listOf(AppLanguage.JA, AppLanguage.ZH_HANS, AppLanguage.KO).forEach { assertEquals("雪", yuki.titleIn(it)) }
        assertEquals("haru", haru.titleIn(AppLanguage.EN))
        assertNull(momiji.romaji)
    }

    @Test
    fun `seasons by the month`() {
        assertEquals("winter", SongSeason.of(12))
        assertEquals("winter", SongSeason.of(2))
        assertEquals("spring", SongSeason.of(3))
        assertEquals("summer", SongSeason.of(8))
        assertEquals("autumn", SongSeason.of(11))
        assertEquals("spring", SongSeason.next("winter"))
        assertEquals("winter", SongSeason.next("autumn"))
    }
}
