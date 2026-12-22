package io.github.duwenji.yorisoi.kit.geo

import kotlinx.coroutines.runBlocking
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** The 参考の文章 from the operator's tiles (API-SPOT-TILES AP-14〜AP-16, REQ-SPOT-REFERENCES F-14・F-15, REQ-RICH-TALK F-14). */
class RefsTilesTest {
    @get:Rule
    val folder = TemporaryFolder()

    private var clock = 1_800_000_000_000L

    /** The tile the point lies in has texts; the others around it have none (404). */
    private val here = Geohash.encode(35.0, 139.0, 5)

    private var down = false
    private val requests = mutableListOf<String>()

    private val http = OkHttpClient.Builder().addInterceptor { chain ->
        val request = chain.request()
        val builder = Response.Builder().request(request).protocol(Protocol.HTTP_1_1)
        val path = request.url.encodedPath
        requests += path
        val hash = path.substringAfterLast('/').removeSuffix(".json")
        when {
            down -> builder.code(500).message("Error").body("".toResponseBody(null)).build()
            !path.startsWith("/v1/refs/") || hash != here -> builder.code(404).message("Not Found").body("".toResponseBody(null)).build()
            request.header("If-None-Match") == "\"1\"" -> builder.code(304).message("Not Modified").body("".toResponseBody(null)).build()
            else -> builder.code(200).message("OK").header("ETag", "\"1\"").body(tile(hash).toResponseBody("application/json".toMediaType())).build()
        }
    }.build()

    private fun ref(source: String, part: String, text: String, license: String = "CC-BY-SA-4.0") =
        """{"source":"$source","part":"$part","text":"$text","title":"高木神社 (墨田区)","publisher":"Wikipedia","url":"https://ja.wikipedia.org/wiki/x","license":"$license","retrieved":"2026-12-13"}"""

    private fun tile(hash: String) = """{"format":"yorisoi-spot-refs","version":1,"layer":"refs","tile":"$hash","generatedAt":"2026-12-13T03:10:44Z",
        "license":"CC-BY-SA-4.0","attribution":"…","notices":{"CC-BY-SA-4.0":"…"},
        "spots":{
          "node/1":[${ref("municipal-heritage", "summary", "区指定史跡。応仁2年に創建されたと伝わる神社で、第六天社と呼ばれた。", "CC-BY-4.0")},
                    ${ref("wikipedia", "summary", "高木神社は、東京都墨田区押上にある神社。旧社格は村社。")},
                    ${ref("wikipedia", "legend", "境内の銀杏には言い伝えがある。")},
                    ${ref("someday", "summary", "知らない情報源の文。")}],
          "node/2":[${ref("municipal-tourism", "summary", "区内でいちばん古い寺として知られ、山門は江戸時代のもの。参道には古い石灯籠が並ぶ。", "CC-BY-4.0")}],
          "node/4":[${ref("municipal-park", "summary", "開設 1931年。面積 12000 平方メートル。川沿いの桜並木で知られる公園。", "CC-BY-4.0")},
                    ${ref("osm-board", "summary", "この橋は関東大震災の復興事業として昭和五年に架けられたもので、当時の姿を今に伝えています。", "ODbL-1.0")}],
          "node/3":[${ref("wikipedia", "summary", "とても長い最初の文で、六十字を超えるので一言には使えず、ほかにも使える文がひとつもないので、このスポットには一言がないことになるような、とても長い文である。")}]
        },
        "areas":[
          {"id":"way/10","name":"曳舟川","kind":"river","points":[35.0,139.001,35.002,139.001],"refs":[${ref("wikipedia", "history", "江戸時代に本所上水として開かれた。")}]},
          {"id":"node/20","name":"どこか","kind":"island","points":[35.0,139.0],"refs":[${ref("wikipedia", "summary", "知らない種類。")}]},
          {"id":"node/21","name":"位置なし","kind":"town","refs":[${ref("wikipedia", "summary", "位置のない町。")}]}
        ]}"""

    private val cache by lazy { SpotCache(folder.newFolder("spots"), now = { clock }) }

    private fun repository() = SpotRepository(
        OverpassClient(http), cache = cache, now = { clock },
        tiles = SpotTiles("https://tiles.example/", "test/1", http, now = { clock }),
    )

    private val point = LatLon(35.0, 139.0)

    private fun poi(id: String, fromTile: Boolean = true) = Poi(id, "高木神社", 35.0, 139.0, "神社", mapOf("name" to "高木神社"), fromTile = fromTile)

    @Test
    fun `the texts come by spot, without what this version doesn't know`() = runBlocking {
        val refs = repository().references(point)
        assertEquals(
            listOf(SpotRef.Source.MUNICIPAL_HERITAGE, SpotRef.Source.WIKIPEDIA, SpotRef.Source.WIKIPEDIA),
            refs.of(poi("node/1")).map { it.source },
        )
        assertEquals("without a known kind or a position", listOf("曳舟川"), refs.areas.map { it.name })
        assertEquals(AreaRef.Kind.RIVER, refs.areas.single().kind)
        assertEquals(listOf(LatLon(35.0, 139.001), LatLon(35.002, 139.001)), refs.areas.single().points)
        assertTrue(requests.all { it.startsWith("/v1/refs/") })
    }

    /** REQ-SPOT-REFERENCES F-27・F-28. */
    @Test
    fun `a park list's and an information board's texts come too, the board's under ODbL`() = runBlocking {
        val refs = repository().references(point).of(poi("node/4"))
        assertEquals(listOf(SpotRef.Source.MUNICIPAL_PARK, SpotRef.Source.OSM_BOARD), refs.map { it.source })
        assertEquals("ODbL 1.0", refs.last().licenseLabel)
    }

    @Test
    fun `a spot from Overpass has no texts, and its facts carry the tile's`() = runBlocking {
        val refs = repository().references(point)
        assertTrue(refs.of(poi("node/1", fromTile = false)).isEmpty())
        assertEquals(3, SpotFacts.of(poi("node/1"), refs).refs.size)
        assertTrue(SpotFacts.of(poi("node/1")).refs.isEmpty())
    }

    @Test
    fun `the one line is the Wikipedia summary's first sentence, else a municipality's that says enough`() = runBlocking {
        val refs = repository().references(point)
        assertEquals("高木神社は、東京都墨田区押上にある神社。", refs.oneLine(poi("node/1")))
        assertEquals("区内でいちばん古い寺として知られ、山門は江戸時代のもの。", refs.oneLine(poi("node/2")))
        assertNull("over 60 characters", refs.oneLine(poi("node/3")))
        assertNull(refs.oneLine(poi("node/9")))
        assertEquals("応仁2年に創建されたと伝わる神社で、第六天社と呼ばれた。", SpotReferences.firstSentence("区指定史跡。応仁2年に創建されたと伝わる神社で、第六天社と呼ばれた。"))
    }

    @Test
    fun `kept tiles are used without asking, and none can be had is no error`() = runBlocking {
        val spots = repository()
        spots.references(point)
        val asked = requests.size
        assertEquals(4, spots.references(point).spots.size)
        assertEquals(asked, requests.size)
        down = true
        clock += SpotCache.MAX_AGE_MS + 1
        assertTrue(repository().references(point).isEmpty)
    }
}

/** Only the towns, rivers and roads near where one is are talked of (REQ-RICH-TALK F-15, API-SPOT-TILES AP-16). */
class NearAreasTest {
    private val text = listOf(SpotRef(SpotRef.Source.WIKIPEDIA, SpotRef.Part.HISTORY, "文。", "t", "Wikipedia", "https://x", "CC-BY-SA-4.0", "2026-12-13"))

    private fun area(id: String, kind: AreaRef.Kind, vararg points: LatLon) = AreaRef(id, id, kind, text, points.toList())

    /** Asakusa; 神楽坂 is in the tiles around it but some 5 km away. */
    private val here = LatLon(35.7148, 139.7967)
    private val asakusa = area("node/1", AreaRef.Kind.TOWN, LatLon(35.7120, 139.7980))
    private val kagurazaka = area("node/2", AreaRef.Kind.TOWN, LatLon(35.7016, 139.7404))
    private val sumida = area("way/3", AreaRef.Kind.RIVER, LatLon(35.7300, 139.8000), LatLon(35.7140, 139.7990))
    private val farRiver = area("way/4", AreaRef.Kind.RIVER, LatLon(35.7148, 139.8020))
    private val refs = SpotReferences(emptyMap(), listOf(kagurazaka, farRiver, asakusa, sumida))

    @Test
    fun `a town within 1 km and a river within 300 m, nearest first`() {
        assertEquals(listOf("way/3", "node/1"), refs.near(here.lat, here.lon).areas.map { it.id })
    }

    @Test
    fun `none near, none to talk of`() {
        assertTrue(refs.near(35.80, 139.90).areas.isEmpty())
    }

    @Test
    fun `an area in several tiles keeps the points of each`() {
        val a = SpotReferences(emptyMap(), listOf(area("way/3", AreaRef.Kind.RIVER, LatLon(35.7300, 139.8000))))
        val b = SpotReferences(emptyMap(), listOf(area("way/3", AreaRef.Kind.RIVER, LatLon(35.7140, 139.7990))))
        val merged = SpotReferences.merge(listOf(a, b))
        assertEquals(2, merged.areas.single().points.size)
        assertEquals(listOf("way/3"), merged.near(here.lat, here.lon).areas.map { it.id })
    }
}

/** The texts of a narration (REQ-SPOT-REFERENCES F-16, REQ-RICH-TALK N-1). */
class ForGuideTest {
    private fun ref(source: SpotRef.Source, part: SpotRef.Part, text: String) =
        SpotRef(source, part, text, "t", "p", "https://x", "CC-BY-SA-4.0", "2026-12-13")

    private val poi = Poi("node/1", "寺", 35.0, 139.0, "寺", mapOf("name" to "寺"), fromTile = true)

    @Test
    fun `the relay's texts join a spot's once, and its entries are read as the layer's (REQ-SPOT-REFERENCES F-29)`() {
        val board = ref(SpotRef.Source.OSM_BOARD, SpotRef.Part.SUMMARY, "説明板の文。")
        val wiki = ref(SpotRef.Source.WIKIPEDIA, SpotRef.Part.SUMMARY, "記事の文。")
        val layer = SpotReferences(mapOf("node/1" to listOf(board)), emptyList())
        assertEquals(false, layer.hasWikipedia(poi))
        val joined = layer.plus(mapOf("node/1" to listOf(wiki))).plus(mapOf("node/1" to listOf(wiki)))
        assertEquals(listOf(board, wiki), joined.of(poi))
        assertTrue(joined.hasWikipedia(poi))
        val entries = SpotReferences.entries(org.json.JSONArray("""[
            {"source":"wikipedia","part":"summary","text":"記事の文。","title":"寺","publisher":"Wikipedia","url":"https://ja.wikipedia.org/wiki/寺","license":"CC-BY-SA-4.0","retrieved":"2026-12-22"},
            {"source":"future","part":"summary","text":"x","url":"https://x"}
        ]"""))
        assertEquals(listOf("記事の文。"), entries.map { it.text })
    }

    @Test
    fun `municipalities first, each part cut at a sentence to its share, all within 1300`() {
        val sentence = "これは参考文章の一文で、ちょうど三十字になるように書いた文。" // 30
        assertEquals(30, sentence.length)
        val w = SpotRef.Source.WIKIPEDIA
        val refs = SpotReferences(
            mapOf(
                "node/1" to listOf(
                    ref(w, SpotRef.Part.LEGEND, sentence.repeat(15)),
                    ref(w, SpotRef.Part.HISTORY, sentence.repeat(30)),
                    ref(w, SpotRef.Part.SUMMARY, sentence.repeat(20)),
                    ref(SpotRef.Source.MUNICIPAL_TOURISM, SpotRef.Part.SUMMARY, sentence.repeat(5)),
                    ref(SpotRef.Source.MUNICIPAL_HERITAGE, SpotRef.Part.SUMMARY, sentence.repeat(10)),
                ),
            ),
            emptyList(),
        )
        val out = refs.forGuide(poi)
        assertEquals(
            listOf(SpotRef.Source.MUNICIPAL_HERITAGE, SpotRef.Source.MUNICIPAL_TOURISM, w, w),
            out.map { it.source },
        )
        // The summary's 400 and the history's 600 cut at sentences; the legend gets what is left, too little.
        assertEquals(listOf(300, 150, 390, 450), out.map { it.text.length })
        assertEquals(listOf(SpotRef.Part.SUMMARY, SpotRef.Part.HISTORY), out.drop(2).map { it.part })
        assertTrue(out.sumOf { it.text.length } <= SpotReferences.GUIDE_MAX)
        assertTrue(out.all { it.text.endsWith("。") })
        assertEquals("CC BY-SA 4.0", out.first().licenseLabel)
    }

    @Test
    fun `a text with no sentence end within its share is left out`() {
        assertNull(SpotReferences.cut("句点のない長い文".repeat(100), 400))
        assertEquals("短い。", SpotReferences.cut("短い。", 400))
    }
}

class OneLinesTest {
    private fun h(id: String, d: Int) = NearbyHighlight(Poi(id, id, 35.0, 139.0, "寺", mapOf("name" to id), fromTile = true), d, "北", null)

    private fun ref(text: String) = SpotRef(SpotRef.Source.WIKIPEDIA, SpotRef.Part.SUMMARY, text, "t", "Wikipedia", "https://x", "CC-BY-SA-4.0", "2026-12-13")

    @Test
    fun `the nearest five with a text get their one line, in the order given`() {
        val picked = (1..7).map { h("n$it", 700 - it * 50) } + h("none", 50)
        val refs = SpotReferences((1..7).associate { "n$it" to listOf(ref("n${it}は、古くからある寺である。")) }, emptyList())
        val out = NearbyHighlights.withOneLines(picked, refs)
        assertEquals(picked.map { it.poi.id }, out.map { it.poi.id })
        assertEquals(setOf("n3", "n4", "n5", "n6", "n7"), out.filter { it.oneLine != null }.map { it.poi.id }.toSet())
        assertNull(out.last().oneLine)
    }
}
