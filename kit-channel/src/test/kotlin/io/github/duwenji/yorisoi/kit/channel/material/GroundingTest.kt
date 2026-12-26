package io.github.duwenji.yorisoi.kit.channel.material

import io.github.duwenji.yorisoi.core.format.CollectionStatus
import io.github.duwenji.yorisoi.core.format.ListedCollection
import io.github.duwenji.yorisoi.core.format.PackageArchive
import io.github.duwenji.yorisoi.core.format.PackageRef
import io.github.duwenji.yorisoi.core.format.StationCheck
import io.github.duwenji.yorisoi.core.format.StationValidator
import io.github.duwenji.yorisoi.core.format.material.BuiltInProducers
import io.github.duwenji.yorisoi.core.format.material.CollectionCheck
import io.github.duwenji.yorisoi.core.format.material.CollectionValidator
import io.github.duwenji.yorisoi.core.format.material.MaterialType
import io.github.duwenji.yorisoi.core.format.material.ProducerDescriptor
import io.github.duwenji.yorisoi.kit.channel.remote.TestChannels
import io.github.duwenji.yorisoi.kit.channel.Station
import io.github.duwenji.yorisoi.kit.channel.StationSource
import io.github.duwenji.yorisoi.kit.channel.remote.TestPublisher
import io.github.duwenji.yorisoi.kit.channel.remote.TinkEd25519
import io.github.duwenji.yorisoi.kit.channel.remote.sha256
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import io.github.duwenji.yorisoi.kit.channel.ChannelMaterials

/** The grounds the AI is given (API-MATERIALS「AI の根拠」, 確認観点 W-21・W-22・W-24). */
class GroundingTest {
    private val publisher = TestPublisher()
    private val producer = TestPublisher()
    private val hachimangu = TestSpot("way/123456", "鶴岡八幡宮", 35.3260, 139.5565, "shrine")
    private val located = SpotLocator { osm -> SpotPlace(hachimangu.lat, hachimangu.lon).takeIf { osm == hachimangu.id } }
    private val elsewhere = TestSpot("way/777", "建長寺", 35.3376, 139.5543, "temple")
    private val about = JSONObject().put("type", "spot").put("osm", "way/123456").put("name", "鶴岡八幡宮").put("lat", 35.3260).put("lon", 139.5565)

    private fun text(id: String) = JSONObject().put("id", id).put("type", "text").put("file", "resources/text/$id.md").put("about", about)

    /** A channel declaring one collection of [resources] ([texts] by id), which grounds the AI when [grounding]. */
    private fun station(resources: JSONArray, texts: Map<String, String>, grounding: Boolean = true): Station {
        val manifest = JSONObject()
            .put("collections", JSONArray().put(JSONObject().put("as", "kamakura").put("id", "kamakura-guide").put("minVersion", 1)))
            .put("cues", JSONArray().put(JSONObject().put("id", "hachimangu")
                .put("trigger", JSONObject().put("type", "spot").put("osm", "way/123456").put("name", "鶴岡八幡宮"))
                .put("present", JSONArray().put(JSONObject().put("as", "card").put("source", JSONArray().put("kamakura"))))))
        val zip = publisher.packageZip("kamakura-history", 1, manifest, emptyMap())
        val pkg = (StationValidator.checkArchive(zip, null, TinkEd25519, mediaStage = 1) as StationCheck.Ok).station
        val col = producer.collectionZip(
            "kamakura-guide", 1, resources, texts.map { (id, t) -> "resources/text/$id.md" to "$t\n".toByteArray() }.toMap(), grounding = grounding,
        )
        val colPkg = (CollectionValidator.checkArchive(col, null, TinkEd25519) as CollectionCheck.Ok).collection
        val listed = ListedCollection(
            "kamakura-guide", 1, producer.accountId, "鎌倉市観光協会", null, "鎌倉音声ガイド", "寺社の解説",
            listOf("text"), 0, emptyList(), emptyList(), colPkg.manifest.grants,
            PackageRef("https://x/col.zip", sha256(col), col.size, 1), java.time.Instant.EPOCH, mapOf("sanpoguide" to 1),
        )
        val materials = ChannelMaterials(
            pkg.media, mapOf("kamakura" to CollectionStatus.Usable(listed, colPkg)), PackageArchive.open(zip),
            mapOf("kamakura" to PackageArchive.open(col)), { null },
        )
        return Station(pkg, TestChannels.standard(), "p/kamakura-history@1", id = "p/kamakura-history",
            source = StationSource("p", "提供元", "鎌倉歴史散歩の会"), materials = materials)
    }

    private val spot = hachimangu

    @Test
    fun `texts, alts and transcripts about the spot ground the AI, each once`() {
        val resources = JSONArray()
            .put(text("intro"))
            .put(JSONObject().put("id", "voice").put("type", "audio").put("url", "https://cdn.example/v.ogg").put("sha256", "0".repeat(64))
                .put("size", 10).put("mime", "audio/ogg").put("durationSec", 10).put("transcript", "intro").put("about", about)
                .put("credit", JSONObject().put("author", "鎌倉市観光協会").put("license", "permission")))
            .put(JSONObject().put("id", "photo").put("type", "image").put("url", "https://cdn.example/p.png").put("sha256", "1".repeat(64))
                .put("size", 10).put("mime", "image/png").put("alt", "朱塗りの楼門").put("about", about)
                .put("credit", JSONObject().put("author", "写真家").put("license", "permission")))
        val station = station(resources, mapOf("intro" to "本宮は石段の上にあります。"))
        val grounds = Grounding.collect(spot, station)
        assertEquals(listOf("本宮は石段の上にあります。", "朱塗りの楼門"), grounds.map { it.text })
        assertEquals(listOf("鎌倉市観光協会"), grounds.map { it.producerName }.distinct())
        assertEquals(listOf("intro", "photo"), grounds.map { it.resource })
        // About another spot, or no spot at all: nothing.
        assertTrue(Grounding.collect(elsewhere, station).isEmpty())
        assertTrue(Grounding.collect(Subject.None, station).isEmpty())
    }

    @Test
    fun `a collection that doesn't allow it never grounds the AI (W-21)`() {
        val station = station(JSONArray().put(text("intro")), mapOf("intro" to "本宮は石段の上にあります。"), grounding = false)
        assertTrue(Grounding.collect(spot, station).isEmpty())
    }

    @Test
    fun `at most three grounds and 1,500 characters (W-22)`() {
        val ids = listOf("a", "b", "c", "d")
        val few = station(JSONArray(ids.map(::text)), ids.associateWith { "${it}の由来です。" })
        assertEquals(Grounding.MAX_GROUNDS, Grounding.collect(spot, few).size)
        val long = station(JSONArray(listOf(text("a"), text("b"))), mapOf("a" to "長".repeat(1_200), "b" to "短".repeat(800)))
        val grounds = Grounding.collect(spot, long)
        assertEquals(Grounding.MAX_CHARS, grounds.sumOf { it.text.length })
        assertEquals(300, grounds[1].text.length)
    }

    @Test
    fun `only generated producers are given the grounds (W-24)`() {
        val station = station(JSONArray().put(text("intro")), mapOf("intro" to "本宮は石段の上にあります。"))
        val heard = mutableMapOf<String, List<Ground>>()
        class Listening(override val descriptor: ProducerDescriptor) : Producer {
            override suspend fun produce(request: MaterialRequest): MaterialResult {
                heard[descriptor.id] = request.grounding
                return MaterialResult.None
            }
        }
        val producers = Producers(listOf(Listening(BuiltInProducers.AI_GUIDE), Listening(BuiltInProducers.FALLBACK_TEXT)), log = { _, _ -> })
        runBlocking {
            producers.first(listOf(BuiltInProducers.AI_GUIDE.id, BuiltInProducers.FALLBACK_TEXT.id), MaterialRequest(spot, MaterialType.TEXT, MaterialContext(station)))
        }
        assertEquals(1, heard.getValue(BuiltInProducers.AI_GUIDE.id).size)
        assertTrue(heard.getValue(BuiltInProducers.FALLBACK_TEXT.id).isEmpty())
    }

    @Test
    fun `the record lists the cues and the collection's resources about a spot, and nothing for another`() {
        val station = station(JSONArray().put(text("intro")), mapOf("intro" to "本宮は石段の上にあります。"))
        val found = SpotMaterials.of(station, hachimangu, located)!!
        assertEquals(listOf(SpotMaterials.SpotCue("hachimangu", "spot")), found.cues)
        val r = found.resources.single()
        assertEquals(listOf("collection", "kamakura", "kamakura-guide", "intro"), listOf(r.source, r.alias, r.collection?.id, r.id))
        assertEquals(null, SpotMaterials.of(station, elsewhere, located))
    }

    @Test
    fun `material about a point grounds the point, not the spots within it (REQ-CHANNEL-CONTROLS D-9)`() {
        // A point of 100m around the shrine: the shrine lies within it.
        val point = JSONObject().put("type", "point").put("lat", 35.3261).put("lon", 139.5565).put("radiusM", 100)
        val resources = JSONArray()
            .put(text("intro"))
            .put(JSONObject().put("id", "gate").put("type", "text").put("file", "resources/text/gate.md").put("about", point))
        val station = station(resources, mapOf("intro" to "本宮は石段の上にあります。", "gate" to "この辺りは若宮大路の終わりです。"))
        assertEquals(listOf("本宮は石段の上にあります。"), Grounding.collect(spot, station).map { it.text })
        // The point itself has both: its own material, and the shrine's within its radius.
        val asked = Subject.Point(35.3261, 139.5565, 100, "段葛の終わり")
        assertEquals(setOf("本宮は石段の上にあります。", "この辺りは若宮大路の終わりです。"), Grounding.collect(asked, station).map { it.text }.toSet())
        assertEquals(listOf("intro"), SpotMaterials.of(station, spot, located)!!.resources.map { it.id })
    }

    @Test
    fun `material about an area grounds the talk of that area only (REQ-AREA-MATERIALS D-2・D-3)`() {
        fun area(osm: List<String>, name: String = "隅田川", lat: Double = 35.7100, lon: Double = 139.8000) = JSONObject().put("type", "area")
            .put("kind", "river").put("name", name).put("osm", JSONArray(osm)).put("lat", lat).put("lon", lon)
        val resources = JSONArray()
            .put(JSONObject().put("id", "sumida").put("type", "text").put("file", "resources/text/sumida.md").put("about", area(listOf("relation/3878383"))))
            .put(JSONObject().put("id", "far").put("type", "text").put("file", "resources/text/far.md").put("about", area(emptyList(), lat = 34.0, lon = 135.0)))
            .put(text("intro"))
        val station = station(resources, mapOf("sumida" to "隅田川の堤の話です。", "far" to "遠くの同じ名前の川です。", "intro" to "本宮は石段の上にあります。"))
        val ryogoku = listOf(35.6935 to 139.7840)
        // By id, though the name differs.
        val byId = AreaSubject(io.github.duwenji.yorisoi.core.format.material.AreaKind.RIVER, "大川", setOf("relation/3878383"), ryogoku)
        assertEquals(listOf("sumida"), AreaGrounding.collect(byId, station).map { it.resource })
        // By kind and name within 20km, though the id differs; the far one of the same name is left out.
        val byName = AreaSubject(io.github.duwenji.yorisoi.core.format.material.AreaKind.RIVER, "隅田川", setOf("way/1238042192"), ryogoku)
        assertEquals(listOf("sumida"), AreaGrounding.collect(byName, station).map { it.resource })
        assertTrue(AreaGrounding.has(byName, station))
        // Another kind of the same name, or another name: nothing.
        val town = AreaSubject(io.github.duwenji.yorisoi.core.format.material.AreaKind.TOWN, "隅田川", setOf("node/1"), ryogoku)
        assertFalse(AreaGrounding.has(town, station))
        // Never a spot's grounds, and the spot's own text stays its only one.
        assertEquals(listOf("intro"), Grounding.collect(spot, station).map { it.resource })
        assertTrue(Grounding.collect(Subject.Point(35.7100, 139.8000, 300), station).isEmpty())
        // A collection that doesn't allow it grounds nothing.
        assertFalse(AreaGrounding.has(byName, station(resources, mapOf("sumida" to "x", "far" to "y", "intro" to "z"), grounding = false)))
    }
}
