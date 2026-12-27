package io.github.duwenji.yorisoi.kit.geo

import org.junit.Assert.assertEquals
import org.junit.Test

/** The towns' readings in the tiles, and what speech reads the names around as (PLACE-READINGS P-5, API-SPOT-TILES AP-13). */
class NameReadingsTest {
    private fun base(hash: String, places: String) = """{"format":"yorisoi-spot-tile","version":1,"layer":"base","tile":"$hash",""" +
        """"osmTimestamp":"2026-10-28T00:00:00Z","generatedAt":"2026-10-29T00:00:00Z","license":"ODbL-1.0","attribution":"© OpenStreetMap contributors",""" +
        """"spots":[],"facilities":[],"signals":[]$places}"""

    private fun poi(name: String, tags: Map<String, String> = emptyMap(), wikidata: SpotWikidata? = null) =
        Poi("node/${name.hashCode()}", name, 35.78, 139.84, "公園", mapOf("name" to name) + tags, wikidata = wikidata)

    @Test
    fun `a tile's places are read, leaving out what this version can't read`() {
        val tile = SpotTiles.parse(
            base("xn77w", ""","places":[{"name":"大谷田","reading":"おおやた"},{"name":"谷中","reading":"ヤナカ"},{"name":"東","reading":"ひがし"},{"reading":"かへい"}]"""),
            "base", "xn77w",
        )
        assertEquals(mapOf("大谷田" to "おおやた"), tile.places)
        assertEquals(emptyMap<String, String>(), SpotTiles.parse(base("xn77w", ""), "base", "xn77w").places)
    }

    @Test
    fun `the tiles' places come together, and a name read two ways in them is left out`() {
        val found = NearbyCollector()
        found.places(mapOf("大谷田" to "おおやた", "新宿" to "にいじゅく"))
        found.places(mapOf("大谷田" to "おおやた", "新宿" to "しんじゅく", "加平" to "かへい"))
        found.places(mapOf("新宿" to "にいじゅく"))
        assertEquals(mapOf("大谷田" to "おおやた", "加平" to "かへい"), found.result().places)
    }

    @Test
    fun `a spot's own reading comes before a town's`() {
        val result = NearbyResult(
            spots = listOf(
                poi("福寿院", mapOf("name:ja-Hira" to "ふくじゅいん")),
                poi("鶴岡八幡宮", wikidata = SpotWikidata("Q1", reading = "ツルガオカハチマングウ")),
                poi("大谷田公園"),
                poi("谷中", mapOf("name:ja-Hira" to "たになか")),
                poi("さくらばし", mapOf("name:ja-Hira" to "さくらばし")),
                poi("駒形", mapOf("name:ja_kana" to "コマガタ 1")),
            ),
            facilities = emptyList(),
            places = mapOf("大谷田" to "おおやた", "谷中" to "やなか"),
        )
        assertEquals(
            mapOf(
                "大谷田" to NameReading("おおやた", fromSpot = false),
                "谷中" to NameReading("たになか", fromSpot = true),
                "福寿院" to NameReading("ふくじゅいん", fromSpot = true),
                "鶴岡八幡宮" to NameReading("ツルガオカハチマングウ", fromSpot = true),
            ),
            result.readings(),
        )
    }

    @Test
    fun `a spot name read two ways is left out`() {
        val result = NearbyResult(
            spots = listOf(poi("天神橋", mapOf("name:ja-Hira" to "てんじんばし")), poi("天神橋", mapOf("name:ja-Hira" to "てんじんはし"))),
            facilities = emptyList(),
        )
        assertEquals(emptyMap<String, NameReading>(), result.readings())
    }

    @Test
    fun `a station's reading leaves out the word for the stop when its name doesn't have it`() {
        val station = mapOf("railway" to "station")
        val result = NearbyResult(
            spots = listOf(
                poi("大塚", station, SpotWikidata("Q801696", reading = "おおつかえき")),
                poi("四ツ谷", station + ("name:ja-Hira" to "よつや えき")),
                poi("荒川遊園地前", station, SpotWikidata("Q1", reading = "あらかわゆうえんちまえていりゅうじょう")),
                poi("東京駅", station, SpotWikidata("Q2", reading = "とうきょうえき")),
                poi("吉祥寺", station + ("name:ja-Hira" to "きちじょうじ")),
                poi("意識驛", mapOf("name:ja-Hira" to "いしきえき")),
            ),
            facilities = emptyList(),
        )
        assertEquals(
            mapOf(
                "大塚" to "おおつか",
                "四ツ谷" to "よつや",
                "荒川遊園地前" to "あらかわゆうえんちまえ",
                "東京駅" to "とうきょうえき",
                "吉祥寺" to "きちじょうじ",
                "意識驛" to "いしきえき",
            ),
            result.readings().mapValues { it.value.reading },
        )
    }
}
