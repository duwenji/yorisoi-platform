package io.github.duwenji.yorisoi.kit.agent.tools

import io.github.duwenji.yorisoi.core.agent.ResultBook
import io.github.duwenji.yorisoi.core.agent.ResultRole
import io.github.duwenji.yorisoi.core.web.ExclusionList
import io.github.duwenji.yorisoi.core.web.ReadPolicy
import io.github.duwenji.yorisoi.core.web.Source
import io.github.duwenji.yorisoi.core.web.SourceKind
import io.github.duwenji.yorisoi.core.web.SourceRead
import io.github.duwenji.yorisoi.kit.calendar.KoyomiFact
import io.github.duwenji.yorisoi.kit.calendar.KoyomiKind
import io.github.duwenji.yorisoi.kit.calendar.Relation
import io.github.duwenji.yorisoi.kit.calendar.SeasonObsFile
import io.github.duwenji.yorisoi.kit.web.FileStore
import io.github.duwenji.yorisoi.kit.web.HintCache
import io.github.duwenji.yorisoi.kit.web.PageFetcher
import io.github.duwenji.yorisoi.kit.web.WebHttp
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.time.Duration
import java.time.Instant
import java.time.LocalDate

class StandardToolsTest {
    @get:Rule val tmp = TemporaryFolder()
    private lateinit var server: MockWebServer
    private val today = LocalDate.of(2026, 11, 22)
    private var hintCalls = 0
    private var hintUser = ""

    @Before
    fun setUp() {
        server = MockWebServer()
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse = when (request.path) {
                "/robots.txt" -> MockResponse().setResponseCode(404)
                "/news/" -> MockResponse().setHeader("Content-Type", "text/html").setBody(
                    """<html><title>お知らせ一覧</title><main><a href="/news/1.html">越前水仙の出荷</a><a href="https://other.example/x">よそ</a></main></html>""")
                "/news/1.html" -> MockResponse().setHeader("Content-Type", "text/html").setBody(
                    """<html><title>越前水仙</title><main><p>11月下旬から越前水仙の出荷が始まります。</p><p>更新日：2026年11月20日</p></main></html>""")
                else -> MockResponse().setResponseCode(404)
            }
        }
        server.start()
    }

    @After
    fun tearDown() = server.shutdown()

    private fun tools(policy: AgentPolicy, input: PrepInput, exclusion: ExclusionList? = ExclusionList.parse("""{"version":1,"entries":[]}""")): StandardTools {
        val http = WebHttp("SanpoGuide/1.16.0")
        val fetcher = PageFetcher(http, FileStore(tmp.newFolder(), 20_000_000), retryPause = Duration.ZERO)
        return StandardTools(input, policy, ReadPolicy(exclusion), fetcher, HintCache(FileStore(tmp.newFolder(), 1_000_000)), { _, user ->
            hintCalls++
            hintUser = user
            assertTrue("the page text goes to the hint maker", user.contains("越前水仙の出荷が始まります"))
            "- [1] 11月下旬から越前水仙の出荷が始まる"
        }, place = "福井市")
    }

    private val ledgerSource
        get() = Source("fukui", "福井市", SourceKind.MUNICIPALITY, "182010", listOf(SourceRead(server.url("/news/").toString(), feed = false, title = "お知らせ")), setOf("livelihood", "events"))

    @Test
    fun `the facts taken before the preparation follow the channel's policy`() {
        val koyomi = listOf(
            KoyomiFact("s", KoyomiKind.SEKKI, "小雪", "しょうせつ", today, Relation.Today, "雪が降り始めるころ"),
            KoyomiFact("h", KoyomiKind.HOLIDAY, "勤労感謝の日", null, today, Relation.Today, "勤労をたつとび、生産を祝い、国民たがいに感謝しあう日として、国民の祝日に関する法律が定める祝日"),
            KoyomiFact("r", KoyomiKind.ROKUYOU, "仏滅", null, today, Relation.Today, "六曜"),
        )
        val obs = SeasonObsFile.parse("""{"season":"2027","attribution":"気象庁","observations":[{"kind":"first-snow","date":"2026-11-22","place":"福井地方気象台","prefecture":"18","fromNormal":-11,"fromLastYear":-11}]}""")
        val book = ResultBook()
        val text = tools(AgentPolicy(setOf("calendar", "season", "livelihood"), calendarSkip = setOf(KoyomiKind.ROKUYOU)), PrepInput(today, "18", koyomi = koyomi, seasonObs = obs)).prefetch(book)
        assertTrue(text.contains("R1 今日 11月22日は小雪"))
        assertFalse("rokuyou skipped", text.contains("仏滅"))
        assertTrue("a long note is cut at a 「、」, not mid-word", text.contains("今日 11月22日は勤労感謝の日（勤労をたつとび、生産を祝い、国民たがいに感謝しあう日として）"))
        assertTrue("an observation says how it stands to the day", text.contains("福井地方気象台で 今日 11月22日に初雪を観測"))
        assertFalse("no events scene", text.contains("## 催し"))
        assertEquals(setOf("calendar", "season_obs"), book.all.map { it.tool }.toSet())

        val noCalendar = tools(AgentPolicy(setOf("livelihood")), PrepInput(today, "18", koyomi = koyomi)).prefetch(ResultBook())
        assertFalse(noCalendar.contains("小雪"))
    }

    @Test
    fun `the weather, the events and the spots come as the tools' own facts, under the channel's spots`() = runBlocking {
        val input = PrepInput(
            today, "18",
            weather = PrepWeather("くもり", 9.6, sunsetAt = Instant.parse("2026-11-22T07:40:00Z").toEpochMilli()),
            events = listOf(PrepEvent("秋のライトアップ", "養浩館庭園", today, LocalDate.of(2026, 11, 29), "福井市")),
            spots = listOf(
                PrepSpot("w1", "フクイサウルス", "artwork", 120, "北西"),
                PrepSpot("n1", "養浩館庭園", "garden", 640, "北", side = "ahead"),
            ),
        )
        val t = tools(AgentPolicy(setOf("season", "events", "spot"), spotsSkip = setOf("artwork")), input)
        val book = ResultBook()
        val text = t.prefetch(book)
        assertTrue(text.contains("今はくもり、気温 9 度、日の入り 16時40分"))
        assertTrue(text.contains("〜11月29日 養浩館庭園で秋のライトアップ"))
        assertEquals("福井市", book.all.single { it.tool == "local_events" }.origin?.name)
        val spots = t.run("nearby_spots", JSONObject("""{"ahead":true}"""), book)
        assertTrue(spots.text.contains("S1 養浩館庭園（garden）、北に約 600 m"))
        assertFalse("a skipped category is left out", t.run("nearby_spots", JSONObject("{}"), book).text.contains("フクイサウルス"))
    }

    @Test
    fun `a source's list gives links, a link gives hints, and the preparer never sees the page`() = runBlocking {
        val t = tools(AgentPolicy(setOf("livelihood")), PrepInput(today, "18", sources = listOf(ledgerSource)))
        assertTrue(t.sourceList().startsWith("P1 福井市 お知らせ（市区町村）"))
        val book = ResultBook()
        val list = t.run("read_page", JSONObject("""{"ids":["P1"]}"""), book)
        assertTrue(list.text.contains("L1 越前水仙の出荷"))
        assertFalse("other sites are not offered", list.text.contains("よそ"))
        assertTrue(list.results.all { it.role == ResultRole.LINKS || it.role == ResultRole.EMPTY_PAGE })

        val page = t.run("read_page", JSONObject("""{"ids":["L1"]}"""), book)
        assertEquals(1, hintCalls)
        val hint = page.results.single { it.role == ResultRole.FACT }
        assertEquals("11月下旬から越前水仙の出荷が始まる", hint.text)
        assertEquals("municipality", hint.origin?.kind)
        assertEquals("2026-11-20", hint.origin?.date)
        assertFalse("the page's own text is not in the answer", page.text.contains("始まります。"))

        t.run("read_page", JSONObject("""{"ids":["L1"]}"""), book)
        assertEquals("the hints are kept", 1, hintCalls)
        assertTrue(t.run("read_page", JSONObject("""{"ids":["P9"]}"""), book).text.contains("番号がありません"))
    }

    @Test
    fun `without an exclusion list ever fetched, links are not followed, and web off reads nothing`() = runBlocking {
        val t = tools(AgentPolicy(setOf("livelihood")), PrepInput(today, "18", sources = listOf(ledgerSource)), exclusion = null)
        t.sourceList()
        val book = ResultBook()
        assertFalse(t.run("read_page", JSONObject("""{"ids":["P1"]}"""), book).text.contains("L1"))
        val off = tools(AgentPolicy(setOf("livelihood"), web = false), PrepInput(today, "18", sources = listOf(ledgerSource)))
        assertEquals("なし", off.sourceList())
        assertEquals("ページは読めません", off.run("read_page", JSONObject("""{"ids":["P1"]}"""), ResultBook()).text)
    }

    @Test
    fun `the spots come with their one line, and the areas with numbers for materials`() = runBlocking {
        val input = PrepInput(
            today, "13",
            spots = listOf(PrepSpot("node/1", "高木神社", "神社", 300, "北", oneLine = "高木神社は、東京都墨田区押上にある神社。")),
            areas = listOf(PrepArea("way/10", "曳舟川", "川")),
            materials = listOf(
                MaterialText(null, null, "曳舟川は、江戸時代に本所上水として開かれた。" + "とても長い文で、六十字を超えるので途中で切らずに外すことになる、川の流れと周りの町の移り変わりと、舟の行き来と人々の暮らしについての、たいへん詳しい説明である。" + "のちに舟で人を引く川になった。", "曳舟川", reference = true, areaId = "way/10", url = "https://ja.wikipedia.org/wiki/x"),
                MaterialText("node/1", null, "境内の銀杏の下で、旅の僧が休んだと伝わる。", "高木神社 (墨田区)", reference = true, legend = true),
            ),
        )
        val t = tools(AgentPolicy(setOf("spot", "story")), input)
        val book = ResultBook()
        val near = t.run("nearby_spots", JSONObject("{}"), book)
        assertTrue(near.text.contains("S1 高木神社（神社）、北に約 300 m"))
        val line = near.results.single { it.text == "高木神社は、東京都墨田区押上にある神社。" }
        assertEquals(StandardTools.REFERENCE_KIND, line.origin?.kind)
        assertEquals(ResultRole.LINKS, near.results.single { it.text == "A1 曳舟川（川）" }.role)
        assertFalse("no site outside a spot's preparation", near.text.contains("公式サイト"))

        val river = t.run("materials", JSONObject("""{"area":"A1"}"""), book)
        assertEquals(listOf("曳舟川は、江戸時代に本所上水として開かれた。", "のちに舟で人を引く川になった。"), river.results.map { it.text })
        assertEquals("曳舟川", river.results[0].origin?.name)
        val legend = t.run("materials", JSONObject("""{"spot":"S1"}"""), book).results.single()
        assertEquals(StandardTools.LEGEND_KIND, legend.origin?.kind)

        val none = tools(AgentPolicy(setOf("spot", "story"), references = false), input)
        val plain = none.run("nearby_spots", JSONObject("{}"), ResultBook())
        assertFalse(plain.text.contains("押上にある神社") || plain.text.contains("曳舟川"))
        assertTrue(none.run("materials", JSONObject("""{"spot":"S1"}"""), ResultBook()).results.isEmpty())
    }

    @Test
    fun `in a spot's preparation its official site may be read, two pages at most, and a shop's is not offered`() = runBlocking {
        val site = server.url("/news/").toString()
        val input = PrepInput(
            today, "18", forSpot = true,
            spots = listOf(PrepSpot("node/1", "養浩館", "庭園", 300, "北", site = site), PrepSpot("node/2", "菓子店", "お店", 100, "南", site = site)),
        )
        val t = tools(AgentPolicy(setOf("spot")), input)
        val book = ResultBook()
        val near = t.run("nearby_spots", JSONObject("{}"), book)
        assertTrue(near.text.contains("S1 養浩館（庭園）、北に約 300 m 公式サイト W1"))
        assertFalse(near.text.contains("公式サイト W2"))
        assertTrue(t.run("read_page", JSONObject("""{"ids":["W1"]}"""), book).text.contains("L1 越前水仙の出荷"))
        val hint = t.run("read_page", JSONObject("""{"ids":["L1"]}"""), book).results.single { it.role == ResultRole.FACT }
        assertEquals(StandardTools.SITE_KIND, hint.origin?.kind)
        assertTrue(t.run("read_page", JSONObject("""{"ids":["L1"]}"""), book).text.contains("2 ページ読みました"))
    }

    @Test
    fun `bridges and stations give their sites too, and the shop headed for gives its own, read for facts only (A-58・A-59)`() = runBlocking {
        val site = server.url("/news/").toString()
        val input = PrepInput(
            today, "18", forSpot = true, destination = "node/3",
            spots = listOf(
                PrepSpot("node/1", "九十九橋", "橋", 300, "北", site = site), PrepSpot("node/2", "福井駅", "駅", 400, "西", site = site),
                PrepSpot("node/3", "羽二重餅の店", "お店", 100, "南", site = site), PrepSpot("node/4", "菓子店", "お店", 120, "東", site = site),
            ),
        )
        val t = tools(AgentPolicy(setOf("spot")), input)
        val book = ResultBook()
        val near = t.run("nearby_spots", JSONObject("{}"), book).text
        assertTrue(near.contains("九十九橋（橋）、北に約 300 m 公式サイト W1"))
        assertTrue(near.contains("福井駅（駅）、西に約 400 m 公式サイト W2"))
        assertTrue(near.contains("羽二重餅の店（お店）、南に約 100 m 公式サイト W3"))
        assertFalse("only the shop headed for", near.contains("W4"))
        t.run("read_page", JSONObject("""{"ids":["W3"]}"""), book)
        val hint = t.run("read_page", JSONObject("""{"ids":["L1"]}"""), book).results.single { it.role == ResultRole.FACT }
        assertEquals(StandardTools.SHOP_SITE_KIND, hint.origin?.kind)
        assertTrue("the hint maker is told it is a shop's site", hintUser.contains("（お店の公式サイト）"))
        assertTrue(StandardTools.readsSite(input.spots[2], input, web = true))
        assertFalse(StandardTools.readsSite(input.spots[2], input, web = false))
        assertFalse(StandardTools.readsSite(input.spots[3], input, web = true))
    }

    @Test
    fun `the spot's own line and its official site's hints are taken before the preparation (A-55・A-59)`() = runBlocking {
        val input = PrepInput(
            today, "18", forSpot = true, destination = "node/3",
            spots = listOf(
                PrepSpot("node/1", "九十九橋", "橋", 300, "北"),
                PrepSpot("node/3", "羽二重餅の店", "お店", 100, "南", site = server.url("/news/1.html").toString()),
            ),
        )
        val t = tools(AgentPolicy(setOf("spot")), input)
        val book = ResultBook()
        val text = t.prefetchSpot("node/3", book)
        assertTrue(text, text.contains("S1 羽二重餅の店（お店）、公式サイト W1"))
        assertTrue(text, text.contains("11月下旬から越前水仙の出荷が始まる"))
        val hint = book["R2"]!!
        assertEquals("read_page", hint.tool)
        assertEquals(StandardTools.SHOP_SITE_KIND, hint.origin?.kind)
        // The spots around go on from S2; the site isn't read again.
        val near = t.run("nearby_spots", JSONObject("{}"), book).text
        assertTrue(near, near.contains("S2 九十九橋（橋）"))
        assertEquals(1, hintCalls)
        // No site, or pages not to be read: the line alone. A spot not around: nothing.
        assertFalse(t.prefetchSpot("node/1", ResultBook()).contains("公式サイト"))
        val off = tools(AgentPolicy(setOf("spot"), web = false), input).prefetchSpot("node/3", ResultBook())
        assertTrue(off, off.contains("S1 羽二重餅の店（お店）") && !off.contains("公式サイト"))
        assertEquals("", t.prefetchSpot("node/9", ResultBook()))
    }

    @Test
    fun `a shop's website on a listing or review site isn't its own (A-59)`() {
        assertEquals("https://kiyomura.co.jp/", StandardTools.shopSiteOf(" https://kiyomura.co.jp/ "))
        assertNull(StandardTools.shopSiteOf("https://tabelog.com/tokyo/A1311/A131102/13000000/"))
        assertNull(StandardTools.shopSiteOf("https://r.gnavi.co.jp/abc123/"))
        assertNull(StandardTools.shopSiteOf("https://www.hotpepper.jp/strJ000000000/"))
        assertNull(StandardTools.shopSiteOf("https://www.instagram.com/shop/"))
        assertNull(StandardTools.shopSiteOf("javascript:alert(1)"))
        assertNull(StandardTools.shopSiteOf(null))
        assertEquals("https://mytabelog.com/", StandardTools.shopSiteOf("https://mytabelog.com/"))
    }
}
