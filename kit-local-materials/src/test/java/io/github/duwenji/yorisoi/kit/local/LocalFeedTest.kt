package io.github.duwenji.yorisoi.kit.local

import io.github.duwenji.yorisoi.core.text.AppLanguage
import io.github.duwenji.yorisoi.core.text.Languages
import io.github.duwenji.yorisoi.kit.geo.Geohash
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.time.Duration
import java.time.Instant

class LocalFeedTest {
    @get:Rule val tmp = TemporaryFolder()

    // Yanaka, Tokyo.
    private val lat = 35.7275
    private val lon = 139.7671
    private val here7 = Geohash.encode(lat, lon, 7)
    private val here6 = Geohash.encode(lat, lon, 6)
    private var now = Instant.parse("2026-10-31T03:00:00Z") // 12:00 in Japan
    private var settings = LocalSettings(listenNotes = true, listenStudios = true, explained = true, termsVersion = 1)
    private lateinit var api: FakeApi
    private lateinit var memory: LocalMemory
    private lateinit var feed: LocalFeed

    private class FakeApi : LocalApi {
        var list = CellList(emptyList(), emptyList(), Instant.EPOCH, 300)
        val asked = mutableListOf<Pair<List<String>, Pair<Boolean, Set<StudioKind>>>>()
        val sent = mutableListOf<Triple<List<Ref>, List<Ref>, List<String>>>()
        var fail: LocalException? = null

        override suspend fun cells(cells: List<String>, notes: Boolean, studios: Set<StudioKind>): CellList {
            asked += cells to (notes to studios)
            fail?.let { throw it }
            return list
        }

        override suspend fun reactions(heard: List<Ref>, opened: List<Ref>, liked: List<String>) {
            fail?.let { throw it }
            sent += Triple(heard, opened, liked)
        }
    }

    @Before
    fun setUp() {
        api = FakeApi()
        memory = LocalMemory(File(tmp.root, "studio.json"))
        feed = newFeed()
    }

    private fun newFeed(ads: Boolean = false, clips: ClipFetcher? = null) = LocalFeed(api, memory, clips, { settings }, { now }, ads)

    private fun note(id: String, cell: String = here7, mine: Boolean = false, spot: String? = null) =
        Note(id, "一言$id", cell, spot, now.plus(Duration.ofHours(24)), mine)

    private fun studio(id: String, cells: List<String> = listOf(here6), hours: Hours? = null, audio: StudioAudio? = null, endsIn: Duration = Duration.ofDays(2)) =
        Studio(id, "谷中銀座商店会", "event", "お知らせ$id", audio, cells, now.minus(Duration.ofHours(1)), now.plus(endsIn), hours)

    /** What the shorthand cues read in turn: a studio first, then a note. */
    private suspend fun LocalFeed.next(): Reading? = nextStudio() ?: nextNote()

    private fun pass(minutes: Long) {
        now = now.plus(Duration.ofMinutes(minutes))
    }

    @Test
    fun `asks for the nine cells around, and only the kinds the user listens to`() = runBlocking {
        settings = settings.copy(listenStudios = false)
        feed.onLocation(lat, lon)
        val (cells, kinds) = api.asked.single()
        assertEquals(9, cells.size)
        assertTrue(here6 in cells)
        assertEquals(true to emptySet<StudioKind>(), kinds)
    }

    @Test
    fun `asks for paid studios only in an app that takes them (REQ-STUDIO D-35)`() = runBlocking {
        feed.onLocation(lat, lon)
        newFeed(ads = true).onLocation(lat, lon)
        assertEquals(listOf(setOf(StudioKind.OPEN, StudioKind.DESIGNATED), StudioKind.entries.toSet()), api.asked.map { it.second.second })
    }

    @Test
    fun `a studio for some publishers is read only in their channels, and not counted elsewhere (AC-19, V-15)`() = runBlocking {
        api.list = CellList(emptyList(), listOf(studio("P1").copy(publishers = setOf("sg1a"))), now, 300)
        feed.onLocation(lat, lon)
        assertNull(feed.nextStudio())
        assertNull(feed.nextStudio(publishers = setOf("sg1b")))
        feed.finish()
        assertTrue(api.sent.isEmpty())
        // A publisher that moved to a new key keeps the ids it had.
        assertEquals("P1", feed.nextStudio(publishers = setOf("sg1new", "sg1a"))!!.studio.id)
    }

    @Test
    fun `a paid studio says so first in every language, and needs its publishers and an app that takes ads`() = runBlocking {
        val paid = studio("P1").copy(publishers = setOf("sg1a"), ad = true)
        api.list = CellList(emptyList(), listOf(paid, studio("P2").copy(ad = true)), now, 300)
        feed.onLocation(lat, lon)
        assertNull(feed.nextStudio(publishers = setOf("sg1a")))
        val taking = newFeed(ads = true).also { it.onLocation(lat, lon) }
        assertEquals("広告です。谷中銀座商店会からのお知らせです。お知らせP1", taking.nextStudio(publishers = setOf("sg1a"))!!.spoken)
        // P2 names nobody: it isn't read at all.
        assertNull(taking.nextStudio(publishers = setOf("sg1a")))
        val first = mapOf(AppLanguage.EN to "This is an advertisement.", AppLanguage.ZH_HANS to "以下是广告。", AppLanguage.KO to "광고입니다.")
        try {
            for ((language, words) in first) {
                Languages.current = language
                assertTrue(Reading.OfStudio(paid, null, silent = true).spoken.startsWith(words))
            }
        } finally {
            Languages.current = AppLanguage.JA
        }
    }

    @Test
    fun `paid and unpaid studios share the hour's two, in an order that doesn't look at the money (AC-23)`() = runBlocking {
        val mine = setOf("sg1a")
        api.list = CellList(
            emptyList(),
            listOf(
                studio("PAID", endsIn = Duration.ofDays(3)).copy(publishers = mine, ad = true),
                studio("FREE", endsIn = Duration.ofDays(2)),
                studio("LATER", endsIn = Duration.ofDays(4)),
            ),
            now, 300,
        )
        val feed = newFeed(ads = true).also { it.onLocation(lat, lon) }
        assertEquals(listOf("FREE", "PAID", null), List(3) { feed.nextStudio(publishers = mine)?.studio?.id })
    }

    @Test
    fun `fetches the audio of studios the channel can't read too (V-14)`() = runBlocking {
        val clip = StudioAudio("https://a/p.m4a", 10.0, 1000, "audio/mp4", "ab")
        api.list = CellList(emptyList(), listOf(studio("P1", audio = clip).copy(publishers = setOf("sg1b"))), now, 300)
        val fetched = mutableListOf<StudioAudio>()
        val feed = newFeed { fetched += it; null }
        feed.onLocation(lat, lon)
        assertNull(feed.nextStudio(publishers = setOf("sg1a")))
        assertEquals(listOf(clip), fetched)
    }

    @Test
    fun `asks again only when the cells change or the studio's wait has passed`() = runBlocking {
        feed.onLocation(lat, lon)
        feed.onLocation(lat, lon)
        assertEquals(1, api.asked.size)
        pass(5)
        feed.onLocation(lat, lon)
        assertEquals(2, api.asked.size)
        feed.onLocation(lat + 0.02, lon)
        assertEquals(3, api.asked.size)
    }

    @Test
    fun `asks for nothing when the user listens to neither`() = runBlocking {
        settings = settings.copy(listenNotes = false, listenStudios = false)
        feed.onLocation(lat, lon)
        assertTrue(api.asked.isEmpty())
        assertNull(feed.next())
    }

    @Test
    fun `reads a studio first, then notes, each once, and not my own`() = runBlocking {
        api.list = CellList(listOf(note("N1"), note("N2", mine = true), note("N3", spot = "夕やけだんだん")), listOf(studio("P1")), now, 300)
        feed.onLocation(lat, lon)
        val first = feed.next() as Reading.OfStudio
        assertEquals("谷中銀座商店会からのお知らせです。お知らせP1", first.spoken)
        assertEquals("この辺りを通った人の一言です。一言N1", feed.next()!!.spoken)
        assertEquals("夕やけだんだんのそばで、この辺りを通った人の一言です。一言N3", feed.next()!!.spoken)
        assertNull(feed.next())
        assertEquals(3, feed.heard.value.size)
    }

    @Test
    fun `reads notes in the cells around, not farther`() = runBlocking {
        val next7 = LocalFeed.around(lat, lon, 7).first { it != here7 }
        val far7 = Geohash.encode(lat + 0.01, lon, 7)
        api.list = CellList(listOf(note("FAR", cell = far7), note("NEXT", cell = next7)), emptyList(), now, 300)
        feed.onLocation(lat, lon)
        assertEquals("NEXT", (feed.next() as Reading.OfNote).note.id)
        assertNull(feed.next())
    }

    @Test
    fun `keeps to ten notes and two studios an hour`() = runBlocking {
        api.list = CellList((1..12).map { note("N$it") }, (1..3).map { studio("P$it") }, now, 300)
        feed.onLocation(lat, lon)
        val read = generateSequence { runBlocking { feed.next() } }.toList()
        assertEquals(2, read.count { it is Reading.OfStudio })
        assertEquals(10, read.count { it is Reading.OfNote })
        pass(61)
        feed.onLocation(lat, lon)
        assertTrue(feed.next() is Reading.OfStudio)
    }

    @Test
    fun `reads a studio once a day, within its hours, and not in other cells`() = runBlocking {
        val other6 = Geohash.encode(lat + 0.02, lon, 6)
        api.list = CellList(emptyList(), listOf(studio("P1"), studio("EVE", hours = Hours("18:00", "21:00")), studio("AWAY", cells = listOf(other6))), now, 300)
        feed.onLocation(lat, lon)
        assertEquals("P1", (feed.next() as Reading.OfStudio).studio.id)
        assertNull(feed.next())
        pass(7 * 60) // 19:00 in Japan
        feed.onLocation(lat, lon)
        assertEquals("EVE", (feed.next() as Reading.OfStudio).studio.id)
        pass(16 * 60) // the next day, 11:00
        feed.onLocation(lat, lon)
        assertEquals("P1", (feed.next() as Reading.OfStudio).studio.id)
    }

    @Test
    fun `remembers what was read across walks`() = runBlocking {
        api.list = CellList(listOf(note("N1")), emptyList(), now, 300)
        feed.onLocation(lat, lon)
        feed.next()
        val later = LocalFeed(api, LocalMemory(File(tmp.root, "studio.json")), null, { settings }, { now })
        later.onLocation(lat, lon)
        assertNull(later.next())
    }

    @Test
    fun `sends reactions at the end, and keeps them when it can't`() = runBlocking {
        api.list = CellList(listOf(note("N1")), listOf(studio("P1")), now, 300)
        feed.onLocation(lat, lon)
        val p = feed.next()!!
        val n = feed.next() as Reading.OfNote
        feed.opened(p)
        feed.like(n.note)
        feed.like(n.note)
        api.fail = LocalException("network", "x")
        feed.finish()
        assertTrue(api.sent.isEmpty())
        api.fail = null
        newFeed().start()
        val (heard, opened, liked) = api.sent.single()
        assertEquals(listOf(Ref.studio("P1"), Ref.note("N1")), heard)
        assertEquals(listOf(Ref.studio("P1")), opened)
        assertEquals(listOf("N1"), liked)
        newFeed().start()
        assertEquals(1, api.sent.size)
    }

    @Test
    fun `counts a studio with the channel that read it, once a request, across restarts`() = runBlocking {
        api.list = CellList(emptyList(), listOf(studio("P1", endsIn = Duration.ofDays(5))), now, 300)
        feed.onLocation(lat, lon)
        feed.nextStudio(channel = "sc1x/tokyo-guide")
        pass(24 * 60) // still unsent the next day, when another channel reads it
        feed.nextStudio(channel = Ref.BUILTIN)
        newFeed().start()
        assertEquals(listOf(Ref.studio("P1", Ref.BUILTIN)), api.sent.single().first)

        feed = newFeed()
        feed.onLocation(lat, lon)
        pass(24 * 60)
        feed.nextStudio(channel = "sc1x/tokyo-guide")
        val later = LocalFeed(api, LocalMemory(File(tmp.root, "studio.json")), null, { settings }, { now })
        later.start()
        assertEquals(listOf(Ref.studio("P1", "sc1x/tokyo-guide")), api.sent.last().first)
    }

    @Test
    fun `fetches a studio's audio with the list and hands it out`() = runBlocking {
        val clip = File(tmp.root, "ab.m4a").apply { writeText("x") }
        val audio = StudioAudio("https://a/p.m4a", 24.0, 196000, "audio/mp4", "ab")
        api.list = CellList(emptyList(), listOf(studio("P1", audio = audio)), now, 300)
        val fetched = mutableListOf<String>()
        val withClips = newFeed { a -> fetched += a.url; clip }
        withClips.onLocation(lat, lon)
        assertEquals(listOf("https://a/p.m4a"), fetched)
        assertEquals(clip, (withClips.next() as Reading.OfStudio).audio)
    }

    @Test
    fun `goes on with the last list when the studio fails, and drops it when paused`() = runBlocking {
        api.list = CellList(listOf(note("N1"), note("N2")), emptyList(), now, 300)
        feed.onLocation(lat, lon)
        feed.next()
        pass(6)
        api.fail = LocalException("too_many_requests", "x")
        feed.onLocation(lat, lon)
        assertEquals("N2", (feed.next() as Reading.OfNote).note.id)
        api.list = CellList(listOf(note("N3")), emptyList(), now, 300)
        pass(6)
        api.fail = LocalException("local_paused", "x")
        feed.onLocation(lat, lon)
        assertNull(feed.next())
    }

    @Test
    fun `knows the hours and the day in Japan`() {
        assertEquals("2026-11-01", LocalFeed.dayOf(Instant.parse("2026-10-31T15:30:00Z")))
        assertTrue(LocalFeed.withinHours(Hours("10:00", "18:00"), Instant.parse("2026-10-31T01:00:00Z")))
        assertTrue(!LocalFeed.withinHours(Hours("10:00", "18:00"), Instant.parse("2026-10-31T09:00:00Z")))
        assertTrue(LocalFeed.withinHours(null, Instant.parse("2026-10-31T20:00:00Z")))
    }

    // ---- another language than the app's (REQ-LANGUAGES D-9) ----

    private fun english(id: String) = studio(id).copy(text = "The evening market opens at five today.")

    private fun inEnglish(test: suspend () -> Unit) {
        Languages.current = AppLanguage.EN
        try {
            runBlocking { test() }
        } finally {
            Languages.current = AppLanguage.JA
        }
    }

    @Test
    fun `a studio in another language is a card without voice or audio, and isn't counted as heard`() = inEnglish {
        val a = StudioAudio("https://x/a.m4a", 10.0, 1000, "audio/mp4", "00")
        api.list = CellList(emptyList(), listOf(studio("JA", audio = a)), now, 300)
        feed = newFeed { File(tmp.root, "a.m4a") }
        feed.onLocation(lat, lon)
        val card = feed.nextStudio()!!
        assertTrue(card.silent)
        assertNull(card.audio)
        pass(11)
        assertNull(feed.nextStudio()) // Once a day, as one read out.
        feed.opened(card)
        feed.finish()
        val (heard, opened, _) = api.sent.single()
        assertTrue(heard.isEmpty())
        assertEquals(listOf(Ref.studio("JA")), opened)
    }

    @Test
    fun `one that can be read goes first, and cards don't use up the hour's readings`() = inEnglish {
        api.list = CellList(emptyList(), listOf(studio("JA1"), studio("JA2"), english("EN1"), english("EN2"), english("EN3")), now, 300)
        feed.onLocation(lat, lon)
        assertEquals("EN1" to false, feed.nextStudio()!!.let { it.studio.id to it.silent })
        assertEquals("EN2" to false, feed.nextStudio()!!.let { it.studio.id to it.silent })
        assertEquals("JA1" to true, feed.nextStudio()!!.let { it.studio.id to it.silent })
        assertNull(feed.nextStudio()) // The next card waits.
        pass(11)
        assertEquals("JA2" to true, feed.nextStudio()!!.let { it.studio.id to it.silent })
        pass(50)
        assertEquals("EN3" to false, feed.nextStudio()!!.let { it.studio.id to it.silent })
    }

    @Test
    fun `notes in another language are cards too, one in ten minutes with the studios'`() = inEnglish {
        api.list = CellList(listOf(note("N1"), note("N2")), emptyList(), now, 300)
        feed.onLocation(lat, lon)
        assertTrue(feed.nextNote()!!.silent)
        assertNull(feed.nextNote())
        pass(11)
        assertEquals("N2", feed.nextNote()!!.note.id)
        feed.finish()
        assertTrue(api.sent.isEmpty())
    }

    @Test
    fun `a spot's cue gets no card, so its next candidate speaks`() = inEnglish {
        api.list = CellList(listOf(note("N1")), listOf(studio("JA")), now, 300)
        feed.onLocation(lat, lon)
        assertNull(feed.nextStudio(near = LocalFeed.Near(lat, lon)))
        assertNull(feed.nextNote(near = LocalFeed.Near(lat, lon)))
    }
}
